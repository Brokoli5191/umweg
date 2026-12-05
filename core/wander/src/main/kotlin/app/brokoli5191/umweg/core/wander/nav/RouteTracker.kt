package app.brokoli5191.umweg.core.wander.nav

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.Route
import kotlin.math.abs

/**
 * How far along a route the walker is.
 *
 * @property alongMeters along the route's path, to the point of it nearest the walker.
 * @property offMeters how far the walker is from that point.
 * @property remainingMeters what is left of the route's length.
 * @property remainingSeconds what is left of the route's duration, at the router's pace.
 * @property next the next maneuver, or null when none is left.
 * @property arrived the walker has reached the end of the route.
 * @property atEnd the fix maps to the end of the route, however far beside it: [arrived] without
 * the check on [offMeters].
 */
data class RouteProgress(
    val alongMeters: Double,
    val offMeters: Double,
    val remainingMeters: Double,
    val remainingSeconds: Double,
    val next: UpcomingManeuver?,
    val arrived: Boolean,
    val atEnd: Boolean = arrived,
) {
    val onRoute: Boolean get() = offMeters <= RouteTracker.ON_ROUTE_METERS
}

/** The maneuver at [index] in the route's list, [distanceMeters] ahead along the route. */
data class UpcomingManeuver(val index: Int, val maneuver: Maneuver, val distanceMeters: Double)

/**
 * Follows the walker along [route], fix by fix.
 *
 * A fix is matched near where the last one was, from [BACK_METERS] behind to [AHEAD_METERS]
 * ahead, so a walk that uses a street twice (out to a stop in a dead end and back) is followed
 * pass by pass. Where two passes are about as near, the one that runs the way the walker is
 * heading wins, then the one that continues the walk. Only when nothing in that window is
 * within [ON_ROUTE_METERS] is the whole route searched, for a walker who skipped ahead, unless
 * the fix is a poor one (see `update`).
 */
class RouteTracker(val route: Route) {
    private val path = route.path
    private val cumulative = DoubleArray(path.size).also { along ->
        for (i in 1 until path.size) along[i] = along[i - 1] + path[i - 1].distanceTo(path[i])
    }

    /** The path's length measured along it; [Route.lengthMeters] is the router's own figure. */
    val pathMeters: Double = cumulative.lastOrNull() ?: 0.0

    private var lastAlong = 0.0
    private var lastPosition: LatLon? = path.firstOrNull()

    /** Where the walker's heading was last measured from, and that heading (east, north; unit length). */
    private var headingFrom: LatLon? = null
    private var heading: Vec? = null

    /** The index of the last maneuver passed; -1 before the first. */
    private var passed = -1

    /** Where [maneuver] begins, along the path. */
    fun alongOf(maneuver: Maneuver): Double = if (path.isEmpty()) 0.0 else cumulative[maneuver.pathIndex.coerceIn(0, path.lastIndex)]

    /**
     * With [allowJump] false (a poor fix), the route is only followed from where it was, never searched whole.
     * A fix that maps to the end of the route is kept only if it is an arrival (on the route) and [mayArrive]
     * (the fix is good enough to reach the end); any other fix there is reported as `atEnd` but the tracker
     * stays where it was, as if the fix had not come.
     */
    fun update(position: LatLon, allowJump: Boolean = true, mayArrive: Boolean = true): RouteProgress {
        val newHeading = measureHeading(position)
        val predicted = lastAlong + (lastPosition?.distanceTo(position) ?: 0.0)
        val window = match(position, lastAlong - BACK_METERS, lastAlong + AHEAD_METERS, predicted, newHeading?.second ?: heading)
        val skipped = if (allowJump && (window == null || window.offMeters > ON_ROUTE_METERS)) {
            match(position, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, predicted, newHeading?.second ?: heading)
                ?.takeIf { it.offMeters <= ON_ROUTE_METERS }
        } else {
            null
        }
        val matched = skipped ?: window ?: Match(0.0, path.firstOrNull()?.distanceTo(position) ?: 0.0)
        // A jump can go back as well as ahead; the maneuvers passed are counted afresh.
        var newPassed = if (skipped != null) -1 else passed
        val maneuvers = route.maneuvers
        while (newPassed + 1 < maneuvers.size && alongOf(maneuvers[newPassed + 1]) <= matched.alongMeters) newPassed++
        val atEnd = pathMeters - matched.alongMeters <= ARRIVAL_METERS
        val arrived = atEnd && matched.offMeters <= ON_ROUTE_METERS

        if (!atEnd || (arrived && mayArrive)) {
            newHeading?.let {
                headingFrom = it.first
                heading = it.second
            }
            passed = newPassed
            lastAlong = matched.alongMeters
            lastPosition = position
        }

        val left = if (pathMeters > 0.0) (1 - matched.alongMeters / pathMeters).coerceIn(0.0, 1.0) else 0.0
        return RouteProgress(
            alongMeters = matched.alongMeters,
            offMeters = matched.offMeters,
            remainingMeters = route.lengthMeters * left,
            remainingSeconds = route.durationSeconds * left,
            next = maneuvers.getOrNull(newPassed + 1)?.let { maneuver ->
                UpcomingManeuver(newPassed + 1, maneuver, (alongOf(maneuver) - matched.alongMeters).coerceAtLeast(0.0))
            },
            arrived = arrived,
            atEnd = atEnd,
        )
    }

