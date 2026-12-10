package app.brokoli5191.umweg.core.data.cache

import app.brokoli5191.umweg.core.data.net.CallTimes
import app.brokoli5191.umweg.core.data.net.QueryTooBigException
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.data.poi.Counted
import app.brokoli5191.umweg.core.data.poi.Details
import app.brokoli5191.umweg.core.data.poi.LoadFailure
import app.brokoli5191.umweg.core.data.poi.PoiSource
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Article
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import app.brokoli5191.umweg.core.wander.poi.Text
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Answers from the cache where it is fresh and asks the source for the rest. Each request
 * covers a grid-aligned block of cells, so panning a little or changing the detour mostly hits
 * the cache. Where a source has more than it returns at once (a dense city center), the block
 * is asked for again in smaller parts, so every part of the area gets its share. A source that
 * says how many features the block holds is asked in enough parts at once, not in quarters again
 * and again. The blocks and parts of a load are asked for [parallelRequests] at a time.
 *
 * A square of the grid with fresh cells in it is asked for whole, fresh cells and all, unless
 * its missing cells make a single rectangle, or the source is known to cut off an answer for
 * the square: then only the missing cells are asked for, a rectangle for each run of them
 * along a row ([Cells.Square]). Known to cut off: the cache already holds, in the square, as
 * many places and trees of the source as the largest answer of it that came back cut off
 * since the app started. So an area where answers are never cut off asks as many requests as
 * with whole squares, and a dense one does not ask again for cells it has, only to be cut off.
 */
