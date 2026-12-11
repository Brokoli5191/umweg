package app.brokoli5191.umweg.feature.navigate

import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.data.location.LocationReadiness
import app.brokoli5191.umweg.core.data.location.LocationSource
import app.brokoli5191.umweg.core.data.places.PlaceCatalog
import app.brokoli5191.umweg.core.data.visit.RecentVisits
import app.brokoli5191.umweg.core.data.visit.VisitLog
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.lengthMeters
import app.brokoli5191.umweg.core.wander.plan.Candidate
import app.brokoli5191.umweg.core.wander.plan.PlannedStop
import app.brokoli5191.umweg.core.wander.plan.WanderPlan
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

internal class FakeLocationSource : LocationSource {
    val fixes = MutableSharedFlow<Fix>(extraBufferCapacity = 64)

    override suspend fun current(precise: Boolean): Fix? = null

    override fun updates(precise: Boolean): Flow<Fix> = fixes

    var readiness = LocationReadiness.Ready

    override fun readiness(): LocationReadiness = readiness

    /** A fix at [position] with a good accuracy. */
    fun send(position: LatLon, accuracyMeters: Float = 5f) {
        check(fixes.tryEmit(Fix(position, bearing = null, accuracyMeters = accuracyMeters)))
    }
}

/** Walks straight from waypoint to waypoint at 1.25 m/s. */
internal class FakeRouter : Router {
    val requests = mutableListOf<List<Waypoint>>()

    /** The rings each request kept out of, in step with [requests]: empty for a plain one. */
    val avoided = mutableListOf<List<List<LatLon>>>()
    var failure: Exception? = null

    /** Where the route starts instead of at the first waypoint, as when the router snaps it onto a way. */
    var snapStart: LatLon? = null

    /** How long (virtual milliseconds) the router takes for a request, as a slow server does. */
    var latency: (List<Waypoint>) -> Long = { 0L }

    override suspend fun route(waypoints: List<Waypoint>): Route = route(waypoints, emptyList())

    override suspend fun route(waypoints: List<Waypoint>, avoid: List<List<LatLon>>): Route {
        requests += waypoints
        avoided.add(avoid)
        latency(waypoints).takeIf { it > 0 }?.let { delay(it) }
        failure?.let { throw it }
        val path = waypoints.map { it.position }.toMutableList()
        snapStart?.let { path[0] = it }
        val meters = path.lengthMeters()
        return Route(path, lengthMeters = meters, durationSeconds = meters / 1.25, maneuvers = emptyList())
    }
}

internal class FakeVisits : VisitLog {
    val recorded = mutableListOf<Poi>()
    var failure: Exception? = null

    override suspend fun record(places: List<Poi>) {
        failure?.let { throw it }
        recorded += places
    }

    override suspend fun recent(): RecentVisits = RecentVisits.None
}

internal class FakePlaces : PlaceCatalog {
    val details = mutableListOf<Pair<String, List<String>>>()
    var failure: Exception? = null
    var detailsMillis = 0L

    override suspend fun find(box: BoundingBox, appLanguage: String): PlaceCatalog.Found = error("not used on the way")

    override suspend fun details(poi: Poi, languages: List<String>): Poi {
        details += poi.id to languages
        delay(detailsMillis)
        failure?.let { throw it }
        return poi.copy(image = Image("https://example.org/${poi.id}.jpg", license = "CC BY-SA 4.0"))
    }

    override suspend fun packs(): List<CityPack> = emptyList()
}

/**
 * A walk east along a straight street, 800 m from [start] to [end], past a fountain at 300 m
 * (20 m to the north) and a statue at 600 m (15 m to the south); a left turn halfway.
 */
internal object TestWalk {
    val frame = LocalFrame(LatLon(48.2, 16.37))

    fun at(x: Double, y: Double): LatLon = frame.latLon(Vec(x, y))

    val start = at(0.0, 0.0)
    val end = at(800.0, 0.0)
    val fountain = poi("fountain", Category.Fountain, at(300.0, 20.0))
    val statue = poi("statue", Category.Art, at(600.0, -15.0))
    val bench = poi("bench", Category.Curiosity, at(450.0, 150.0))

    val route = Route(
        path = listOf(start, at(200.0, 0.0), at(400.0, 0.0), at(600.0, 0.0), end),
        lengthMeters = 800.0,
        durationSeconds = 640.0,
        maneuvers = listOf(
            Maneuver(ManeuverKind.Depart, "Walk east.", 400.0, 320.0, pathIndex = 0),
            Maneuver(ManeuverKind.Left, "Turn left.", 400.0, 320.0, pathIndex = 2),
            Maneuver(ManeuverKind.Arrive, "You have arrived.", 0.0, 0.0, pathIndex = 4),
        ),
    )

    /** The direct walk: what the detour adds is [extraSeconds]. */
    fun plan(extraSeconds: Double = 160.0) = WanderPlan(
        route = route,
        stops = listOf(PlannedStop(Candidate(fountain), 300.0), PlannedStop(Candidate(statue), 600.0)),
        baseline = Route(listOf(start, end), lengthMeters = 800.0, durationSeconds = 640.0 - extraSeconds, maneuvers = emptyList()),
    )

    fun walk(extraSeconds: Double = 160.0, detour: Double = 0.3) = Walk(
        plan = plan(extraSeconds),
        end = end,
        detour = detour,
        score = { 1.0 },
        others = listOf(fountain, statue, bench),
        languages = listOf("de", "en"),
    )

    private fun poi(id: String, category: Category, position: LatLon) =
        Poi(id = id, category = category, position = position, attribution = Attribution(SourceKind.OpenStreetMap, "ODbL"), name = id)
}
