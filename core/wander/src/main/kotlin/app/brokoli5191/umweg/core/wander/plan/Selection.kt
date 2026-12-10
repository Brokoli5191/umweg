package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.Poi
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * A place the walk may visit: a point, or a stretch (a tree-lined street) that the walk
 * follows from one end to the other. A stretch's [Poi.position] is its midpoint.
 */
data class Candidate(val poi: Poi, val ends: Pair<LatLon, LatLon>? = null) {
    /** The length of the stretch, walked along the street; zero for a point. */
    val lengthMeters: Double = ends?.let { it.first.distanceTo(it.second) } ?: 0.0

    /** The waypoints the walk needs for it: a stretch has two, its ends. */
    val waypoints: Int get() = if (ends == null) 1 else 2
}

/** A candidate in the walk: a stretch is entered at [entry] and left at [exit]. */
internal data class Visit(val candidate: Candidate, val reversed: Boolean = false) {
    val entry: LatLon = candidate.ends?.let { if (reversed) it.second else it.first } ?: candidate.poi.position
    val exit: LatLon = candidate.ends?.let { if (reversed) it.first else it.second } ?: candidate.poi.position

    fun flipped(): Visit = if (candidate.ends == null) this else copy(reversed = !reversed)
}

/**
 * Estimates walk lengths (docs/SPEC.md, section 5): the real baseline length plus the detour
 * the visits add, the detour taken as the straight-line distances times [circuity], and
 * [waypointMeters] for each waypoint a visit adds. A stretch is a straight street, walked at its
 * own length.
 */
internal class Estimator(
    private val start: LatLon,
    private val end: LatLon,
    val baselineMeters: Double,
    private val circuity: Double,
    val waypointMeters: Double = 0.0,
) {
    private val direct = start.distanceTo(end)
    private val frame = LocalFrame(start)
    private val axis = frame.point(end)

    /**
     * How far [place] lies to the side of the straight line from start to end, in meters; 0 for
     * a place behind the start or past the destination, which is no place beside the way.
     */
    fun reach(place: LatLon): Double {
        val length2 = axis dot axis
        if (length2 == 0.0) return 0.0
        val v = frame.point(place)
        val along = (v dot axis) / length2
        if (along < 0.0 || along > 1.0) return 0.0
        return abs(axis cross v) / sqrt(length2)
    }

    fun total(visits: List<Visit>): Double {
        var connectors = 0.0
        var walked = 0.0
        var at = start
        for (visit in visits) {
            connectors += at.distanceTo(visit.entry)
            walked += visit.candidate.lengthMeters
            at = visit.exit
        }
        connectors += at.distanceTo(end)
        return baselineMeters + circuity * (connectors - direct) + walked + waypointMeters * visits.sumOf { it.candidate.waypoints }
    }

    /** What putting [visit] between [before] and [after] adds to the walk. */
    fun added(before: LatLon, visit: Visit, after: LatLon): Double =
        circuity * (before.distanceTo(visit.entry) + visit.exit.distanceTo(after) - before.distanceTo(after)) + visit.candidate.lengthMeters +
            waypointMeters * visit.candidate.waypoints

    /** The cheapest place and direction to put [candidate] into [visits]. */
    fun cheapestInsertion(visits: List<Visit>, candidate: Candidate): Insertion {
        val ways = listOfNotNull(Visit(candidate), Visit(candidate, reversed = true).takeIf { candidate.ends != null })
        var best: Insertion? = null
        for (index in 0..visits.size) {
            val before = if (index == 0) start else visits[index - 1].exit
            val after = if (index == visits.size) end else visits[index].entry
            for (visit in ways) {
                val added = added(before, visit, after)
                if (best == null || added < best.added) best = Insertion(visit, index, added)
            }
        }
        return checkNotNull(best)
    }

    /** What the walk saves without the visit at [index]. */
    fun saved(visits: List<Visit>, index: Int): Double = total(visits) - total(visits.filterIndexed { i, _ -> i != index })

    data class Insertion(val visit: Visit, val index: Int, val added: Double) {
        fun into(visits: List<Visit>): List<Visit> = visits.toMutableList().apply { add(index, visit) }
    }
}