    /**
     * Where the heading would be measured from, and the heading, once [position] is taken in;
     * null when it stays as it is. The very first fix only sets where to measure from.
     */
    private fun measureHeading(position: LatLon): Pair<LatLon, Vec?>? {
        val from = headingFrom ?: return position to heading
        val moved = LocalFrame(from).point(position)
        return if (moved.length >= HEADING_METERS) position to moved.unit() else null
    }

    private data class Match(val alongMeters: Double, val offMeters: Double, val direction: Vec = Vec(0.0, 0.0))

    /**
     * The point of the segments between [from] and [to] (along the path) that [position] is
     * on: one of the nearest, preferring the way the walker heads, then [predicted].
     */
    private fun match(position: LatLon, from: Double, to: Double, predicted: Double, walking: Vec?): Match? {
        if (path.size < 2) return null
        val frame = LocalFrame(position)
        val matches = ArrayList<Match>()
        for (i in 0 until path.size - 1) {
            if (cumulative[i + 1] < from || cumulative[i] > to) continue
            val a = frame.point(path[i])
            val ab = frame.point(path[i + 1]) - a
            // Infix calls bind looser than arithmetic: keep the parentheses.
            val t = if (ab.length == 0.0) 0.0 else (((-a) dot ab) / (ab dot ab)).coerceIn(0.0, 1.0)
            matches += Match(cumulative[i] + t * (cumulative[i + 1] - cumulative[i]), (a + ab * t).length, ab.unit())
        }
        val nearest = matches.minOfOrNull { it.offMeters } ?: return null
        val near = matches.filter { it.offMeters <= nearest + TIE_METERS }
        // Two passes along one street are equally near; the walker's heading tells them apart.
        val sameWay = if (walking == null) {
            emptyList()
        } else {
            near.filter { it.offMeters <= nearest + SAME_STREET_METERS && (it.direction dot walking) > 0 }
        }
        return sameWay.ifEmpty { near }.minBy { it.offMeters + CONTINUITY * abs(it.alongMeters - predicted) }
    }

    companion object {
        /** docs/SPEC.md, flow C: farther than this from the route is off it. */
        const val ON_ROUTE_METERS = 30.0

        /** The end of the route this close, along it, is the destination reached. */
        const val ARRIVAL_METERS = 25.0

        /** How far back from the last match a fix is looked for, for a walker who stepped back. */
        const val BACK_METERS = 20.0

        /** How far ahead a fix is looked for before the whole route is searched. */
        const val AHEAD_METERS = 200.0

        /** Points this much farther than the nearest are taken as about as near. */
        private const val TIE_METERS = 10.0

        /** Points this much farther than the nearest may be the same street, walked the other way. */
        private const val SAME_STREET_METERS = 5.0

        /** Meters off the route a meter away from the expected point is worth, among the about as near. */
        private const val CONTINUITY = 0.25

        /** The walker's heading is measured over at least this distance. */
        private const val HEADING_METERS = 5.0
    }
}
