package app.brokoli5191.umweg.feature.plan.timing

import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.data.places.PlaceCatalog
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.Waypoint
import java.util.Collections

/** A span of time by [System.nanoTime], with what it was. */
internal class Span(val what: String, val startNanos: Long, val endNanos: Long)

/** Notes when each route was asked for and when it came, throttle included. */
internal class TimedRouter(private val router: Router) : Router {
    private val log = Collections.synchronizedList(mutableListOf<Span>())

    fun spans(): List<Span> = synchronized(log) { log.toList() }

    override suspend fun route(waypoints: List<Waypoint>): Route = timed(waypoints) { router.route(waypoints) }

    override suspend fun route(waypoints: List<Waypoint>, avoid: List<List<LatLon>>): Route =
        timed(waypoints) { router.route(waypoints, avoid) }

    private inline fun timed(waypoints: List<Waypoint>, route: () -> Route): Route {
        val start = System.nanoTime()
        try {
            return route()
        } finally {
            log += Span("route ${waypoints.size}", start, System.nanoTime())
        }
    }
}

/** Notes when each search for places began and ended. */
internal class TimedCatalog(val catalog: PlaceCatalog) : PlaceCatalog {
    private val log = Collections.synchronizedList(mutableListOf<Span>())

    fun spans(): List<Span> = synchronized(log) { log.toList() }

    override suspend fun find(box: BoundingBox, appLanguage: String): PlaceCatalog.Found {
        val start = System.nanoTime()
        try {
            return catalog.find(box, appLanguage)
        } finally {
            log += Span("find", start, System.nanoTime())
        }
    }

    override suspend fun details(poi: Poi, languages: List<String>): Poi = catalog.details(poi, languages)

    override suspend fun packs(): List<CityPack> = catalog.packs()

    override fun forgetFailures() = catalog.forgetFailures()
}
