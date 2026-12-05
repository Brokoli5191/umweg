package app.brokoli5191.umweg.core.data.cache

import app.brokoli5191.umweg.core.data.net.QueryTooBigException
import app.brokoli5191.umweg.core.data.poi.Details
import app.brokoli5191.umweg.core.data.poi.PoiSource
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration

/**
 * Answers from the cache where it is fresh and asks the source for the rest. Each request
 * covers a grid-aligned block of cells, so panning a little or changing the detour mostly hits
 * the cache. Where a source has more than it returns at once (a dense city center), the block
 * is asked for again in smaller parts, so every part of the area gets its share.
 */
class PoiRepository internal constructor(
    private val dao: PoiDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxBlockCells: Int = MAX_BLOCK_CELLS,
) {
    constructor(database: PoiDatabase) : this(database.dao())

    /**
     * What [source] has inside [box]. When the source fails, for whatever reason, what the cache
     * still holds is returned with [Loaded.failed] set, even if it is older than the source's TTL.
     * A failure stops the load at once, except a query the server found too big: the first such
     * answer of a load makes that block be asked again in quarters, and every later block of
     * the load is asked in quarters straight away. A quarter, a part or a single cell that is
     * too big fails the load. So a load waits for at most two too-big answers.
     */
    suspend fun load(source: PoiSource, box: BoundingBox, languages: List<String>): Loaded {
        val key = "${source.id}|${languages.joinToString(",")}"
        val now = clock()
        val freshSince = now - source.ttl.inWholeMilliseconds
        val failed = try {
            if (source.whole) refreshWhole(source, key, languages, now, freshSince) else refreshCells(source, key, box, languages, now, freshSince)
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // An unreadable answer or a full disk is a failed source like an unreachable one.
            true
        }
        return Loaded(read(key, box), failed)
    }

    private suspend fun refreshWhole(source: PoiSource, key: String, languages: List<String>, now: Long, freshSince: Long) {
        if (dao.freshCells(key, listOf(Cells.WHOLE), freshSince).isNotEmpty()) return
        val batch = source.fetch(WORLD, languages)
        dao.replaceAll(key, placeRows(key, batch.places, now), treeRows(key, batch.trees, now), CoverageRow(key, Cells.WHOLE, now))
    }

    private suspend fun refreshCells(source: PoiSource, key: String, box: BoundingBox, languages: List<String>, now: Long, freshSince: Long) {
        val cells = Cells.covering(box)
        val fresh = freshCells(key, cells, freshSince)
        val tooBig = TooBig()
        for (block in Cells.blocks(cells.filterNot { it in fresh }, maxBlockCells)) fetch(source, key, block, languages, now, tooBig)
    }

    /** The cells of [cells] fetched since [freshSince], asked for in chunks that stay below SQLite's limit on variables. */
    private suspend fun freshCells(key: String, cells: List<Long>, freshSince: Long): Set<Long> =
        cells.chunked(MAX_CELLS_PER_QUERY).flatMapTo(HashSet()) { dao.freshCells(key, it, freshSince) }

    /** Whether the server has found a block of this load too big. */
    private class TooBig(var seen: Boolean = false)

    /**
     * Asks for [block]; an answer cut off at the source's limit is asked for again in quarters,
     * down to single cells. So is a query the server found too big, but only the first of the
     * load ([tooBig]): after that, a block of more than one cell asked with [retry] is asked in
     * quarters at once, without waiting for the server to refuse it whole. A quarter, a part
     * asked without [retry], or a single cell that is too big fails the load, so that an
     * overloaded server is not asked dozens of times.
     */
    private suspend fun fetch(source: PoiSource, key: String, block: Cells.Block, languages: List<String>, now: Long, tooBig: TooBig, retry: Boolean = true) {
        if (retry && tooBig.seen && block.cells.size > 1) {
            for (quarter in Cells.quarters(block)) fetch(source, key, quarter, languages, now, tooBig, retry = false)
            return
        }
        val batch = try {
            source.fetch(block.box, languages)
        } catch (e: QueryTooBigException) {
            if (!retry || block.cells.size == 1) throw e
            tooBig.seen = true
            for (quarter in Cells.quarters(block)) fetch(source, key, quarter, languages, now, tooBig, retry = false)
            return
        }
        if (batch.truncated && block.cells.size > 1) {
            for (quarter in Cells.quarters(block)) fetch(source, key, quarter, languages, now, tooBig, retry)
            return
        }
        val b = block.box
        dao.replace(
            key, b.south, b.west, b.north, b.east,
            places = placeRows(key, batch.places, now),
            trees = treeRows(key, batch.trees, now),
            cells = block.cells.map { CoverageRow(key, it, now) },
        )
    }

    private suspend fun read(key: String, box: BoundingBox): PoiBatch = PoiBatch(
        places = dao.places(key, box.south, box.west, box.north, box.east).mapNotNull { decode(it) },
        trees = dao.trees(key, box.south, box.west, box.north, box.east).map { TreePoint(it.id, LatLon(it.lat, it.lon), it.species) },
    )

    /** [poi] as [complete] fills it in for [languages], cached for [ttl] unless the result is not [Details.final]. */
    suspend fun details(poi: Poi, languages: List<String>, ttl: Duration = PoiSource.POI_TTL, complete: suspend (Poi) -> Details): Poi {
        val now = clock()
        val key = "${poi.id}|${languages.joinToString(",")}"
        dao.detail(key, now - ttl.inWholeMilliseconds)?.let { cached -> decode(cached)?.let { return it } }
        val (completed, final) = complete(poi)
        if (final) dao.upsertDetail(DetailRow(key, json.encodeToString(Poi.serializer(), completed), now))
        return completed
    }

    /** Drops what no source would still use; call now and then, e.g. at app start. */
    suspend fun purge(olderThan: Duration) = dao.purge(clock() - olderThan.inWholeMilliseconds)

    private fun placeRows(key: String, places: List<Poi>, now: Long) = places.map {
        PlaceRow(key, it.id, it.position.lat, it.position.lon, json.encodeToString(Poi.serializer(), it), now)
    }

    private fun treeRows(key: String, trees: List<TreePoint>, now: Long) = trees.map {
        TreeRow(key, it.id, it.position.lat, it.position.lon, it.species, now)
    }

    /** A row written by an older app version may not decode any more; it is then skipped. */
    private fun decode(payload: String): Poi? = runCatching { json.decodeFromString(Poi.serializer(), payload) }.getOrNull()

    /** What a source returned for an area, and whether asking it failed. */
    data class Loaded(val batch: PoiBatch, val failed: Boolean)

    companion object {
        /** 6 × 6 cells, about 6.7 by 4.4 km at 48° north: one request covers a usual walk. */
        const val MAX_BLOCK_CELLS = 6

        /** Below the 999 variables per statement SQLite allowed before 3.32 (Android 9 to 11); one is bound per cell. */
        const val MAX_CELLS_PER_QUERY = 900

        private val WORLD = BoundingBox(-90.0, -180.0, 90.0, 180.0)

        private val json = Json { ignoreUnknownKeys = true }
    }
}
