package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.lengthMeters
import app.brokoli5191.umweg.core.wander.poi.OpeningHours
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import java.time.ZonedDateTime

/**
 * Whether the park may be closed at some minute from [from] to [until] (docs/SPEC.md, section 5),
 * as the clocks of [from]'s time zone show them: its opening hours say so, or they say something
 * [OpeningHours] does not read. A park without opening hours is open.
 */
fun ParkArea.mayBeClosed(from: ZonedDateTime, until: ZonedDateTime): Boolean {
    val value = openingHours ?: return false
    val hours = OpeningHours.parse(value) ?: return true
    return !hours.isOpenThroughout(from, until)
}

/**
 * Time for the stops on top of the longest walk, while looking for parks that may close on the
 * way: two minutes at each of the [WanderPlanner.MAX_STOPS] stops a walk can have, to read its
 * card and look at the place. Gates are often locked a little before the time on the sign, too.
 */
const val STOPS_MARGIN_SECONDS: Long = 2L * 60 * WanderPlanner.MAX_STOPS

/** The places among [places] that stand for a park that may be closed from [from] to [until] ([ParkArea.mayBeClosed]). */
fun closedParks(places: List<Poi>, from: ZonedDateTime, until: ZonedDateTime): List<Poi> =
    places.filter { it.park?.mayBeClosed(from, until) == true }

/**
 * [candidates] without those that would lead a walk into one of the [closed] parks
 * ([closedParks]): such a park itself, found by its id also where the candidate no longer
 * carries its ground (parks switched off), and a place or a tree-lined stretch whose position or
 * either end lies on the ground of such a park. A place that is no park, or a park whose ground
 * is not known, is kept.
 */
fun withoutClosedParks(candidates: List<Candidate>, closed: List<Poi>): List<Candidate> {
    if (closed.isEmpty()) return candidates
    val ids = closed.mapTo(HashSet()) { it.id }
    val parks = closed.mapNotNullTo(HashSet()) { it.park }
    val grounds = parks.mapNotNull { park -> BoundingBox.around(park.rings.flatten())?.let { it to park.rings } }
    fun inClosedPark(point: LatLon) = grounds.any { (box, rings) -> point in box && Parks.contains(rings, point) }
    return candidates.filterNot { candidate ->
        candidate.poi.id in ids ||
            candidate.poi.park in parks ||
            inClosedPark(candidate.poi.position) ||
            candidate.ends?.let { (a, b) -> inClosedPark(a) || inClosedPark(b) } == true
    }
}

/**
 * A walk that runs less than this far in a park only grazes it: an outline drawn across the
 * pavement, or a corner cut. Of 15 live walks (docs/DATA_SOURCES.md), one grazed a park for
 * 3.5 m, and the shortest way through one ran 21 m in it.
 */
const val CROSSING_METERS = 10.0

/** How far the ring of a park sent to the router may lie inside its outline ([Parks.shrunk]). */
const val AVOID_TOLERANCE_METERS = 10.0

/**
 * The points one request may give its rings to avoid, all rings together, each counted with
 * its first point again: the limit of Valhalla on the FOSSGIS servers (docs/DATA_SOURCES.md).
 */
const val MAX_AVOID_POINTS = 100

/**
 * The perimeter of all rings of one request, in meters: the FOSSGIS servers take 10,000, and
 * measure on a slightly larger earth.
 */
const val MAX_AVOID_PERIMETER_METERS = 9_900.0

/**
 * The rings a walk through [waypoints] keeps out of, where [walked] runs through one of the
 * [closed] parks: the outer rings ([Parks.outer]) it runs in for more than [CROSSING_METERS],
 * the longest way through first, each with fewer points ([Parks.shrunk]), as many as fit
 * [MAX_AVOID_POINTS] and [MAX_AVOID_PERIMETER_METERS] together. A ring that holds one of the
 * [waypoints] is left out: no walk to that point keeps out of it. Empty for a walk that runs
 * through no such park.
 */
fun ringsToAvoid(walked: Route, closed: List<ParkArea>, waypoints: List<Waypoint>): List<List<LatLon>> {
    if (closed.isEmpty()) return emptyList()
    val box = BoundingBox.around(walked.path) ?: return emptyList()
    val through = closed.distinct().flatMap { Parks.outer(it.rings) }
        .filter { ring -> BoundingBox.around(ring)?.let { it meets box } == true }
        .filter { ring -> waypoints.none { Parks.contains(listOf(ring), it.position) } }
        .map { ring -> ring to Parks.metersInside(listOf(ring), walked.path) }
        .filter { (_, meters) -> meters > CROSSING_METERS }
        .sortedByDescending { (_, meters) -> meters }
    val rings = mutableListOf<List<LatLon>>()
    var points = 0
    var perimeter = 0.0
    for ((ring, _) in through) {
        val shrunk = Parks.shrunk(ring, AVOID_TOLERANCE_METERS)
        val length = shrunk.lengthMeters()
        if (points + shrunk.size > MAX_AVOID_POINTS || perimeter + length > MAX_AVOID_PERIMETER_METERS) continue
        rings += shrunk
        points += shrunk.size
        perimeter += length
    }
    return rings
}

/**
 * [walked], the walk through [waypoints], or where it runs through one of the [closed] parks
 * ([ringsToAvoid]), the router's walk through the same waypoints around them: one more request,
 * only for a walk through such a park. Where that request fails or finds no walk, [walked]
 * stays.
 */
suspend fun Router.keepingOutOf(closed: List<ParkArea>, waypoints: List<Waypoint>, walked: Route): Route {
    val rings = ringsToAvoid(walked, closed, waypoints)
    if (rings.isEmpty()) return walked
    return try {
        around(waypoints, rings) ?: walked
    } catch (_: RoutingException) {
        walked
    }
}

/**
 * The walk through [waypoints] that keeps out of [rings], or null if the router finds none.
 *
 * @throws RoutingException if the router cannot be reached ([RoutingException.Reason.Unavailable]):
 *   that is no answer about a way around, so a caller that remembers the answer does not.
 */
suspend fun Router.around(waypoints: List<Waypoint>, rings: List<List<LatLon>>): Route? = try {
    route(waypoints, rings)
} catch (e: RoutingException) {
    if (e.reason == RoutingException.Reason.Unavailable) throw e
    null
}

/** Whether the two boxes share a point. */
private infix fun BoundingBox.meets(other: BoundingBox): Boolean =
    south <= other.north && other.south <= north && west <= other.east && other.west <= east