/**
 * Greedy insertion (docs/SPEC.md, section 5, step 5): again and again, the candidate with the
 * best [valueRatio] at its cheapest place, as long as the estimated walk stays within
 * [budgetMeters], up to [maxStops] with [maxWaypoints] between them. A place within
 * [SAME_STOP_METERS] of a stop already chosen is passed there anyway and is not chosen. Equal
 * ratios are places of equal score that both cost less than their share of the allowance (see
 * [costFloor]); of those the one that lies farther to the side of the straight way
 * ([Estimator.reach]) wins, so that a bigger allowance is used, then the smaller id. (Taking
 * the cheaper one instead gives the same eight places on the way at every level of the slider
 * wherever eight of the best score lie on the way. Taking the dearer one sends the walk back
 * behind the start, past the destination and around the stops it has: per meter of offset
 * those cost the most.) A place with a score of 0 or less is never chosen. The [first]
 * candidate, if any, is chosen before the others, whatever its ratio (see [parkStop]).
 */
internal fun select(
    candidates: List<Candidate>,
    estimator: Estimator,
    budgetMeters: Double,
    score: (Poi) -> Double,
    maxStops: Int,
    maxWaypoints: Int,
    first: Candidate? = null,
): List<Visit> {
    var visits = emptyList<Visit>()
    var total = estimator.total(visits)
    var waypoints = 0
    val remaining = candidates.sortedBy { it.poi.id }.toMutableList()
    if (first != null && first.waypoints <= maxWaypoints && maxStops > 0) {
        val insertion = estimator.cheapestInsertion(visits, first)
        visits = insertion.into(visits)
        total += insertion.added
        waypoints += first.waypoints
        remaining.remove(first)
    }
    val floor = costFloor(budgetMeters - estimator.baselineMeters, maxStops)
    while (visits.size < maxStops) {
        var best: Estimator.Insertion? = null
        var bestRatio = 0.0
        for (candidate in remaining) {
            if (waypoints + candidate.waypoints > maxWaypoints) continue
            if (score(candidate.poi) <= 0.0) continue
            if (visits.any { it.candidate.isNear(candidate) }) continue
            val insertion = estimator.cheapestInsertion(visits, candidate)
            if (total + insertion.added > budgetMeters) continue
            val ratio = valueRatio(score(candidate.poi), insertion.added, floor, estimator.waypointMeters * candidate.waypoints)
            if (best == null || ratio > bestRatio || (ratio == bestRatio && estimator.reach(candidate.poi.position) > estimator.reach(best.visit.candidate.poi.position))) {
                best = insertion
                bestRatio = ratio
            }
        }
        if (best == null) break
        visits = best.into(visits)
        total += best.added
        waypoints += best.visit.candidate.waypoints
        remaining.remove(best.visit.candidate)
    }
    return visits
}

/**
 * Orders [visits] along the way from start to end (docs/SPEC.md, section 5): by their
 * projection onto the line from start to end, each stretch walked in that direction; then a
 * 2-opt pass removes crossings, and each stretch is turned if the other way is shorter.
 */
internal fun order(visits: List<Visit>, start: LatLon, end: LatLon, estimator: Estimator): List<Visit> {
    if (visits.size < 2 && visits.none { it.candidate.ends != null }) return visits
    val frame = LocalFrame(start)
    val axis = frame.point(end)
    val axisLength2 = axis dot axis
    fun projection(p: LatLon): Double = if (axisLength2 == 0.0) 0.0 else (frame.point(p) dot axis) / axisLength2
    var ordered = visits
        .map { visit ->
            val ends = visit.candidate.ends ?: return@map Visit(visit.candidate)
            Visit(visit.candidate, reversed = projection(ends.second) < projection(ends.first))
        }
        .sortedWith(compareBy<Visit> { projection(it.candidate.poi.position) }.thenBy { it.candidate.poi.id })
    ordered = twoOpt(ordered, estimator)
    // Each stretch the shorter way round, given its neighbors.
    ordered = ordered.indices.fold(ordered) { current, i ->
        val turned = current.toMutableList().apply { set(i, current[i].flipped()) }
        if (estimator.total(turned) < estimator.total(current) - EPSILON_METERS) turned else current
    }
    return ordered
}

