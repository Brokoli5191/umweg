package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.Corridor
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.boundsWidenedBy
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.geo.locate
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.isStone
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

/** A stop on a planned walk, [alongMeters] from the start. A stretch keeps its ends. */
data class PlannedStop(val candidate: Candidate, val alongMeters: Double) {
    val poi: Poi get() = candidate.poi
}

/**
 * The wander routing of docs/SPEC.md, section 5: picks stops inside the detour corridor, orders
 * them along the way and asks [router] for the real walk, dropping stops until it fits the
 * time budget.
 *
 * @param waypointMeters what the estimate adds for each waypoint between start and destination
 *   ([WAYPOINT_METERS]); a router that walks straight lines adds nothing.
 */
class WanderPlanner(private val router: Router, private val waypointMeters: Double = WAYPOINT_METERS) {
    /**
     * The walk from [start] to [end] for a [detour] (0.3 for 30 % more time than [baseline],
     * the direct walk) through the best of [candidates].
     *
     * @param score how much a place is worth a detour (see `Scoring`).
     * @param circuity how much longer streets are than straight lines here.
     * @param closed the grounds of the parks that may be closed while the walk takes at its
     *   longest: the walk through the stops keeps out of them where the router can
     *   ([keepingOutOf]) and the walk around them fits the budget, if need be with fewer stops
     *   ([outOfClosedParks]). The caller keeps [baseline] out of them.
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
        closed: List<ParkArea> = emptyList(),
    ): WanderPlan {
        if (detour <= 0.0) return onTheWay(baseline, candidates, score, start, end)
        // Time and distance budgets at the baseline's own speed.
        val budgetSeconds = baseline.durationSeconds * (1 + detour)
        val budgetMeters = baseline.lengthMeters * (1 + detour)
        val corridor = Corridor.forBudget(start, end, budgetMeters, circuity)
        val estimator = Estimator(start, end, baseline.lengthMeters, circuity, waypointMeters)
        // A park is walked into, to its deepest point; how deep that is, by the park's id.
        val depths = mutableMapOf<String, Double>()
        // A place worth nothing (a category weight of 0) is never a stop, nor is a stumbling stone.
        fun reachable(position: LatLon) = position in corridor &&
            position.distanceTo(start) > END_CLEARANCE_METERS &&
            position.distanceTo(end) > END_CLEARANCE_METERS
        val inside = candidates.map { intoPark(it, ::reachable, depths) }.filter { candidate ->
            score(candidate.poi) > 0.0 && !candidate.poi.isStone && reachable(candidate.poi.position)
        }
        val floor = costFloor(budgetMeters - baseline.lengthMeters, MAX_STOPS)
        val park = parkStop(inside, depths, estimator, budgetMeters, floor)
        val chosen = order(select(inside, estimator, budgetMeters, score, MAX_STOPS, MAX_WAYPOINTS, first = park), start, end, estimator)
        val dropped = mutableSetOf<Candidate>()
        var (route, visits) = fit(start, end, chosen, budgetSeconds, budgetMeters, estimator, score, dropped, kept = park)
            ?: park?.let {
                // The router found no walk to the kept park that fits (a park with few gates, or one
                // across a railway): the other stops went first, so the walk is chosen again without it.
                dropped.clear()
                dropped += it
                val again = order(select(inside - it, estimator, budgetMeters, score, MAX_STOPS, MAX_WAYPOINTS), start, end, estimator)
                fit(start, end, again, budgetSeconds, budgetMeters, estimator, score, dropped)
            }
            ?: return onTheWay(baseline, candidates, score, start, end)

        // Much shorter than allowed: one more stop, if one fits what is left.
        val allowance = budgetSeconds - baseline.durationSeconds
        if (visits.size < MAX_STOPS && route.durationSeconds < baseline.durationSeconds + MUCH_SHORTER * allowance) {
            val metersPerSecond = baseline.lengthMeters / baseline.durationSeconds
            val left = (budgetSeconds - route.durationSeconds) * metersPerSecond
            val taken = visits.map { it.candidate }.toSet() + dropped
            val free = MAX_WAYPOINTS - visits.sumOf { it.candidate.waypoints }
            val more = inside.filter { it !in taken && it.waypoints <= free && visits.none { stop -> stop.candidate.isNear(it) } }
                .map { estimator.cheapestInsertion(visits, it) }
                .filter { it.added <= left }
                .maxWithOrNull(
                    compareBy<Estimator.Insertion> { valueRatio(score(it.visit.candidate.poi), it.added, floor, waypointMeters * it.visit.candidate.waypoints) }
                        .thenBy { estimator.reach(it.visit.candidate.poi.position) }
                        .thenByDescending { it.visit.candidate.poi.id },
                )
            if (more != null) {
                val longer = order(more.into(visits), start, end, estimator)
                // The plan in hand fits: a router that fails now only means no improvement.
                val walked = try {
                    walk(start, longer, end)
                } catch (_: RoutingException) {
                    null
                }
                if (walked != null && walked.durationSeconds <= budgetSeconds) {
                    route = walked
                    visits = longer
                }
            }
        }
        // Out of the parks that may be closed, if the walk leads through one and the router finds a way around that fits.
        val (kept, stops) = outOfClosedParks(start, end, route, visits, closed, budgetSeconds, budgetMeters, estimator, score, park)
        return WanderPlan(kept, located(kept, stops.map { it.candidate }), baseline)
    }

    /**
     * The walk on from [from], off the planned route, to [end] through the [stops] still ahead
     * (docs/SPEC.md, flow C): they stay as long as the walk fits the [detour] measured from
     * here, otherwise the worst goes, as in [plan]. The direct walk and the walk through the
     * stops keep out of the [closed] parks, as in [plan].
     *
     * @throws RoutingException if the router finds no direct walk from here or cannot be reached.
     */
    suspend fun reroute(
        from: LatLon,
        end: LatLon,
        stops: List<Candidate>,
        detour: Double,
        score: (Poi) -> Double,
        circuity: Double = Corridor.CIRCUITY,
        closed: List<ParkArea> = emptyList(),
    ): WanderPlan {
        val direct = listOf(Waypoint(from), Waypoint(end))
        val baseline = router.keepingOutOf(closed, direct, router.route(direct))
        if (detour <= 0.0 || stops.isEmpty()) return onTheWay(baseline, stops, score, start = null, end = null)
        val estimator = Estimator(from, end, baseline.lengthMeters, circuity, waypointMeters)
        val ahead = order(stops.map { Visit(it) }, from, end, estimator)
        val budgetSeconds = baseline.durationSeconds * (1 + detour)
        val budgetMeters = baseline.lengthMeters * (1 + detour)
        val (route, visits) = fit(from, end, ahead, budgetSeconds, budgetMeters, estimator, score, mutableSetOf())
            ?: return onTheWay(baseline, stops, score, start = null, end = null)
        val (kept, left) = outOfClosedParks(from, end, route, visits, closed, budgetSeconds, budgetMeters, estimator, score)
        return WanderPlan(kept, located(kept, left.map { it.candidate }), baseline)
    }