class PoiRepository internal constructor(
    private val dao: PoiDao,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Milliseconds on a monotonic clock, to time requests; [clock] only dates the cache and the back-off. */
    private val ticker: () -> Long = { System.nanoTime() / 1_000_000 },
    private val maxBlockCells: Int = MAX_BLOCK_CELLS,
    /** How many requests of one load may run at once. */
    private val parallelRequests: Int = PARALLEL_REQUESTS,
) {
    constructor(database: PoiDatabase) : this(database.dao())

    /** When each source key (see [load]) last failed, by [clock]; in memory only, so an app start asks again. */
    private val failedAt = ConcurrentHashMap<String, Long>()

    /** The most places and trees an answer of each source key brought that was cut off at the source's limit; in memory only. */
    private val cutOffAt = ConcurrentHashMap<String, Int>()

    /**
     * What [source] has inside [box]. When the source fails, for whatever reason, what the cache
     * still holds is returned with [Loaded.failed] set, even if it is older than the source's TTL.
     * A failed request stops the load at once: no request of it starts after that, on whatever
     * thread, and those still running are cancelled. The exception is a query the server found too big: the first such
     * answer of a load makes that block be asked again in quarters, and every later block of
     * the load is asked in quarters straight away. A quarter, a part or a single cell that is
     * too big fails the load. So a load waits for at most three too-big answers: the first, one
     * that was already on its way with it, and the one that fails the load.
     *
     * A source is not asked again for [FAILURE_BACK_OFF] after a request of it that failed
     * after [SLOW_FAILURE] or longer (each request is timed on its own, on a monotonic clock,
     * not the whole load: several blocks that each took a while are no slow failure. Its time is
     * that of its HTTP call, without any wait in the HTTP client's queue, which holds two calls
     * per host while loads of two sources on one host run up to [parallelRequests] each, or for
     * its turn at the wiki), or that the server answered with 429, 503 or 504 (busy), however
     * fast: a slow or overloaded server would otherwise keep every replan
     * waiting for its timeout or be asked again while it is refusing. Within that time the
     * answer comes from the cache at once, with [Loaded.failed] set, as after a failure. Any
     * other fast failure (no network for a moment, a refused connection, an unreadable answer)
     * starts no back-off, so the next load asks again. A success ends the back-off, and so does
     * [forgetFailures]. A cancelled load is no failure.
     *
     * @param skip true for the box of a cell that need not be asked for (another source has it
     *   all); such a cell is not asked for. Not for whole sources.
     */
    suspend fun load(source: PoiSource, box: BoundingBox, languages: List<String>, skip: (BoundingBox) -> Boolean = { false }): Loaded {
        val key = "${source.id}|${languages.joinToString(",")}"
        val now = clock()
        val lastFailure = failedAt[key]
        if (lastFailure != null && now - lastFailure in 0 until FAILURE_BACK_OFF.inWholeMilliseconds) return Loaded(read(key, box), true)
        val freshSince = now - source.ttl.inWholeMilliseconds
        val timing = Timing()
        val failed = try {
            if (source.whole) refreshWhole(source, key, languages, now, freshSince, timing) else refreshCells(source, key, box, languages, now, freshSince, skip, timing)
            failedAt.remove(key)
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // An unreadable answer or a full disk is a failed source like an unreachable one.
            // Only a slow request or a busy server starts the back-off (see [SLOW_FAILURE]).
            // The requests' own exceptions are looked at: one that came through a coroutine
            // may be a copy, without the HTTP status.
            val failures = timing.failures()
            val slow = failures.any { it.millis >= SLOW_FAILURE.inWholeMilliseconds }
            val busy = failures.any { it.exception is SourceUnavailableException && it.exception.serverBusy }
            if (slow || busy) failedAt[key] = clock() else failedAt.remove(key)
            true
        }
        return Loaded(read(key, box), failed)
    }

    /** A request that failed, with how long it took. */
    private class Failure(val exception: Exception, val millis: Long)

    /** The requests of a load that failed, for [load]; not those whose failure the load got over (a query too big, asked in quarters). */
    private class Timing {
        private val failures = mutableListOf<Failure>()

        fun failed(e: Exception, millis: Long) = synchronized(failures) { failures += Failure(e, millis) }

        fun handled(e: Exception) = synchronized(failures) { failures.removeAll { it.exception === e } }

        fun failures(): List<Failure> = synchronized(failures) { failures.toList() }
    }

    /**
     * Runs a request of a source, noting how long it took if it fails: its HTTP call's own time
     * where the [CallTimes] in the context saw one, else the whole request's.
     */
    private suspend fun <T> timed(timing: Timing, request: suspend () -> T): T {
        val calls = currentCoroutineContext()[CallTimes]?.apply { clear() }
        val start = ticker()
        try {
            return request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            timing.failed(e, calls?.millis() ?: (ticker() - start))
            throw e
        }
    }

    private suspend fun refreshWhole(source: PoiSource, key: String, languages: List<String>, now: Long, freshSince: Long, timing: Timing) {
        if (dao.freshCells(key, listOf(Cells.WHOLE), freshSince).isNotEmpty()) return
        val batch = withContext(CallTimes(ticker)) { timed(timing) { source.fetch(WORLD, languages) } }
        dao.replaceAll(key, placeRows(key, batch.places, now), treeRows(key, batch.trees, now), CoverageRow(key, Cells.WHOLE, now))
    }

    private suspend fun refreshCells(source: PoiSource, key: String, box: BoundingBox, languages: List<String>, now: Long, freshSince: Long, skip: (BoundingBox) -> Boolean, timing: Timing) {
        val cells = Cells.covering(box).filterNot { skip(Cells.bounds(listOf(it))) }
        val fresh = freshCells(key, cells, freshSince)
        val load = Load(source, key, languages, now, timing, Semaphore(parallelRequests))
        val blocks = Cells.squares(cells.filterNot { it in fresh }, maxBlockCells).flatMap { blocksOf(key, it) }
        fetchAll(load, blocks, retry = true)
    }

    /** What to ask [square] in: its missing cells' rectangles or the whole square (see the class). */
    private suspend fun blocksOf(key: String, square: Cells.Square): List<Cells.Block> {
        if (square.rectangles.size == 1) return square.rectangles
        val cutOff = cutOffAt[key] ?: return listOf(square.whole)
        val b = square.whole.box
        return if (dao.count(key, b.south, b.west, b.north, b.east) >= cutOff) square.rectangles else listOf(square.whole)
    }

    /** The cells of [cells] fetched since [freshSince], asked for in chunks that stay below SQLite's limit on variables. */
    private suspend fun freshCells(key: String, cells: List<Long>, freshSince: Long): Set<Long> =
        cells.chunked(MAX_CELLS_PER_QUERY).flatMapTo(HashSet()) { dao.freshCells(key, it, freshSince) }

    /**
     * One load of a source: what its requests share. [tooBig] says whether the server has found
     * a block of it too big, and [failed] whether one of its requests has failed or an answer
     * could not be stored. A too-big block or a failed request is noted while that request still
     * holds its turn at the [gate], which lets [parallelRequests] requests run at once, so a
     * request that gets its turn later sees it. An answer that could not be stored is noted only
     * after the turn: another request may get its turn in between and go out, and only the
     * load's cancellation stops it. [failure] carries [failed] into the context of the load's
     * requests, for a wiki request, which waits for a turn at the Wikimedia pacer too and looks
     * at it again once it has that turn ([LoadFailure]).
     */
    private class Load(
        val source: PoiSource,
        val key: String,
        val languages: List<String>,
        val now: Long,
        val timing: Timing,
        val gate: Semaphore,
    ) {
        @Volatile
        var tooBig = false

        val failure = LoadFailure()

        var failed by failure::failed
    }

    /**
     * [blocks], each as [fetch] asks for it, as many at once as the load's gate lets through; the
     * first failure cancels the rest. Awaited, so that a source that throws a cancellation
     * cancels the load, as it would without the coroutines in between.
     */
    private suspend fun fetchAll(load: Load, blocks: List<Cells.Block>, retry: Boolean) {
        coroutineScope { blocks.map { block -> async(CallTimes(ticker) + load.failure) { fetch(load, block, retry) } }.awaitAll() }
    }

    /**
     * Asks for [block]; an answer cut off at the source's limit is asked for again in quarters,
     * or, where the source said how many features the block holds, in as many equal parts as
     * that takes at the size of the answer, down to single cells. So is a query the server found
     * too big, but only the first of the load ([Load.tooBig]): after that, a block of more than
     * one cell asked with [retry] is asked in quarters at once, without waiting for the server
     * to refuse it whole. A quarter, a part asked without [retry], or a single cell that is too
     * big fails the load, so that an overloaded server is not asked dozens of times.
     */
    private suspend fun fetch(load: Load, block: Cells.Block, retry: Boolean) {
        val counted = load.gate.withPermit {
            // Looked at once the request may go: another request may have failed, or found its
            // block too big, meanwhile. A failure cancels the load, but a request waiting for
            // its turn on another thread could get it before the cancellation reaches it.
            if (load.failed) return
            if (retry && load.tooBig && block.cells.size > 1) {
                null
            } else {
                try {
                    timed(load.timing) { load.source.fetchCounted(block.box, load.languages) }
                } catch (e: QueryTooBigException) {
                    if (!retry || block.cells.size == 1) {
                        load.failed = true
                        throw e
                    }
                    load.timing.handled(e)
                    load.tooBig = true
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    load.failed = true
                    throw e
                }
            }
        }
        if (counted == null) {
            fetchAll(load, Cells.quarters(block), retry = false)
            return
        }
        val batch = counted.batch
        if (batch.truncated) cutOffAt.merge(load.key, batch.places.size + batch.trees.size, ::maxOf)
        if (batch.truncated && block.cells.size > 1) {
            fetchAll(load, Cells.split(block, partsFor(counted)), retry)
            return
        }
        val b = block.box
        val key = load.key
        try {
            dao.replace(
                key, b.south, b.west, b.north, b.east,
                places = placeRows(key, batch.places, load.now),
                trees = treeRows(key, batch.trees, load.now),
                cells = block.cells.map { CoverageRow(key, it, load.now) },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A full disk fails the load as a failed request does.
            load.failed = true
            throw e
        }
    }

    /** How many parts of equal size hold what a cut-off answer left out; four without a count to go by. */
    private fun partsFor(counted: Counted): Int {
        val returned = counted.batch.places.size + counted.batch.trees.size
        val matched = counted.matched ?: return 4
        if (returned == 0) return 4
        return ((matched + returned - 1) / returned).coerceAtLeast(4)
    }

    /**
     * What is cached for [key] in [box]: the places there, and the parks whose ground reaches into
     * it, wherever their position lies (a park that closes keeps a walk out of all its ground).
     */
    private suspend fun read(key: String, box: BoundingBox): PoiBatch = PoiBatch(
        places = (dao.places(key, box.south, box.west, box.north, box.east) + dao.parks(key, box.south, box.west, box.north, box.east))
            .mapNotNull { decode(it) }
            .distinctBy { it.id },
        trees = dao.trees(key, box.south, box.west, box.north, box.east).map { TreePoint(it.id, LatLon(it.lat, it.lon), it.species) },
    )

    /**
     * [poi] as [complete] fills it in for [languages], cached for [ttl] unless the result is not [Details.final].
     * Only what [complete] added is cached (see [Completion]) and applied to the [poi] passed in,
     * so a place merged anew in the meantime keeps its new fields. If the cached completion was
     * made from another article, item or picture than [poi] has now, it is asked for again.
     */
    suspend fun details(poi: Poi, languages: List<String>, ttl: Duration = PoiSource.POI_TTL, complete: suspend (Poi) -> Details): Poi {
        val now = clock()
        val key = "${poi.id}|${languages.joinToString(",")}"
        dao.detail(key, now - ttl.inWholeMilliseconds)?.let { cached ->
            decodeCompletion(cached)?.takeIf { it.madeFrom(poi) }?.let { return it.applyTo(poi) }
        }
        val (completed, final) = complete(poi)
        if (final) dao.upsertDetail(DetailRow(key, json.encodeToString(Completion.serializer(), Completion.of(poi, completed)), now))
        return completed
    }

    /** Ends the back-off of every failed source, so that the next [load] asks them again; for a "try again" the user asked for. */
    fun forgetFailures() = failedAt.clear()

    /** Drops what no source would still use; call now and then, e.g. at app start. */
    suspend fun purge(olderThan: Duration) = dao.purge(clock() - olderThan.inWholeMilliseconds)

    private fun placeRows(key: String, places: List<Poi>, now: Long) = places.map {
        val ground = it.park?.let { park -> BoundingBox.around(park.rings.flatten()) }
        PlaceRow(key, it.id, it.position.lat, it.position.lon, json.encodeToString(Poi.serializer(), it), now, ground?.south, ground?.west, ground?.north, ground?.east)
    }

    private fun treeRows(key: String, trees: List<TreePoint>, now: Long) = trees.map {
        TreeRow(key, it.id, it.position.lat, it.position.lon, it.species, now)
    }

    /** A row written by an older app version may not decode any more; it is then skipped. */
    private fun decode(payload: String): Poi? = runCatching { json.decodeFromString(Poi.serializer(), payload) }.getOrNull()

    /** A detail row written by an older app version (a whole place) or by a newer one does not decode: it counts as missing. */
    private fun decodeCompletion(payload: String): Completion? =
        runCatching { json.decodeFromString(Completion.serializer(), payload) }.getOrNull()

    /** What a source returned for an area, and whether asking it failed. */
    data class Loaded(val batch: PoiBatch, val failed: Boolean)

    companion object {
        /** 6 × 6 cells, about 6.7 by 4.4 km at 48° north: one request covers a usual walk. */
        const val MAX_BLOCK_CELLS = 6

        /**
         * Requests of one load at once: the FOSSGIS services allow two connections per client,
         * and the API clients open no more per host (see `AppContainer`).
         */
        const val PARALLEL_REQUESTS = 2

        /** Below the 999 variables per statement SQLite allowed before 3.32 (Android 9 to 11); one is bound per cell. */
        const val MAX_CELLS_PER_QUERY = 900

        /** How long a source whose load failed slowly is left alone; a timeout of the slowest source is 35 s, so this spares several replans. */
        val FAILURE_BACK_OFF = 3.minutes

        /**
         * How long a request must have taken before it failed to start the back-off. The clients wait 10 s at
         * most for a connection, and Overpass up to 35 s for an answer (see `AppContainer`), so a
         * server that does not answer costs at least this much per request; a lost network fails
         * in less (no address, no route, a refused connection) and is no reason to stop asking.
         */
        val SLOW_FAILURE = 10.seconds

        private val WORLD = BoundingBox(-90.0, -180.0, 90.0, 180.0)

        private val json = Json { ignoreUnknownKeys = true }
    }
}

/**
 * What completing a place added to it, with what it was made from: the fields [Poi.article],
 * [Poi.text], [Poi.image] and [Poi.attribution] where completion changed them. The rest of the
 * place is the caller's own. [version] has no default on purpose: a row of the first format, a
 * whole [Poi], lacks it and does not decode.
 */
@Serializable
internal class Completion(
    val version: Int,
    val fromWikidata: String? = null,
    val fromArticle: Article? = null,
    val fromImage: String? = null,
    val article: Article? = null,
    val text: Text? = null,
    val image: Image? = null,
    val attribution: Attribution? = null,
) {
    /** Whether [poi] has the item, article and picture this was made from. */
    fun madeFrom(poi: Poi): Boolean =
        version == VERSION && fromWikidata == poi.wikidata && fromArticle == poi.article && fromImage == imageKey(poi.image)

    fun applyTo(poi: Poi): Poi = poi.copy(
        article = article ?: poi.article,
        text = text ?: poi.text,
        image = image ?: poi.image,
        attribution = attribution ?: poi.attribution,
    )

    companion object {
        const val VERSION = 2

        fun of(poi: Poi, completed: Poi) = Completion(
            version = VERSION,
            fromWikidata = poi.wikidata,
            fromArticle = poi.article,
            fromImage = imageKey(poi.image),
            article = completed.article.takeIf { it != poi.article },
            text = completed.text.takeIf { it != poi.text },
            image = completed.image.takeIf { it != poi.image },
            attribution = completed.attribution.takeIf { it != poi.attribution },
        )

        /** Which picture: its Commons file, else its address. */
        private fun imageKey(image: Image?): String? = image?.let { it.file ?: it.url }
    }
}
