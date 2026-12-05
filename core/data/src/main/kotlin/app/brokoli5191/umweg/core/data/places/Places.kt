package app.brokoli5191.umweg.core.data.places

import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.city.SourceSpec
import app.brokoli5191.umweg.core.data.cache.PoiRepository
import app.brokoli5191.umweg.core.data.places.PlaceCatalog.Found
import app.brokoli5191.umweg.core.data.poi.Details
import app.brokoli5191.umweg.core.data.poi.PoiSource
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Finds the places worth passing in an area and fills in what the detail sheet shows. */
interface PlaceCatalog {
    /** What all sources have inside [box], with names and texts preferred in [appLanguage]. */
    suspend fun find(box: BoundingBox, appLanguage: String): Found

    /** [poi] with its extract and picture credits, in the order of [languages]. */
    suspend fun details(poi: Poi, languages: List<String>): Poi

    /** Every city pack the app ships, active here or not. */
    suspend fun packs(): List<CityPack>

    /**
     * Asks the sources that failed recently again on the next [find], instead of answering from
     * the cache for a few minutes. For a "try again" the user asked for. Does nothing by default.
     */
    fun forgetFailures() {}

    /**
     * What was found in an area.
     *
     * @property languages the order names and texts were picked in: the app language, the
     *   packs' local languages, English.
     * @property failed the ids of the sources that could not be asked; what they had cached is
     *   in [batch] all the same.
     * @property treeCredits whom to credit for the trees, by the id of their source.
     */
    data class Found(
        val batch: PoiBatch,
        val packs: List<CityPack>,
        val languages: List<String>,
        val failed: List<String>,
        val treeCredits: Map<String, Attribution> = emptyMap(),
    ) {
        /** Whom to credit for [tree]: its source, the part of its id before the first colon. */
        fun credit(tree: TreePoint): Attribution? = treeCredits[tree.id.substringBefore(':')]
    }
}

/**
 * Every place worth passing in an area: the global sources everywhere, plus the sources and
 * hand-picked places of the city packs that cover the area (docs/SPEC.md, section 4).
 *
 * @param cities read once, on first use.
 * @param global the sources that run everywhere (OpenStreetMap places, Wikipedia).
 * @param fallbackTrees street trees for what no active pack's tree inventory covers: asked when
 *   the area is not wholly inside the areas of the packs that have one, and only the trees
 *   outside those areas are kept.
 * @param citySource the source for one entry of a pack's `sources`.
 * @param complete fills in what the detail sheet shows, for the given languages.
 */
class Places(
    private val cities: suspend () -> CityAssets,
    private val repository: PoiRepository,
    private val global: List<PoiSource>,
    private val fallbackTrees: PoiSource?,
    private val citySource: (CityPack, SourceSpec) -> PoiSource,
    private val complete: suspend (Poi, List<String>) -> Details,
) : PlaceCatalog {
    private val mutex = Mutex()
    private var loaded: Loaded? = null

    private class Loaded(val assets: CityAssets, val sources: Map<String, List<PoiSource>>)

    private suspend fun loaded(): Loaded = mutex.withLock {
        loaded ?: cities().let { assets ->
            Loaded(assets, assets.packs.all.associate { pack -> pack.id to pack.sources.map { citySource(pack, it) } })
        }.also { loaded = it }
    }

    override suspend fun find(box: BoundingBox, appLanguage: String): Found {
        val cities = loaded()
        val active = cities.assets.packs.active(box = box)
        val languages = languages(appLanguage, active)
        val treePacks = active.filter(CityPack::hasTrees)
        val sources = global +
            active.flatMap { cities.sources[it.id].orEmpty() } +
            listOfNotNull(fallbackTrees.takeIf { treePacks.none { it.area.covers(box) } })
        val results = coroutineScope {
            sources.map { source ->
                async {
                    // An inventory is better than OpenStreetMap's trees where there is one: they are
                    // not asked for there, and no tree twice.
                    if (source === fallbackTrees) {
                        val loaded = repository.load(source, box, languages) { cell -> treePacks.any { it.area.covers(cell) } }
                        source.id to loaded.withoutTreesIn(treePacks)
                    } else {
                        source.id to repository.load(source, box, languages)
                    }
                }
            }.awaitAll()
        }
        val handPicked = (listOf(cities.assets.global) + active.mapNotNull { cities.assets.curated[it.id] })
            .flatMap { it.inside(box, languages) }
        return Found(
            batch = results.fold(PoiBatch(places = handPicked)) { batch, (_, result) -> batch + result.batch }.copy(truncated = false),
            packs = active,
            languages = languages,
            failed = results.filter { (_, result) -> result.failed }.map { (id, _) -> id },
            treeCredits = sources.mapNotNull { source -> source.treeCredit(languages)?.let { source.id to it } }.toMap(),
        )
    }

    private fun PoiRepository.Loaded.withoutTreesIn(packs: List<CityPack>) =
        if (packs.isEmpty()) this else copy(batch = batch.copy(trees = batch.trees.filter { tree -> packs.none { tree.position in it.area } }))

    /** Cached like the places. */
    override suspend fun details(poi: Poi, languages: List<String>): Poi = repository.details(poi, languages) { complete(it, languages) }

    override suspend fun packs(): List<CityPack> = loaded().assets.packs.all

    override fun forgetFailures() = repository.forgetFailures()

    companion object {
        /** docs/SPEC.md, section 4: the app language, then the city's local languages, then English. */
        fun languages(appLanguage: String, packs: List<CityPack>): List<String> =
            (listOf(appLanguage) + packs.flatMap { it.languages } + "en").distinct()
    }
}