    /**
     * The walk through [visits], or with the worst of them dropped until it fits [budgetSeconds];
     * null once [MAX_DROPS] rounds of drops are gone or none is left. A walk the router cannot
     * find counts as too long and loses its worst stop. A walk it finds that is too long loses as
     * many as its own length says it must: the router's walk is longer than the estimate, so
     * only the detour part of the estimate is scaled up to what the router returned (never
     * down), and stops go until that fits [budgetMeters], the same budget in meters. The
     * dropped candidates are added to [dropped]. One round never drops the last stop that is
     * left: the router judges at least that one before the plan gives up (a round that starts
     * with one stop drops it, so the rounds end). The [kept] park goes last.
     */
    private suspend fun fit(
        start: LatLon,
        end: LatLon,
        visits: List<Visit>,
        budgetSeconds: Double,
        budgetMeters: Double,
        estimator: Estimator,
        score: (Poi) -> Double,
        dropped: MutableSet<Candidate>,
        kept: Candidate? = null,
    ): Pair<Route, List<Visit>>? {
        var current = visits
        var drops = 0
        while (current.isNotEmpty()) {
            val walked = walk(start, current, end)
            if (walked != null && walked.durationSeconds <= budgetSeconds) return walked to current
            if (drops == MAX_DROPS) return null
            current = drop(current, walked, budgetMeters, estimator, score, dropped, kept)
            drops++
        }
        return null
    }

