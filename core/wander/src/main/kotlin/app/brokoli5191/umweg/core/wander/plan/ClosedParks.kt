package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.OpeningHours
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Poi
import java.time.LocalDateTime

/**
 * Whether the park may be closed at some minute from [from] to [until] (docs/SPEC.md, section 5):
 * its opening hours say so, or they say something [OpeningHours] does not read. A park without
 * opening hours is open.
 */
fun ParkArea.mayBeClosed(from: LocalDateTime, until: LocalDateTime): Boolean {
    val value = openingHours ?: return false
    val hours = OpeningHours.parse(value) ?: return true
    return !hours.isOpenThroughout(from, until)
}

/**
 * [candidates] without those that would lead a walk from [from] to [until] into a park that may
 * be closed then ([ParkArea.mayBeClosed]): such a park itself, and a place or a tree-lined
 * stretch whose position or either end lies on the ground of such a park among [places]. A
 * place that is no park, or a park whose ground is not known, is kept.
 */
fun withoutClosedParks(candidates: List<Candidate>, places: List<Poi>, from: LocalDateTime, until: LocalDateTime): List<Candidate> {
    val closed = places.mapNotNull { it.park }.distinct().filter { it.mayBeClosed(from, until) }
    if (closed.isEmpty()) return candidates
    val grounds = closed.mapNotNull { park -> BoundingBox.around(park.rings.flatten())?.let { it to park.rings } }
    fun inClosedPark(point: LatLon) = grounds.any { (box, rings) -> point in box && Parks.contains(rings, point) }
    return candidates.filterNot { candidate ->
        candidate.poi.park in closed ||
            inClosedPark(candidate.poi.position) ||
            candidate.ends?.let { (a, b) -> inClosedPark(a) || inClosedPark(b) } == true
    }
}
