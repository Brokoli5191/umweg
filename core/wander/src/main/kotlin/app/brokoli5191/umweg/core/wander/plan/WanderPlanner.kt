package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.Corridor
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.boundsWidenedBy
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.geo.locate
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import kotlin.math.max

/**
 * A planned walk.
 *
 * @property route the walk through the stops; [baseline] itself when there is no detour.
 * @property stops the stops in walking order, each with how far along the route it is.
 * @property baseline the direct walk, drawn as a dashed line while it differs from [route].
 */
data class WanderPlan(val route: Route, val stops: List<PlannedStop>, val baseline: Route) {
    /** `T − T0`: what the detour adds, in seconds. */
    val extraSeconds: Double get() = route.durationSeconds - baseline.durationSeconds

    val isDetour: Boolean get() = route !== baseline
}

/** A stop on a planned walk, [alongMeters] from the start. */
data class PlannedStop(val poi: Poi, val alongMeters: Double)

/**
 * The wander routing of docs/SPEC.md, section 5: picks stops inside the detour corridor, orders
 * them along the way and asks [router] for the real walk, dropping stops until it fits the
 * time budget.
 */
class WanderPlanner(private val router: Router) {
    /**
     * The walk from [start] to [end] for a [detour] (0.3 for 30 % more time than [baseline],
     * the direct walk) through the best of [candidates].
     *
     * @param score how much a place is worth a detour (see `Scoring`).
     * @param circuity how much longer streets are than straight lines here.
     * @throws RoutingException if the router cannot be reached ([RoutingException.Reason.Unavailable]);
     *   a walk the router cannot find through the stops loses stops instead.
     */
    suspend fun plan(
        start: LatLon,
        end: LatLon,
        baseline: Route,
        detour: Double,
        candidates: List<Candidate>,
        score: (Poi) -> Double,
        circuity: Double = Corridor.CIRCUITY,
    ): WanderPlan {
        if (detour <= 0.0) return onTheWay(baseline, candidates, score)
        // Time and distance budgets at the baseline's own speed.
        val budgetSeconds = baseline.durationSeconds * (1 + detour)
        val budgetMeters = baseline.lengthMeters * (1 + detour)
        val corridor = Corridor.forBudget(start, end, budgetMeters, circuity)
        val estimator = Estimator(start, end, baseline.lengthMeters, circuity)
        val inside = candidates.filter { candidate ->
            candidate.poi.position in corridor &&
                candidate.poi.position.distanceTo(start) > END_CLEARANCE_METERS &&
                candidate.poi.position.distanceTo(end) > END_CLEARANCE_METERS
        }
        var visits = order(select(inside, estimator, budgetMeters, score, MAX_STOPS), start, end, estimator)

        var route: Route
        val dropped = mutableSetOf<Candidate>()
        while (true) {
            if (visits.isEmpty()) return onTheWay(baseline, candidates, score)
            val walked = walk(start, visits, end)
            if (walked != null && walked.durationSeconds <= budgetSeconds) {
                route = walked
                break
            }
            if (dropped.size == MAX_DROPS) return onTheWay(baseline, candidates, score)
            val worst = visits.indices.minBy { i -> score(visits[i].candidate.poi) / max(estimator.saved(visits, i), MIN_COST_METERS) }
            dropped += visits[worst].candidate
            visits = visits.filterIndexed { i, _ -> i != worst }
        }

        // Much shorter than allowed: one more stop, if one fits what is left.
        val allowance = budgetSeconds - baseline.durationSeconds
        if (visits.size < MAX_STOPS && route.durationSeconds < baseline.durationSeconds + MUCH_SHORTER * allowance) {
            val metersPerSecond = baseline.lengthMeters / baseline.durationSeconds
            val left = (budgetSeconds - route.durationSeconds) * metersPerSecond
            val taken = visits.map { it.candidate }.toSet() + dropped
            val more = inside.filter { it !in taken }
                .map { estimator.cheapestInsertion(visits, it) }
                .filter { it.added <= left }
                .maxWithOrNull(compareBy<Estimator.Insertion> { score(it.visit.candidate.poi) / max(it.added, MIN_COST_METERS) }.thenByDescending { it.visit.candidate.poi.id })
            if (more != null) {
                val longer = order(more.into(visits), start, end, estimator)
                val walked = walk(start, longer, end)
                if (walked != null && walked.durationSeconds <= budgetSeconds) {
                    route = walked
                    visits = longer
                }
            }
        }
        return WanderPlan(route, located(route, visits.map { it.candidate.poi }), baseline)
    }

    /** The walk through [visits], or null if the router finds none. */
    private suspend fun walk(start: LatLon, visits: List<Visit>, end: LatLon): Route? {
        val waypoints = buildList {
            add(Waypoint(start))
            for (visit in visits) {
                add(Waypoint(visit.entry, passThrough = true))
                if (visit.candidate.ends != null) add(Waypoint(visit.exit, passThrough = true))
            }
            add(Waypoint(end))
        }
        return try {
            router.route(waypoints)
        } catch (e: RoutingException) {
            if (e.reason == RoutingException.Reason.Unavailable) throw e
            null
        }
    }

    companion object {
        /** docs/SPEC.md, section 5, step 5. */
        const val MAX_STOPS = 8

        /** Stops dropped, one at a time, before the plan falls back to the direct walk. */
        const val MAX_DROPS = 3

        /** With no detour, the stops are the places this close to the direct walk. */
        const val ON_THE_WAY_METERS = 30.0

        /** A walk that uses less than this share of the extra time allowed tries one more stop. */
        const val MUCH_SHORTER = 0.5

        /** Places this close to the start or the destination are passed anyway; they are no stops. */
        const val END_CLEARANCE_METERS = 30.0

        /**
         * The direct walk with the places it passes within [ON_THE_WAY_METERS] (docs/SPEC.md,
         * section 5, step 7), the best [MAX_STOPS] of them.
         */
        fun onTheWay(baseline: Route, candidates: List<Candidate>, score: (Poi) -> Double): WanderPlan {
            val near = baseline.path.boundsWidenedBy(ON_THE_WAY_METERS) ?: return WanderPlan(baseline, emptyList(), baseline)
            val passed = candidates
                .map { it.poi }
                .filter { it.position in near && baseline.path.distanceTo(it.position) <= ON_THE_WAY_METERS }
                .sortedWith(compareByDescending(score).thenBy { it.id })
                .take(MAX_STOPS)
                .map { poi -> PlannedStop(poi, checkNotNull(baseline.path.locate(poi.position)).alongMeters) }
                .sortedBy { it.alongMeters }
            return WanderPlan(baseline, passed, baseline)
        }

        /** [stops], passed in this order, with their distances along [route]. */
        internal fun located(route: Route, stops: List<Poi>): List<PlannedStop> {
            var segment = 0
            return stops.map { poi ->
                val position = route.path.locate(poi.position, segment)
                segment = position?.segment ?: segment
                PlannedStop(poi, position?.alongMeters ?: 0.0)
            }
        }
    }
}
