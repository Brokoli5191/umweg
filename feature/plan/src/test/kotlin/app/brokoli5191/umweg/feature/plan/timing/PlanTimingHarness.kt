package app.brokoli5191.umweg.feature.plan.timing

import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.cache.PoiDatabase
import app.brokoli5191.umweg.core.data.cache.PoiRepository
import app.brokoli5191.umweg.core.data.city.citySource
import app.brokoli5191.umweg.core.data.net.RetryAfterInterceptor
import app.brokoli5191.umweg.core.data.places.CityAssets
import app.brokoli5191.umweg.core.data.places.Places
import app.brokoli5191.umweg.core.data.poi.CuratedPlaces
import app.brokoli5191.umweg.core.data.poi.Details
import app.brokoli5191.umweg.core.data.poi.OVERPASS_READ_TIMEOUT_SECONDS
import app.brokoli5191.umweg.core.data.poi.OverpassPoiSource
import app.brokoli5191.umweg.core.data.poi.OverpassTreeSource
import app.brokoli5191.umweg.core.data.poi.WikimediaPacer
import app.brokoli5191.umweg.core.data.poi.WikipediaPoiSource
import app.brokoli5191.umweg.core.data.route.ValhallaRouter
import app.brokoli5191.umweg.core.wander.geo.Corridor
import app.brokoli5191.umweg.core.wander.geo.boundsWidenedBy
import app.brokoli5191.umweg.core.wander.plan.Candidate
import app.brokoli5191.umweg.core.wander.plan.TreeStretches
import app.brokoli5191.umweg.core.wander.plan.WanderPlanner
import app.brokoli5191.umweg.core.wander.poi.Scoring
import app.brokoli5191.umweg.core.wander.poi.bundle
import app.brokoli5191.umweg.core.wander.poi.dedupe
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.Waypoint
import app.brokoli5191.umweg.feature.plan.FakeGeocoder
import app.brokoli5191.umweg.feature.plan.FakeLocationSource
import app.brokoli5191.umweg.feature.plan.FakeVisits
import app.brokoli5191.umweg.feature.plan.PlanField
import app.brokoli5191.umweg.feature.plan.PlanUiState
import app.brokoli5191.umweg.feature.plan.PlanViewModel
import app.brokoli5191.umweg.feature.plan.RouteState
import app.brokoli5191.umweg.feature.plan.place
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * How long a plan takes, from the destination picked (or the slider let go) to the route on the
 * map, with the app's own router client, place sources, cache and planner, and fake services
 * that answer about as slowly as the live ones ([FakeServices]) from a city made of the places
 * of the recorded walks ([TimingCity]). Real time, not virtual: the work runs on the threads it
 * runs on in the app.
 *
 * For each walk: the first plan with an empty cache, the slider moved four times (each after
 * [PAUSE_MS] looking at the route), and the first plan again in a new session with the cache
 * filled. A session opens the cache before its first plan, as the app does when it starts.
 * Writes a report to the file `-Pumweg.timing=<file>` names; skipped without it.
 * `-Pumweg.timing.walks=walk1,walk4` picks walks, `-Pumweg.timing.city=sparse` the sparse city
 * ([TimingCity.Density]) instead of the dense center.
 *
 * The numbers flatter whatever asks more at a time: see [FakeServices] for what its services do
 * not model. A run times one version of the app; whether two versions plan the same walks shows
 * only by comparing their reports, scenario by scenario. For the speed changes since 1.1.0,
 * that comparison covered all 18 scenarios (three walks, six each) only for the changes
 * together, not for each change on its own.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlanTimingHarness {
    private val reportFile: String? = System.getProperty("umweg.timing")

    /** false: the fake Overpass answers with parks as points, without their ground. */
    private val parkGrounds = System.getProperty("umweg.timing.parks") != "false"
    private val root = File(System.getProperty("umweg.rootDir") ?: "../..")
    private lateinit var executor: ExecutorService
    private lateinit var main: CoroutineDispatcher

    @Before
    fun setUp() {
        assumeTrue("Times the plans only with -Pumweg.timing=<report file>", reportFile != null)
        executor = Executors.newSingleThreadExecutor { Thread(it, "timing-main") }
        main = executor.asCoroutineDispatcher()
        Dispatchers.setMain(main)
    }

    @After
    fun tearDown() {
        if (reportFile == null) return
        Dispatchers.resetMain()
        executor.shutdownNow()
    }

    private class Outcome(
        val walk: String,
        val label: String,
        /** The planner's budget for the walk through the stops: the direct walk's time with the detour. */
        val budgetSeconds: Double,
        val t0: Long,
        val direct: Long?,
        val ready: Long,
        val route: List<Span>,
        val finds: List<Span>,
        val during: List<FakeServices.Exchange>,
        val after: List<FakeServices.Exchange>,
        val stops: List<String>,
        val meters: Double,
        val failure: String?,
    )

    @Test
    fun timeThePlans() = runBlocking {
        val walks = (System.getProperty("umweg.timing.walks") ?: "walk1,walk2,walk4").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val density = TimingCity.Density.entries.single { it.name.equals(System.getProperty("umweg.timing.city") ?: "center", ignoreCase = true) }
        val assets = assets()
        val parks = RecordedPark.read(File(root, "core/wander/src/test/resources/live/parks.json"))
        val outcomes = mutableListOf<Outcome>()
        val profiles = StringBuilder()
        for (name in walks) {
            val walk = LiveWalk.read(File(root, "core/wander/src/test/resources/live/$name.json"))
            val pack = assets.packs.all.first { walk.start in it.area }
            val city = TimingCity(walk, pack, density, recordedParks = parks, parkGrounds = parkGrounds)
            val fake = FakeServices(city, walk)
            val context = RuntimeEnvironment.getApplication()
            context.deleteDatabase(DATABASE)

            val cold = Session(walk, city, fake, assets)
            cold.open()
            outcomes += cold.firstPlan("first plan, empty cache (+30 %)")
            for ((stop, percent) in SLIDES) outcomes += cold.slide(stop, percent)
            cold.close()

            val warm = Session(walk, city, fake, assets)
            warm.open()
            outcomes += warm.firstPlan("first plan, cache filled (+30 %)")
            profiles.append(warm.profile())
            warm.close()
        }
        File(reportFile!!).apply { parentFile?.mkdirs() }.writeText(report(density, outcomes, profiles.toString()))
    }

    private fun assets(): CityAssets {
        val dir = File(root, "app/src/main/assets")
        val packs = mutableListOf<CityPack>()
        val curated = mutableMapOf<String, CuratedPlaces>()
        for (folder in dir.resolve("cities").listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name }) {
            val pack = CityPacks.parsePack(folder.resolve("city.json").readText())
            packs += pack
            folder.resolve("curated.json").takeIf { it.exists() }?.let {
                curated[pack.id] = CuratedPlaces("${pack.id}/curated", CityPacks.parseCurated(it.readText()).places)
            }
        }
        val global = CityPacks.parseCurated(dir.resolve("curated/global.json").readText()).places
        return CityAssets(CityPacks(packs), curated, CuratedPlaces("curated", global))
    }

    /** One run of the app's plan screen: the clients, the cache and the view model, as `AppContainer` makes them. */
    private inner class Session(val walk: LiveWalk, val city: TimingCity, val fake: FakeServices, assets: CityAssets) {
        private val api = OkHttpClient.Builder()
            .addInterceptor(RetryAfterInterceptor())
            .addInterceptor(fake)
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = 2 })
            .build()
        private val overpass = api.newBuilder().readTimeout(OVERPASS_READ_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS).build()
        val router = TimedRouter(ValhallaRouter(api, FakeServices.ROUTER_URL, language = { city.language }))
        private val database = PoiDatabase.open(RuntimeEnvironment.getApplication())
        private val repository = PoiRepository(database)
        val catalog = TimedCatalog(
            Places(
                cities = { assets },
                repository = repository,
                global = listOf(OverpassPoiSource(overpass, FakeServices.OVERPASS_URL), WikipediaPoiSource(api, FakeServices.WIKI_URL, pacer = WikimediaPacer())),
                fallbackTrees = OverpassTreeSource(overpass, FakeServices.OVERPASS_URL),
                citySource = { pack, spec -> citySource(pack, spec, api) },
                complete = { poi, _ -> Details(poi) },
            ),
        )
        private lateinit var vm: PlanViewModel
        private val states = Collections.synchronizedList(mutableListOf<Pair<Long, PlanUiState>>())
        private val scope = CoroutineScope(SupervisorJob() + main)

        suspend fun open() {
            // As the app does when it starts (`UmwegApplication`): the cache is opened, and trimmed, long before a plan.
            withContext(Dispatchers.IO) { repository.purge(olderThan = CACHE_KEPT) }
            vm = withContext(main) {
                PlanViewModel(FakeGeocoder(), router, FakeLocationSource(), catalog, FakeVisits(), MutableStateFlow(emptySet()), language = { city.language }, clock = MONDAY_MORNING)
            }
            scope.launch { vm.state.collect { states += System.nanoTime() to it } }
        }

        suspend fun close() {
            withContext(main) { vm.onNewPlan() }
            scope.cancel()
            database.close()
        }

        suspend fun firstPlan(label: String): Outcome {
            withContext(main) {
                vm.onShowStartField()
                vm.onPlacePicked(place("start", walk.start))
                vm.onEditingChange(PlanField.Destination)
            }
            delay(200)
            val t0 = System.nanoTime()
            withContext(main) { vm.onPlacePicked(place("destination", walk.end)) }
            val ready = await(t0) { it.route is RouteState.Ready || it.route is RouteState.Failed }
            val direct = snapshot().firstOrNull { (t, s) -> t >= t0 && s.route == RouteState.Planning && s.baseline.isNotEmpty() }?.first
            return outcome(label, FIRST_PLAN_PERCENT, t0, direct, ready)
        }

        suspend fun slide(stop: Int, percent: Int): Outcome {
            val t0 = System.nanoTime()
            withContext(main) { vm.onDetourChange(stop) }
            val started = await(t0) { it.replanning }
            val ready = await(started.first) { !it.replanning && (it.route is RouteState.Ready || it.route is RouteState.Failed) }
            return outcome("slider to +$percent %", percent, t0, null, ready)
        }

        private fun snapshot() = synchronized(states) { states.toList() }

        private suspend fun await(after: Long, done: (PlanUiState) -> Boolean): Pair<Long, PlanUiState> {
            val deadline = System.nanoTime() + TIMEOUT_NANOS
            while (System.nanoTime() < deadline) {
                snapshot().firstOrNull { (t, s) -> t >= after && done(s) }?.let { return it }
                delay(2)
            }
            error("${walk.name}: no plan in time")
        }

        private suspend fun outcome(label: String, percent: Int, t0: Long, direct: Long?, ready: Pair<Long, PlanUiState>): Outcome {
            val (end, state) = ready
            // The user looks at the route; what the app asks for meanwhile counts as after.
            delay(PAUSE_MS)
            val now = System.nanoTime()
            val exchanges = fake.exchanges()
            return Outcome(
                walk = walk.name,
                label = label,
                budgetSeconds = walk.baseline.durationSeconds * (1 + percent / 100.0),
                t0 = t0,
                direct = direct,
                ready = end,
                route = router.spans().filter { it.startNanos in t0..end },
                finds = catalog.spans().filter { it.startNanos in t0..end },
                during = exchanges.filter { it.startNanos in t0..end },
                after = exchanges.filter { it.startNanos in (end + 1)..now },
                stops = state.stops.map { it.id },
                meters = (state.route as? RouteState.Ready)?.route?.lengthMeters ?: 0.0,
                failure = (state.route as? RouteState.Failed)?.reason?.name,
            )
        }

        /**
         * Where the time of a plan goes on the processor, step by step as the view model takes
         * them, at +30 %: reading the places from the cache, merging them, bundling the stones,
         * finding the tree-lined stretches, and choosing the stops with a router that answers at
         * once. The fastest of three runs.
         */
        suspend fun profile(): String {
            val baseline = walk.baseline
            val detour = 0.3
            val budget = baseline.lengthMeters * (1 + detour)
            val near = baseline.path.boundsWidenedBy(WanderPlanner.ON_THE_WAY_METERS)!!
            val corridor = Corridor.forBudget(walk.start, walk.end, budget)
            val area = corridor.bounds() union near
            val times = mutableMapOf<String, Long>()
            fun note(step: String, nanos: Long) = times.merge(step, nanos) { a, b -> minOf(a, b) }
            var sizes = ""
            repeat(3) {
                var t = System.nanoTime()
                val found = withContext(Dispatchers.Default) { catalog.catalog.find(area, city.language) }
                note("read the places (cache)", System.nanoTime() - t)
                val scoring = Scoring(language = found.languages.first())
                withContext(Dispatchers.Default) {
                    t = System.nanoTime()
                    val reachable = found.batch.places.filter { it.position in corridor || it.position in near }
                    val merged = dedupe(reachable, scoring::score)
                    note("merge duplicates", System.nanoTime() - t)
                    t = System.nanoTime()
                    val bundled = bundle(merged)
                    note("bundle stones", System.nanoTime() - t)
                    t = System.nanoTime()
                    val stretches = TreeStretches.find(found.batch.trees, found::credit)
                    note("tree-lined stretches", System.nanoTime() - t)
                    val candidates = bundled.map { Candidate(it) } + stretches
                    t = System.nanoTime()
                    WanderPlanner(InstantRouter(walk)).plan(walk.start, walk.end, baseline, detour, candidates, scoring::score)
                    note("choose the stops", System.nanoTime() - t)
                    sizes = "${found.batch.places.size} places and ${found.batch.trees.size} trees found, ${reachable.size} reachable, " +
                        "${merged.size} after merging, ${bundled.size} after bundling, ${stretches.size} stretches"
                }
            }
            return buildString {
                append("\n### ${walk.name}: processor time at +30 % (fastest of 3)\n\n$sizes.\n\n| step | s |\n|---|---|\n")
                for ((step, nanos) in times) append("| $step | ${s(nanos)} |\n")
            }
        }
    }

    /** The router of [FakeServices] without the wait or the HTTP: for the processor's share. */
    private class InstantRouter(private val walk: LiveWalk) : Router {
        override suspend fun route(waypoints: List<Waypoint>): Route {
            val points = waypoints.map { it.position }
            val meters = FakeServices.walkedMeters(walk, points)
            return Route(points, meters, meters / (walk.baseline.lengthMeters / walk.baseline.durationSeconds), emptyList())
        }
    }

    /**
     * The router calls of [o] for one more stop because the walk came back much shorter than
     * its budget (`WanderPlanner.MUCH_SHORTER`): a walk through the stops asked for right after
     * one that fit the budget. Nothing else asks the router there by day: a walk around a park
     * that may be closed is a request of its own kind ([FakeServices.Walk.AroundParks]).
     */
    private fun muchShorter(o: Outcome): Int {
        var fitted = false
        var count = 0
        for (e in o.during.filter { it.service == FakeServices.Service.Router && !it.cancelled }.sortedBy { it.startNanos }) {
            val stops = e.walk == FakeServices.Walk.ThroughStops
            if (stops && fitted) count++
            fitted = stops && (e.walkSeconds ?: Double.MAX_VALUE) <= o.budgetSeconds
        }
        return count
    }

    private fun report(density: TimingCity.Density, outcomes: List<Outcome>, profiles: String): String = buildString {
        append("# Plan timing\n\n")
        append("City: ${density.name.lowercase()} (`TimingCity.Density`). ")
        append("Wall time from the destination picked (or the slider let go) to the route on the map. ")
        append("Fake services: router 0.3–0.8 s, Overpass 1–5 s, a wiki 0.25–0.35 s, the city's WFS 1.1–1.4 s + 0.25 ms per feature, ")
        append("each drawn from what a request asks for, not how it puts it; ")
        append("the router's walks as long as `ParkReplayTest`'s model of Valhalla makes them (1.07 times the estimated detour, and 20 to 126 m for each waypoint). ")
        append("The app paces the router itself. ${PAUSE_MS / 1000} s pass between the scenarios. ")
        append("\"much shorter\": router calls for one more stop because the walk came back much shorter than its budget (`WanderPlanner.MUCH_SHORTER`); ")
        append("\"around\": router calls around a park that may be closed.\n\n")
        append("| walk | scenario | direct walk shown | route ready | router calls | much shorter | around | router: answering / waiting | finds | Overpass | wiki | city WFS | requests after | stops | m | cut off |\n")
        append("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|\n")
        for (o in outcomes) {
            val routerExchanges = o.during.filter { it.service == FakeServices.Service.Router }
            val answering = routerExchanges.sumOf { it.endNanos - it.startNanos }
            val waiting = o.route.sumOf { it.endNanos - it.startNanos } - answering
            fun count(vararg services: FakeServices.Service) = o.during.count { it.service in services }
            append("| ${o.walk} | ${o.label} | ${o.direct?.let { s(it - o.t0) } ?: ""} | **${s(o.ready - o.t0)}**${o.failure?.let { " ($it)" } ?: ""} ")
            val around = routerExchanges.count { it.walk == FakeServices.Walk.AroundParks }
            append("| ${o.route.size} | ${muchShorter(o)} | $around | ${s(answering)} / ${s(waiting)} | ${o.finds.size}: ${o.finds.joinToString(" + ") { s(it.endNanos - it.startNanos) }} ")
            append("| ${count(FakeServices.Service.Overpass)} | ${count(FakeServices.Service.Wikipedia)} | ${count(FakeServices.Service.CityTrees, FakeServices.Service.CityArt)} ")
            append("| ${o.after.size} | ${o.stops.size} | ${o.meters.toInt()} | ${o.during.count { it.cutOff }} |\n")
        }
        val calls = outcomes.sumOf { o -> o.during.count { it.service == FakeServices.Service.Router && it.walk != FakeServices.Walk.Direct } }
        append("\nAll scenarios: ${outcomes.sumOf { muchShorter(it) }} of $calls router calls after the direct walks were for one more stop (much shorter).\n")
        append("\n## Timelines\n\nSeconds from the start of each scenario.\n")
        for (o in outcomes) {
            append("\n### ${o.walk}: ${o.label}\n\n```\n")
            val lines = mutableListOf<Pair<Long, String>>()
            o.route.forEach { lines += it.startNanos to "router call ${it.what.removePrefix("route ")} waypoints  ${s(it.startNanos - o.t0)}–${s(it.endNanos - o.t0)}" }
            o.finds.forEach { lines += it.startNanos to "find                        ${s(it.startNanos - o.t0)}–${s(it.endNanos - o.t0)}" }
            (o.during + o.after).forEach { e ->
                val tag = if (e in o.after) " (after)" else ""
                lines += e.startNanos to "  ${e.service.name.padEnd(10)} ${e.items.toString().padStart(6)} items  ${s(e.startNanos - o.t0)}–${s(e.endNanos - o.t0)}$tag"
            }
            lines.sortedBy { it.first }.forEach { append(it.second).append('\n') }
            o.direct?.let { append("direct walk shown           ${s(it - o.t0)}\n") }
            append("route ready                 ${s(o.ready - o.t0)}\n```\n")
            append("\nStops: ${o.stops.joinToString(", ")}\n")
        }
        append("\n## Processor\n")
        append(profiles)
    }

    private fun s(nanos: Long) = String.format(Locale.ROOT, "%.2f", nanos / 1e9)

    private companion object {
        const val DATABASE = "places.db"
        const val PAUSE_MS = 5_000L
        const val TIMEOUT_NANOS = 240_000_000_000L

        /** What the app keeps of the cache when it starts (`AppContainer.CACHE_KEPT`). */
        val CACHE_KEPT = 60.days

        /** The detour of a first plan, the slider's default. */
        const val FIRST_PLAN_PERCENT = 30

        /** The slider: to +50 %, +80 %, back to +15 % and to +30 %, by its stop and its percent. */
        val SLIDES = listOf(3 to 50, 4 to 80, 1 to 15, 2 to 30)

        /** The phone's clock: a Monday at ten in the city's time zone (nine in UTC), when parks are open. */
        val MONDAY_MORNING: Clock = Clock.fixed(Instant.parse("2026-12-07T09:00:00Z"), ZoneOffset.UTC)
    }
}
