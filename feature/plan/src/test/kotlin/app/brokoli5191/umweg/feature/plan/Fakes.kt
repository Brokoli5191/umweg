package app.brokoli5191.umweg.feature.plan

import app.brokoli5191.umweg.core.data.geocode.Geocoder
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.data.location.LocationSource
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.Waypoint
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

internal class FakeGeocoder : Geocoder {
    data class Request(val query: String, val near: LatLon?, val language: String)

    val requests = mutableListOf<Request>()
    var places: (String) -> List<Place> = { query -> listOf(place(query)) }
    var failure: IOException? = null

    override suspend fun search(query: String, near: LatLon?, language: String): List<Place> {
        requests += Request(query, near, language)
        failure?.let { throw it }
        return places(query)
    }
}

internal class FakeRouter : Router {
    val requests = mutableListOf<List<Waypoint>>()
    var answer: (List<Waypoint>) -> Route = { waypoints -> route(waypoints.map { it.position }) }

    override suspend fun route(waypoints: List<Waypoint>): Route {
        requests += waypoints
        return answer(waypoints)
    }
}

internal class FakeLocationSource : LocationSource {
    val fixes = MutableSharedFlow<Fix>(replay = 1)
    var current: Fix? = null
    var updatesRequested = 0

    override suspend fun current(): Fix? = current

    override fun updates(precise: Boolean): Flow<Fix> {
        updatesRequested++
        return fixes
    }
}

internal val Here = LatLon(48.2, 16.37)
internal val There = LatLon(48.21, 16.38)

internal fun place(name: String, position: LatLon = There) = Place("test:$name", name, listOf("Somewhere"), position)

internal fun route(points: List<LatLon>, seconds: Double = 600.0) = Route(points, lengthMeters = 800.0, durationSeconds = seconds, maneuvers = emptyList())
