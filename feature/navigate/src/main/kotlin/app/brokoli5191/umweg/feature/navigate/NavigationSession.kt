package app.brokoli5191.umweg.feature.navigate

import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.data.location.LocationReadiness
import app.brokoli5191.umweg.core.data.location.LocationSource
import app.brokoli5191.umweg.core.data.visit.VisitLog
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.nav.Announcement
import app.brokoli5191.umweg.core.wander.nav.Announcer
import app.brokoli5191.umweg.core.wander.nav.ExtraCountdown
import app.brokoli5191.umweg.core.wander.nav.OffRouteDetector
import app.brokoli5191.umweg.core.wander.nav.PassingDetector
import app.brokoli5191.umweg.core.wander.nav.RouteProgress
import app.brokoli5191.umweg.core.wander.nav.RouteTracker
import app.brokoli5191.umweg.core.wander.plan.Candidate
import app.brokoli5191.umweg.core.wander.plan.PlannedStop
import app.brokoli5191.umweg.core.wander.plan.WanderPlan
import app.brokoli5191.umweg.core.wander.plan.WanderPlanner
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a walk is. */
sealed interface NavigationState {
    data object Idle : NavigationState

    /**
     * On the way.
     *
     * @property route the route walked now: the planned one, or the last re-route.
     * @property pathMeters the length of [route]'s path, the scale of [RouteProgress.alongMeters].
     * @property stops the stops of [route] in walking order.
     * @property reached the ids of the stops walked past on this walk.
     * @property fix the last position; null until the first.
     * @property progress where on [route] the walker is; null until the first position.
     * @property extraSeconds the extra time of the detours still ahead.
     * @property near the stops within reach, the nearest first.
     * @property rerouting off the route: a new one is being planned.
     * @property behindMeters how far the walker came on the routes before [route], the ones
     *   left by re-routing; the progress rail goes on from there.
     * @property behind the stops reached on those routes, [PlannedStop.alongMeters] counted
     *   from the start of the walk.
     */
    data class Walking(
        val walk: Walk,
        val route: Route,
        val pathMeters: Double,
        val stops: List<PlannedStop>,
        val extraSeconds: Double,
        val reached: Set<String> = emptySet(),
        val fix: Fix? = null,
        val progress: RouteProgress? = null,
        val near: List<Candidate> = emptyList(),
        val rerouting: Boolean = false,
        val behindMeters: Double = 0.0,
        val behind: List<PlannedStop> = emptyList(),
    ) : NavigationState

    /** At the destination; [reached] are the ids of the stops walked past. */
    data class Arrived(val walk: Walk, val reached: Set<String>) : NavigationState
}

/** What happens on the way, for the notifications. */
sealed interface NavigationEvent {
    data class Announce(val announcement: Announcement) : NavigationEvent

    /** The walker came within reach of [stop] for the first time on this walk. */
    data class Passing(val stop: Poi) : NavigationEvent
}

/**
 * A walk in progress (docs/SPEC.md, flow C and section 6), for the whole app: it outlives the
 * screens, while the foreground service keeps the positions coming with the screen off.
 * Follows the walker along the route, announces the maneuvers, notes the stops walked past
 * (they count as visited), plans again from where the walker is after [OffRouteDetector.HOLD_MILLIS]
 * off the route, and ends at the destination.
 *
 * @param scope runs the walk on one thread (the main one); all its state changes there, so nothing
 *   here needs locking.
 * @param elapsedMillis a clock that does not jump, for the time off the route.
 * @param compute where a new route is planned (the ordering and fitting of the stops is real work, and
 *   the walk's state and the screen's map are on the main thread); the plan comes back to [scope].
 */