    /**
     * One round of drops of [fit]: the worst of [visits] go, the [kept] park last, until the
     * estimate fits [budgetMeters] with its detour scaled up to the detour of [walked], the
     * router's walk through [visits] (never down; null for one the router could not find). At
     * least one goes, and the last only where it is alone. The dropped candidates are added to
     * [dropped].
     */
    private fun drop(
        visits: List<Visit>,
        walked: Route?,
        budgetMeters: Double,
        estimator: Estimator,
        score: (Poi) -> Double,
        dropped: MutableSet<Candidate>,
        kept: Candidate?,
    ): List<Visit> {
        val floor = costFloor(budgetMeters - estimator.baselineMeters, MAX_STOPS)
        val noStops = estimator.total(emptyList())
        // How much longer the router's detour is than the estimated one; one without a detour to scale stays as is.
        val estimatedDetour = estimator.total(visits) - noStops
        val scale = if (walked == null || estimatedDetour < EPSILON_DETOUR_METERS) 1.0
        else max(1.0, (walked.lengthMeters - estimator.baselineMeters) / estimatedDetour)
        var current = visits
        do {
            val worst = current.indices.minWith(
                compareBy<Int> { i -> current[i].candidate == kept }
                    .thenBy { i -> valueRatio(score(current[i].candidate.poi), estimator.saved(current, i), floor, estimator.waypointMeters * current[i].candidate.waypoints) }
                    .thenByDescending { i -> estimator.saved(current, i) }
                    .thenBy { i -> current[i].candidate.poi.id },
            )
            dropped += current[worst].candidate
            current = current.filterIndexed { i, _ -> i != worst }
        } while (walked != null && current.size > 1 && estimator.baselineMeters + scale * (estimator.total(current) - noStops) > budgetMeters)
        return current
    }

    /**
     * [fitted], the walk through [visits] that fits [budgetSeconds], or where it runs through one
     * of the [closed] parks, the router's walk around them ([keepingOutOf]) where that fits too
     * (docs/SPEC.md, section 5). A walk around that is longer loses stops as a round of [fit]
     * drops them, its detour scaled to the walk around, and the walk through the stops left is
     * asked for once more, around the parks again where it still runs through one: at most two
     * requests more. Where that does not fit either, or the router fails, [fitted] stays: it
     * fits, though through the park.
     */
    private suspend fun outOfClosedParks(
        start: LatLon,
        end: LatLon,
        fitted: Route,
        visits: List<Visit>,
        closed: List<ParkArea>,
        budgetSeconds: Double,
        budgetMeters: Double,
        estimator: Estimator,
        score: (Poi) -> Double,
        kept: Candidate? = null,
    ): Pair<Route, List<Visit>> {
        val around = router.keepingOutOf(closed, waypoints(start, visits, end), fitted)
        if (around.durationSeconds <= budgetSeconds) return around to visits
        val fewer = drop(visits, around, budgetMeters, estimator, score, mutableSetOf(), kept)
        if (fewer.isEmpty()) return fitted to visits
        // The plan in hand fits: a router that fails now only means that the walk through the park stays.
        val walked = try {
            walk(start, fewer, end)
        } catch (_: RoutingException) {
            null
        }
        if (walked == null || walked.durationSeconds > budgetSeconds) return fitted to visits
        val aroundAgain = router.keepingOutOf(closed, waypoints(start, fewer, end), walked)
        return if (aroundAgain.durationSeconds <= budgetSeconds) aroundAgain to fewer else fitted to visits
    }

    /**
     * [candidate] as the walk visits it: a park ([Poi.park]) at its deepest point
     * ([Parks.deepest]), its depth noted in [depths], where both its place and that point are
     * [reachable]; anything else, and a park whose deepest point lies beyond the corridor or at
     * an end of the walk, where its place is, as before.
     */
    private fun intoPark(candidate: Candidate, reachable: (LatLon) -> Boolean, depths: MutableMap<String, Double>): Candidate {
        val park = candidate.poi.park
        if (park == null || candidate.ends != null || !reachable(candidate.poi.position)) return candidate
        val deepest = Parks.deepest(park)?.takeIf { reachable(it.position) } ?: return candidate
        depths[candidate.poi.id] = deepest.depthMeters
        return Candidate(candidate.poi.copy(position = deepest.position))
    }

    /** The walk through [visits], or null if the router finds none. */
    private suspend fun walk(start: LatLon, visits: List<Visit>, end: LatLon): Route? = try {
        router.route(waypoints(start, visits, end))
    } catch (e: RoutingException) {
        if (e.reason == RoutingException.Reason.Unavailable) throw e
        null
    }

    /**
     * The points the router is asked to walk through for [visits]. A point within
     * [SAME_SPOT_METERS] of the waypoint before it is passed there anyway, so it is not sent:
     * Valhalla failed on two stops less than a metre apart (docs/DATA_SOURCES.md).
     */
    private fun waypoints(start: LatLon, visits: List<Visit>, end: LatLon): List<Waypoint> {
        val waypoints = mutableListOf(Waypoint(start))
        fun pass(point: LatLon) {
            if (waypoints.last().position.distanceTo(point) > SAME_SPOT_METERS) waypoints += Waypoint(point, passThrough = true)
        }
        for (visit in visits) {
            pass(visit.entry)
            if (visit.candidate.ends != null) pass(visit.exit)
        }
        if (waypoints.size > 1 && waypoints.last().position.distanceTo(end) <= SAME_SPOT_METERS) waypoints.removeAt(waypoints.lastIndex)
        waypoints += Waypoint(end)
        return waypoints
    }

