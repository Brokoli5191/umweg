package app.brokoli5191.umweg.core.wander.route

import app.brokoli5191.umweg.core.wander.geo.LatLon

/** Plans walking routes. The implementation decides the service and the instruction language. */
interface Router {
    /**
     * The walking route from the first to the last of [waypoints], in order.
     *
     * @throws RoutingException if there is no route or the service cannot answer.
     */
    suspend fun route(waypoints: List<Waypoint>): Route

    /**
     * The walking route through [waypoints] as [route] finds it, but on no way that crosses or
     * lies inside one of the closed rings of [avoid] (lists of points whose first and last are
     * the same). A router that cannot keep off areas finds the route as [route] does.
     *
     * @throws RoutingException as [route] does, also where the rings leave no route.
     */
    suspend fun route(waypoints: List<Waypoint>, avoid: List<List<LatLon>>): Route = route(waypoints)
}

/**
 * A point the route has to reach. A [passThrough] point is walked past without stopping,
 * so it adds no arrival and no departure; the walk may turn around there if it has to.
 */
data class Waypoint(val position: LatLon, val passThrough: Boolean = false)

/** A planned walk: the path, its totals and the turn-by-turn maneuvers. */
data class Route(
    val path: List<LatLon>,
    val lengthMeters: Double,
    val durationSeconds: Double,
    val maneuvers: List<Maneuver>,
)

data class Maneuver(
    val kind: ManeuverKind,
    /** Written instruction in the language the router was asked for, or its fallback. */
    val instruction: String,
    val lengthMeters: Double,
    val durationSeconds: Double,
    /** Index into [Route.path] where the maneuver begins. */
    val pathIndex: Int,
)

/** What the walker does at a maneuver; it picks the arrow glyph. */
enum class ManeuverKind {
    Depart,
    Straight,
    SlightLeft,
    Left,
    SharpLeft,
    SlightRight,
    Right,
    SharpRight,
    UTurn,
    Stairs,
    Arrive,
    Other,
}

class RoutingException(val reason: Reason, message: String, cause: Throwable? = null) : Exception(message, cause) {
    enum class Reason {
        /** The places cannot be connected on foot (or are not near a path). */
        NoRoute,

        /** The places are too far apart for the service. */
        TooFar,

        /** The service could not be reached or failed. */
        Unavailable,
    }
}
