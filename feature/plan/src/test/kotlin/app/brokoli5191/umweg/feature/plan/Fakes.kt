package app.brokoli5191.umweg.feature.plan

import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.data.geocode.Geocoder
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.data.location.LocationSource
import app.brokoli5191.umweg.core.data.places.PlaceCatalog
import app.brokoli5191.umweg.core.data.visit.RecentVisits
import app.brokoli5191.umweg.core.data.visit.VisitLog
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.lengthMeters
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.Waypoint
import java.io.IOException
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

internal class FakeGeocoder : Geocoder {
    data class Request(val query: String, val near: LatLon?, val language: String)

    val requests = mutableListOf<Request>()
    var places: (String) -> List<Place> = { query -> listOf(place(query)) }
    var failure: Exception? = null

    /** How long a search takes. */
    var millis = 0L

    override suspend fun search(query: String, near: LatLon?, language: String): List<Place> {
        requests += Request(query, near, language)
        delay(millis)
        failure?.let { throw it }
        return places(query)
    }
}

internal class FakeRouter : Router {
    val requests = mutableListOf<List<Waypoint>>()

    /** The rings each request kept out of, in step with [requests]: empty for a plain one. */
    val avoided = mutableListOf<List<List<LatLon>>>()

    /** The dispatcher each request came in on, in step with [requests]. */
    val dispatchers = mutableListOf<ContinuationInterceptor?>()
    var answer: (List<Waypoint>) -> Route = { waypoints -> route(waypoints.map { it.position }) }

    /** The answer to a request that keeps out of rings: by default the one [answer] gives. */
    var around: (List<Waypoint>, List<List<LatLon>>) -> Route = { waypoints, _ -> answer(waypoints) }

    override suspend fun route(waypoints: List<Waypoint>): Route = route(waypoints, emptyList())

    override suspend fun route(waypoints: List<Waypoint>, avoid: List<List<LatLon>>): Route {
        requests += waypoints
        avoided.add(avoid)
        dispatchers += currentCoroutineContext()[ContinuationInterceptor]
        return if (avoid.isEmpty()) answer(waypoints) else around(waypoints, avoid)
    }
}

internal class FakeLocationSource : LocationSource {
    val fixes = MutableSharedFlow<Fix>(replay = 1)
    var current: Fix? = null
    var failure: Exception? = null
    var updatesRequested = 0

    /** The answer of a precise [current] ask; null is no fix in time. */
    var preciseCurrent: Fix? = null
    var preciseFailure: Exception? = null

    var readiness = app.brokoli5191.umweg.core.data.location.LocationReadiness.Ready

    /** A balanced ask that never answers (Play services hangs). */
    var hangs = false

    override fun readiness() = readiness

    /** The balanced asks of [current]. */
    var currentCalls = 0

    /** The precise asks of [current]. */
    var preciseCalls = 0

    override suspend fun current(precise: Boolean): Fix? {
        if (precise) {
            preciseCalls++
            return preciseFailure?.let { throw it } ?: preciseCurrent
        }
        currentCalls++
        if (hangs) delay(Long.MAX_VALUE)
        return failure?.let { throw it } ?: current
    }

    override fun updates(precise: Boolean): Flow<Fix> {
        updatesRequested++
        return fixes
    }
}

internal class FakePlaces : PlaceCatalog {
    data class Find(val box: BoundingBox, val language: String)

    val finds = mutableListOf<Find>()
    val details = mutableListOf<Pair<String, List<String>>>()
    var places: List<Poi> = emptyList()
    var trees: List<TreePoint> = emptyList()
    var treeCredits: Map<String, Attribution> = emptyMap()
    var packs: List<CityPack> = emptyList()
    var languages: List<String> = listOf("de", "en")
    var failure: Exception? = null

    /** The ids of the sources [find] says it could not ask. */
    var failedSources: List<String> = emptyList()

    /** Thrown by [find] from this call on (counted from 1), if set. */
    var failureFromFind: Int? = null

    /** Thrown by [details], if set. */
    var detailsFailure: Exception? = null

    /** How long looking up details takes. */
    var detailsMillis = 0L

    /** How long finding places takes. */
    var findMillis = 0L

    /** "forget" and "find" in the order they were called. */
    val calls = mutableListOf<String>()

    override fun forgetFailures() {
        calls += "forget"
    }

    override suspend fun find(box: BoundingBox, appLanguage: String): PlaceCatalog.Found {
        calls += "find"
        finds += Find(box, appLanguage)
        delay(findMillis)
        failure?.let { throw it }
        failureFromFind?.let { if (finds.size >= it) throw IOException("offline") }
        return PlaceCatalog.Found(PoiBatch(places, trees), packs, languages, failed = failedSources, treeCredits = treeCredits)
    }

    override suspend fun details(poi: Poi, languages: List<String>): Poi {
        details += poi.id to languages
        delay(detailsMillis)
        detailsFailure?.let { throw it }
        return poi.copy(text = Text("More about ${poi.name}.", languages.first()))
    }

    override suspend fun packs(): List<CityPack> = packs
}

internal class FakeVisits : VisitLog {
    val recorded = mutableListOf<Poi>()

    /** Ids of places walked past lately. */
    var recent: Set<String> = emptySet()

    /** Thrown by [recent], if set. */
    var failure: Exception? = null

    override suspend fun record(places: List<Poi>) {
        recorded += places
    }

    override suspend fun recent(): RecentVisits {
        failure?.let { throw it }
        return RecentVisits(recent)
    }
}

internal fun poi(id: String, category: Category, position: LatLon, name: String? = id, source: SourceKind = SourceKind.OpenStreetMap) =
    Poi(id = id, category = category, position = position, attribution = Attribution(source, "ODbL"), name = name)

internal val Here = LatLon(48.2, 16.37)
internal val There = LatLon(48.21, 16.38)

internal fun place(name: String, position: LatLon = There) = Place("test:$name", name, listOf("Somewhere"), position)

internal fun route(points: List<LatLon>, seconds: Double = 600.0, meters: Double = 800.0) =
    Route(points, lengthMeters = meters, durationSeconds = seconds, maneuvers = emptyList())

/** The walk through [waypoints] along straight lines, a quarter longer through the streets, at 1.25 m/s. */
internal fun walked(waypoints: List<Waypoint>): Route {
    val path = waypoints.map { it.position }
    val meters = 1.25 * path.lengthMeters()
    return Route(path, lengthMeters = meters, durationSeconds = meters / 1.25, maneuvers = emptyList())
}