    companion object {
        /** docs/SPEC.md, section 5, step 5. */
        const val MAX_STOPS = 8

        /**
         * Waypoints between start and destination. Valhalla on the FOSSGIS servers takes at
         * most 10 locations a request (docs/DATA_SOURCES.md); a stretch needs two.
         */
        const val MAX_WAYPOINTS = 8

        /** Waypoints closer than this to the one before are one spot for the router. */
        const val SAME_SPOT_METERS = 10.0

        /** Times the router is asked again after dropping stops, before the plan falls back to the direct walk. */
        const val MAX_DROPS = 3

        /**
         * What the router's walk adds for each waypoint between start and destination, beyond
         * the straight lines times circuity: the way from the street to a place off it and
         * back, and the turn there. Fitted to Valhalla's first walks of 34 replayed plans, it
         * came to 78 m a waypoint on top of 1.07 times the estimated detour (half of the walks
         * 56 to 96 m; docs/DATA_SOURCES.md). Without it, that first walk was over the budget in
         * 33 of the 34 plans, and asking again costs at least a second each time. With it, the
         * first walk fit in 9 of 20 plans live, where the replay's model built on the fit has
         * 12 of them fit.
         */
        const val WAYPOINT_METERS = 75.0

        /** An estimated detour shorter than this is too small to scale the router's detour from. */
        private const val EPSILON_DETOUR_METERS = 1.0

        /** With no detour, the stops are the places this close to the direct walk. */
        const val ON_THE_WAY_METERS = 30.0

        /** A walk that uses less than this share of the extra time allowed tries one more stop. */
        const val MUCH_SHORTER = 0.5

        /** Places this close to the start or the destination are passed anyway; they are no stops. */
        const val END_CLEARANCE_METERS = 30.0

        /**
         * A park the walk keeps a stop for is at least this deep: its deepest point is this far
         * from its edge, so the walk is that far in the park on the way in and again on the way
         * out.
         */
        const val MIN_PARK_DEPTH_METERS = 25.0

        /**
         * The park the walk keeps a stop for adds at most this share of the allowance, so the
         * rest is left for other places. A park that takes more could still fit, but then the
         * first walk the router finds is too long more often, and asking again costs time.
         */
        const val MAX_PARK_SHARE = 0.5

        /**
         * The direct walk with the places it passes within [ON_THE_WAY_METERS] (docs/SPEC.md,
         * section 5, step 7), the best [MAX_STOPS] of them. As in [plan], places within
         * [END_CLEARANCE_METERS] of [start] or [end] are no stops; null for an end that has
         * none (a reroute keeps the stops of the walk it was on, whatever their distance). A
         * place with a score of 0 or less, or a stumbling stone, is no stop.
         */
        fun onTheWay(baseline: Route, candidates: List<Candidate>, score: (Poi) -> Double, start: LatLon?, end: LatLon?): WanderPlan {
            val near = baseline.path.boundsWidenedBy(ON_THE_WAY_METERS) ?: return WanderPlan(baseline, emptyList(), baseline)
            val passed = candidates
                .filter { it.poi.position in near && baseline.path.distanceTo(it.poi.position) <= ON_THE_WAY_METERS }
                .filter { c -> listOfNotNull(start, end).all { c.poi.position.distanceTo(it) > END_CLEARANCE_METERS } }
                .filter { score(it.poi) > 0.0 && !it.poi.isStone }
                .sortedWith(compareByDescending<Candidate> { score(it.poi) }.thenBy { it.poi.id })
                .take(MAX_STOPS)
                .map { candidate -> PlannedStop(candidate, checkNotNull(baseline.path.locate(candidate.poi.position)).alongMeters) }
                .sortedBy { it.alongMeters }
            return WanderPlan(baseline, passed, baseline)
        }

        /** [stops], passed in this order, with their distances along [route]. */
        internal fun located(route: Route, stops: List<Candidate>): List<PlannedStop> {
            var segment = 0
            return stops.map { candidate ->
                val position = route.path.locate(candidate.poi.position, segment)
                segment = position?.segment ?: segment
                PlannedStop(candidate, position?.alongMeters ?: 0.0)
            }
        }
    }
}
