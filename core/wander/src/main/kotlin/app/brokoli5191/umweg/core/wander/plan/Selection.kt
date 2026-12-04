package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.Poi
import kotlin.math.max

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
 * the visits add, the detour taken as the straight-line distances times [circuity]. A stretch
 * is a straight street, walked at its own length.
 */
internal class Estimator(
    private val start: LatLon,
    private val end: LatLon,
    private val baselineMeters: Double,
    private val circuity: Double,
) {
    private val direct = start.distanceTo(end)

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
        return baselineMeters + circuity * (connectors - direct) + walked
    }

    /** What putting [visit] between [before] and [after] adds to the walk. */
    fun added(before: LatLon, visit: Visit, after: LatLon): Double =
        circuity * (before.distanceTo(visit.entry) + visit.exit.distanceTo(after) - before.distanceTo(after)) + visit.candidate.lengthMeters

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
 * best score per added meter at its cheapest place, as long as the estimated walk stays within
 * [budgetMeters], up to [maxStops] with [maxWaypoints] between them.
 */
internal fun select(
    candidates: List<Candidate>,
    estimator: Estimator,
    budgetMeters: Double,
    score: (Poi) -> Double,
    maxStops: Int,
    maxWaypoints: Int,
): List<Visit> {
    var visits = emptyList<Visit>()
    var total = estimator.total(visits)
    var waypoints = 0
    val remaining = candidates.sortedBy { it.poi.id }.toMutableList()
    while (visits.size < maxStops) {
        var best: Estimator.Insertion? = null
        var bestRatio = 0.0
        for (candidate in remaining) {
            if (waypoints + candidate.waypoints > maxWaypoints) continue
            val insertion = estimator.cheapestInsertion(visits, candidate)
            if (total + insertion.added > budgetMeters) continue
            val ratio = score(candidate.poi) / max(insertion.added, MIN_COST_METERS)
            if (best == null || ratio > bestRatio) {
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

/** A stop right on the way still costs this much, so its ratio stays finite. */
internal const val MIN_COST_METERS = 10.0

private const val EPSILON_METERS = 0.01
private const val MAX_TWO_OPT_ROUNDS = 100