/** Reverses runs of the walk as long as that makes it shorter. */
internal fun twoOpt(visits: List<Visit>, estimator: Estimator): List<Visit> {
    var current = visits
    var currentTotal = estimator.total(current)
    var improved = true
    var rounds = 0
    while (improved && rounds++ < MAX_TWO_OPT_ROUNDS) {
        improved = false
        loop@ for (i in 0 until current.size - 1) {
            for (k in i + 1 until current.size) {
                val candidate = current.subList(0, i) +
                    current.subList(i, k + 1).reversed().map { it.flipped() } +
                    current.subList(k + 1, current.size)
                val total = estimator.total(candidate)
                if (total < currentTotal - EPSILON_METERS) {
                    current = candidate
                    currentTotal = total
                    improved = true
                    break@loop
                }
            }
        }
    }
    return current
}

/**
 * The park the walk keeps a stop for (docs/SPEC.md, section 5, step 5), so that a walk goes
 * through a park even where places of a higher score lie closer to the way: of [candidates]
 * whose park is at least [WanderPlanner.MIN_PARK_DEPTH_METERS] deep ([depths], by id) and whose
 * visit alone adds at most [WanderPlanner.MAX_PARK_SHARE] of the allowance (what [budgetMeters]
 * leaves beyond the direct walk), the one that goes deepest into a park per meter of detour,
 * the detour counted at least as [floor] (see [costFloor]): within its share of the allowance
 * the deepest park wins. Then the smaller id. Null if there is none.
 */
internal fun parkStop(candidates: List<Candidate>, depths: Map<String, Double>, estimator: Estimator, budgetMeters: Double, floor: Double): Candidate? {
    val share = WanderPlanner.MAX_PARK_SHARE * (budgetMeters - estimator.baselineMeters)
    return candidates
        .mapNotNull { candidate ->
            val depth = depths[candidate.poi.id]?.takeIf { it >= WanderPlanner.MIN_PARK_DEPTH_METERS } ?: return@mapNotNull null
            val added = estimator.cheapestInsertion(emptyList(), candidate).added
            // The way from the street to the park and back, which every stop costs, is not held against its share.
            val waypoints = estimator.waypointMeters * candidate.waypoints
            if (added - waypoints > share) null else candidate to valueRatio(depth, added, floor, waypoints)
        }
        .maxWithOrNull(compareBy<Pair<Candidate, Double>> { it.second }.thenByDescending { it.first.poi.id })
        ?.first
}

/** A stop right on the way still costs this much, so its ratio stays finite. */
internal const val MIN_COST_METERS = 10.0

/** Places closer than this to a stop already chosen are passed there anyway; the walk skips them. */
internal const val SAME_STOP_METERS = 30.0

/**
 * The cost every stop is counted with at least: its fair share of the extra [allowanceMeters]
 * (the budget less the direct walk) for [maxStops] stops, never below [MIN_COST_METERS]. In a
 * dense city many places lie right on the way and would all tie at the top of the ratio; within
 * its share a stop's cost does not count against it, so the score decides and a bigger
 * allowance reaches further out.
 */
internal fun costFloor(allowanceMeters: Double, maxStops: Int): Double = max(MIN_COST_METERS, allowanceMeters / maxStops)

/**
 * What a stop is worth per meter: its [score] over its [cost], of which the part beyond what its
 * [waypoints] add (the way from the street to each and back, [Estimator.waypointMeters]) is
 * counted at least as [floor]. The floor is held against what the straight lines add, so that
 * the waypoints' meters, which every stop costs, do not use up a stop's share of the allowance.
 */
internal fun valueRatio(score: Double, cost: Double, floor: Double, waypoints: Double = 0.0): Double =
    score / (max(cost - waypoints, floor) + waypoints)

internal fun Candidate.isNear(other: Candidate): Boolean = poi.position.distanceTo(other.poi.position) < SAME_STOP_METERS

private const val EPSILON_METERS = 0.01
private const val MAX_TWO_OPT_ROUNDS = 100
