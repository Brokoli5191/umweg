package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.OpeningHours
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Poi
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