class NavigationSession(
    private val locationSource: LocationSource,
    router: Router,
    private val visits: VisitLog,
    private val scope: CoroutineScope,
    private val elapsedMillis: () -> Long,
    private val compute: CoroutineDispatcher = Dispatchers.Default,
) {
    private val planner = WanderPlanner(router)
    private val mutableState = MutableStateFlow<NavigationState>(NavigationState.Idle)
    val state: StateFlow<NavigationState> = mutableState.asStateFlow()

    private val mutableEvents = MutableSharedFlow<NavigationEvent>(extraBufferCapacity = EVENT_BUFFER)
    val events: SharedFlow<NavigationEvent> = mutableEvents.asSharedFlow()

    /** Whether a screen of the app is in front; the notifications then keep quiet. */
    val uiVisible = MutableStateFlow(false)

    /**
     * The walk waiting for the answer to a permission dialog. It is kept here so that it survives
     * the screen being recreated meanwhile (docs/SPEC.md, section 6): the answer then reaches a new screen.
     */
    var pendingStart: Walk? = null

    /** Whether positions can come at all; a walk that cannot get any is not started. */
    fun readiness(): LocationReadiness = locationSource.readiness()

    private var walking: Job? = null
    private var rerouting: Job? = null
    private var course: Course? = null
    private var passing = PassingDetector(emptyList())
    private val offRoute = OffRouteDetector()

    fun start(walk: Walk) {
        end()
        val plan = walk.plan
        val course = Course(plan, start = plan.baseline.path.firstOrNull() ?: walk.end, end = walk.end)
        this.course = course
        passing = PassingDetector(plan.stops.map { it.candidate })
        offRoute.reset()
        mutableState.value = NavigationState.Walking(
            walk = walk,
            route = plan.route,
            pathMeters = course.tracker.pathMeters,
            stops = plan.stops,
            extraSeconds = plan.extraSeconds.coerceAtLeast(0.0),
        )
        walking = scope.launch { locationSource.updates(precise = true).collect { onFix(it) } }
    }

    /** Ends the walk, arrived or not. */
    fun end() {
        rerouting?.cancel()
        walking?.cancel()
        rerouting = null
        walking = null
        course = null
        mutableState.value = NavigationState.Idle
    }

    private fun onFix(fix: Fix) {
        val current = mutableState.value as? NavigationState.Walking ?: return
        val course = course ?: return
        val accuracy = fix.accuracyMeters?.toDouble()
        val canReach = PassingDetector.canReach(accuracy)
        val progress = course.tracker.update(fix.position, allowJump = !OffRouteDetector.isPoor(accuracy), mayArrive = canReach)
        // A fix at the end that is no arrival (too coarse to reach a stop, or beside the route) does not
        // move the walk: the tracker has not kept it, so progress, extra time and announcements stay as they
        // were. It still counts for the stops passed and for leaving the route.
        val endOnly = progress.atEnd && !(progress.arrived && canReach)
        if (!endOnly) course.announcer.update(progress.next)?.let { mutableEvents.tryEmit(NavigationEvent.Announce(it)) }
        val passed = passing.update(fix.position, accuracy)
        if (passed.reached.isNotEmpty()) {
            val places = passed.reached.map { it.poi }
            scope.launch {
                try {
                    visits.record(places)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A visit that cannot be written is dropped; the walk goes on.
                }
            }
            places.forEach { mutableEvents.tryEmit(NavigationEvent.Passing(it)) }
        }
        val reached = current.reached + passed.reached.map { it.poi.id }
        if (progress.arrived && !endOnly) {
            mutableState.value = NavigationState.Arrived(current.walk, reached)
            rerouting?.cancel()
            walking?.cancel()
            return
        }
        val kept = if (endOnly) current.progress else progress
        mutableState.value = current.copy(
            fix = fix,
            progress = kept,
            extraSeconds = if (endOnly) current.extraSeconds else min(current.extraSeconds, course.countdown.update(fix.position, progress.remainingSeconds)),
            reached = reached,
            near = passed.near,
        )
        // A re-route starts where the router snapped the walker onto a way, maybe far from them:
        // the off-route clock waits until they have been on it or have moved away from where it was planned
        // (a poor fix does not count as moving away). A fix at the end that is no arrival does not decide that.
        if (!endOnly && !course.engaged && (progress.onRoute || (!OffRouteDetector.isPoor(accuracy) && fix.position.distanceTo(course.origin) >= OffRouteDetector.ON_ROUTE_METERS))) {
            course.engaged = true
        }
        val planning = rerouting?.isActive == true
        if (!planning && course.engaged && offRoute.update(progress.offMeters, accuracy, elapsedMillis())) {
            reroute(fix.position, kept)
        }
    }

    /**
     * Plans from [from] through the stops not yet reached that lie ahead of [progress], the last
     * progress kept on this course; with none yet, through all of them.
     *
     * Planning takes seconds, and the walker goes on meanwhile. If the answer leads to a stop
     * they have reached since, it is not used: the walk is planned again from where they are
     * now, with the progress they have made, which leaves that stop out. Each round that
     * repeats has reached one more stop, so the rounds end.
     */
    private fun reroute(from: LatLon, progress: RouteProgress?) {
        val first = mutableState.value as? NavigationState.Walking ?: return
        val walk = first.walk
        mutableState.value = first.copy(rerouting = true)
        rerouting = scope.launch {
            var origin = from
            var kept = progress
            while (true) {
                val current = mutableState.value as? NavigationState.Walking ?: return@launch
                val ahead = current.stops
                    .filter { (kept == null || it.alongMeters > kept.alongMeters) && it.poi.id !in current.reached }
                    .map { it.candidate }
                val here = origin
                val plan = try {
                    withContext(compute) { planner.reroute(here, walk.end, ahead, walk.detour, walk.score, walk.circuity, closed = walk.closed) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Offline, no way from here, or anything unexpected: the old route stays, and
                    // the next try comes after another while off it.
                    null
                }
                val now = mutableState.value as? NavigationState.Walking ?: return@launch
                if (plan == null) {
                    mutableState.value = now.copy(rerouting = false)
                    return@launch
                }
                if (plan.stops.any { it.poi.id in now.reached }) {
                    origin = now.fix?.takeIf { !OffRouteDetector.isPoor(it.accuracyMeters?.toDouble()) }?.position ?: origin
                    kept = now.progress ?: kept
                    continue
                }
                val course = Course(plan, start = origin, end = walk.end, rerouted = true)
                this@NavigationSession.course = course
                passing.setStops(plan.stops.map { it.candidate })
                offRoute.reset()
                val walked = now.progress?.alongMeters ?: kept?.alongMeters ?: 0.0
                mutableState.value = now.copy(
                    route = plan.route,
                    pathMeters = course.tracker.pathMeters,
                    stops = plan.stops,
                    progress = null,
                    near = emptyList(),
                    rerouting = false,
                    behindMeters = now.behindMeters + walked,
                    behind = now.behind + now.stops.filter { it.poi.id in now.reached }.map { it.copy(alongMeters = now.behindMeters + it.alongMeters) },
                )
                return@launch
            }
        }
    }

    /** What follows one route; a re-route starts a new one. */
    private class Course(plan: WanderPlan, start: LatLon, end: LatLon, rerouted: Boolean = false) {
        /** Where the course was planned from. */
        val origin = start

        /** Whether the walker has found the course; always for the planned one. */
        var engaged = !rerouted

        val tracker = RouteTracker(plan.route)
        val announcer = Announcer()
        val countdown = ExtraCountdown(start, end, plan.baseline.durationSeconds)
    }

    private companion object {
        const val EVENT_BUFFER = 16
    }
}
