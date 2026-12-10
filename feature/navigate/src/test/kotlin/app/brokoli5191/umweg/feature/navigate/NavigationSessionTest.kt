package app.brokoli5191.umweg.feature.navigate

import app.brokoli5191.umweg.core.data.location.LocationReadiness
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.nav.OffRouteDetector
import app.brokoli5191.umweg.core.wander.plan.Candidate
import app.brokoli5191.umweg.core.wander.plan.PlannedStop
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.feature.navigate.TestWalk.at
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationSessionTest {
    private val dispatcher = StandardTestDispatcher()
    private val location = FakeLocationSource()
    private val router = FakeRouter()
    private val visits = FakeVisits()

    private fun TestScope.session() =
        NavigationSession(location, router, visits, backgroundScope, elapsedMillis = { testScheduler.currentTime }, compute = StandardTestDispatcher(testScheduler))

    private fun TestScope.events(session: NavigationSession): List<NavigationEvent> {
        val events = mutableListOf<NavigationEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { session.events.collect { events += it } }
        return events
    }

    private val NavigationSession.walking: NavigationState.Walking
        get() = state.value as? NavigationState.Walking ?: throw AssertionError("not walking: ${state.value}")

    /** A fix at ([x], [y]) meters, a second after the last. */
    private fun TestScope.walkTo(x: Double, y: Double) {
        advanceTimeBy(1_000)
        location.send(at(x, y))
        runCurrent()
    }

    @Test
    fun theSessionAsksTheSourceWhetherPositionsCanComeAndTheStarterRefusesIfNot() = runTest(dispatcher) {
        val session = session()
        assertEquals(LocationReadiness.Ready, session.readiness())
        assertNull(session.readiness().refusal())
        location.readiness = LocationReadiness.LocationOff
        assertEquals(StartDialog.LocationOff, session.readiness().refusal())
        location.readiness = LocationReadiness.NoPlayServices
        assertEquals(StartDialog.NoPlayServices, session.readiness().refusal())
    }

    @Test
    fun theWalkFollowsTheWalkerAndAnnouncesTheTurn() = runTest(dispatcher) {
        val session = session()
        val events = events(session)
        session.start(TestWalk.walk())
        runCurrent()
        assertNull(session.walking.progress)
        assertEquals(160.0, session.walking.extraSeconds, 1e-6)

        walkTo(10.0, 0.0)
        val progress = session.walking.progress ?: throw AssertionError("no progress after a fix")
        assertEquals(10.0, progress.alongMeters, 1.0)
        assertEquals(ManeuverKind.Left, progress.next?.maneuver?.kind)
        assertEquals(390.0, progress.next!!.distanceMeters, 1.0)
        assertTrue(events.isEmpty())

        walkTo(310.0, 0.0)
        val announced = events.filterIsInstance<NavigationEvent.Announce>().single()
        assertEquals(100.0, announced.announcement.thresholdMeters, 0.0)
        // The detours count down while they are walked, and never up again.
        val extra = session.walking.extraSeconds
        assertTrue(extra < 160.0)
        walkTo(250.0, 0.0)
        assertTrue(session.walking.extraSeconds <= extra)
    }

    @Test
    fun aStopWithinReachIsPassedOnceAndCountsAsVisited() = runTest(dispatcher) {
        val session = session()
        val events = events(session)
        session.start(TestWalk.walk())
        runCurrent()

        walkTo(250.0, 0.0)
        assertTrue(session.walking.near.isEmpty())
        walkTo(290.0, 0.0)
        assertEquals(listOf(TestWalk.fountain), session.walking.near.map { it.poi })
        assertEquals(setOf(TestWalk.fountain.id), session.walking.reached)
        assertEquals(listOf(TestWalk.fountain), visits.recorded)
        assertEquals(listOf(TestWalk.fountain), events.filterIsInstance<NavigationEvent.Passing>().map { it.stop })

        // Still near a little later, then out of reach; passed only once.
        walkTo(330.0, 0.0)
        assertEquals(listOf(TestWalk.fountain), session.walking.near.map { it.poi })
        walkTo(390.0, 0.0)
        assertTrue(session.walking.near.isEmpty())
        assertEquals(1, events.filterIsInstance<NavigationEvent.Passing>().size)
        assertEquals(listOf(TestWalk.fountain), visits.recorded)
    }

    @Test
    fun tenSecondsOffTheRouteRoutesAgainFromHereThroughTheStopsAhead() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(100.0, 0.0)
        val extra = session.walking.extraSeconds

        // Off the route: nothing for ten seconds, then a new route from where the walker is.
        repeat(10) {
            walkTo(100.0, 80.0)
            assertTrue(router.requests.isEmpty())
            assertEquals(TestWalk.route, session.walking.route)
        }
        walkTo(100.0, 80.0)
        assertFalse(session.walking.rerouting)
        val first = router.requests.first()
        assertEquals(listOf(at(100.0, 80.0), TestWalk.end), first.map { it.position })

        val walking = session.walking
        assertEquals(at(100.0, 80.0), walking.route.path.first())
        assertEquals(TestWalk.end, walking.route.path.last())
        // Both stops are ahead and fit the budget: they stay, in order.
        assertEquals(listOf(TestWalk.fountain, TestWalk.statue), walking.stops.map { it.poi })
        assertNull(walking.progress)
        // The rail goes on from where the walker left the old route.
        assertEquals(100.0, walking.behindMeters, 1.0)
        assertTrue(walking.extraSeconds <= extra)
    }

    /** The parks the plan kept out of, closed while the walk runs: the walk planned again keeps out of them too. */
    @Test
    fun aNewRouteKeepsOutOfTheParksThePlanKeptOutOf() = runTest(dispatcher) {
        val ring = listOf(at(400.0, 20.0), at(500.0, 20.0), at(500.0, 70.0), at(400.0, 70.0), at(400.0, 20.0))
        val ground = ParkArea(listOf(Polyline.encode(ring)), "Mo-Su 06:00-21:00")
        val session = session()
        session.start(Walk(TestWalk.plan(), TestWalk.end, detour = 0.3, score = { 1.0 }, closed = listOf(ground)))
        runCurrent()
        walkTo(100.0, 0.0)
        repeat(11) { walkTo(100.0, 80.0) }

        // The direct walk from here runs through the park: asked again around it. The walk through
        // the stops passes south of it.
        assertEquals(listOf(listOf(at(100.0, 80.0), TestWalk.end), listOf(at(100.0, 80.0), TestWalk.end)), router.requests.take(2).map { r -> r.map { it.position } })
        assertEquals(listOf(emptyList(), ground.rings, emptyList()), router.avoided)
        assertEquals(listOf(TestWalk.fountain, TestWalk.statue), session.walking.stops.map { it.poi })
    }

    @Test
    fun aStopReachedWhileThePlannerWorksIsNotInTheNewRoute() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(100.0, 0.0)
        // The router is slow with the walk through the stops; the baseline it asks for first is quick.
        var slow = true
        router.latency = { waypoints -> if (waypoints.size > 2 && slow) 3_000L.also { slow = false } else 0L }
        repeat(10) { walkTo(100.0, 80.0) }
        walkTo(100.0, 80.0)
        assertTrue(session.walking.rerouting)
        assertEquals(2, router.requests.size)
        // The first answer would lead through both stops. Meanwhile the walker reaches the statue.
        assertEquals(listOf(TestWalk.fountain.position, TestWalk.statue.position), router.requests.last().drop(1).dropLast(1).map { it.position })
        walkTo(600.0, -5.0)
        assertEquals(setOf(TestWalk.statue.id), session.walking.reached)
        assertTrue(session.walking.rerouting)

        advanceTimeBy(3_000)
        runCurrent()
        // A second plan from where the walker is, and without the statue, which is behind them.
        assertFalse(session.walking.rerouting)
        val second = router.requests.drop(2)
        assertTrue(second.isNotEmpty())
        assertEquals(at(600.0, -5.0), second.first().first().position)
        assertTrue(second.none { request -> request.any { it.position == TestWalk.statue.position } })
        val walking = session.walking
        assertEquals(at(600.0, -5.0), walking.route.path.first())
        assertTrue(walking.stops.none { it.poi.id == TestWalk.statue.id })
        assertEquals(listOf(TestWalk.statue), walking.behind.map { it.poi })
        assertEquals(setOf(TestWalk.statue.id), walking.reached)
        // The statue was counted once.
        assertEquals(listOf(TestWalk.statue), visits.recorded)
    }

    @Test
    fun aNewRouteIsPlannedOffTheMainThread() = runTest(dispatcher) {
        val compute = CountingDispatcher(StandardTestDispatcher(testScheduler))
        val session = NavigationSession(location, router, visits, backgroundScope, elapsedMillis = { testScheduler.currentTime }, compute = compute)
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(100.0, 0.0)
        repeat(11) { walkTo(100.0, 80.0) }

        // The planner asked the router for the new route from the compute dispatcher, then the walk went on here.
        assertTrue(router.requests.isNotEmpty())
        assertTrue(compute.dispatched > 0)
        assertEquals(at(100.0, 80.0), session.walking.route.path.first())
        assertFalse(session.walking.rerouting)
    }

    @Test
    fun withNoProgressKeptOnTheCourseARerouteGoesThroughAllTheStopsNotYetReachedFromZero() = runTest(dispatcher) {
        // A route of 150 m with a stop off to the side. The first fix maps to its end but is beside it:
        // no arrival, so the tracker keeps nothing and the walk has no progress.
        val walk = TestWalk.walk()
        val short = walk.plan.route.copy(
            path = listOf(at(0.0, 0.0), at(150.0, 0.0)),
            lengthMeters = 150.0,
            durationSeconds = 120.0,
            maneuvers = listOf(
                TestWalk.route.maneuvers.first(),
                TestWalk.route.maneuvers.last().copy(pathIndex = 1),
            ),
        )
        val side = Poi("side", Category.Art, at(60.0, -300.0), Attribution(SourceKind.OpenStreetMap, "ODbL"), name = "side")
        val first = walk.plan.stops.first().copy(alongMeters = 60.0)
        val stops = listOf(first, PlannedStop(Candidate(side), 90.0))
        val shortWalk = Walk(
            plan = walk.plan.copy(route = short, stops = stops),
            end = at(150.0, 0.0),
            detour = 0.3,
            score = walk.score,
            others = walk.others,
            languages = walk.languages,
        )
        val session = session()
        session.start(shortWalk)
        runCurrent()
        repeat(OffRouteDetector.HOLD_MILLIS.toInt() / 1_000) { walkTo(150.0, 60.0) }
        assertNull(session.walking.progress)
        assertTrue(router.requests.isEmpty())
        walkTo(150.0, 60.0)

        // The planner was asked from where the walker is, through both stops, in order.
        val request = router.requests.first { it.size > 2 }
        assertEquals(at(150.0, 60.0), request.first().position)
        assertEquals(setOf(first.poi.position, side.position), request.drop(1).dropLast(1).map { it.position }.toSet())
        assertEquals(shortWalk.end, request.last().position)
        // No progress was kept, so none is added to the rail.
        assertEquals(0.0, session.walking.behindMeters, 0.0)
    }

    @Test
    fun aStopPassedBeforeLeavingTheRouteStaysBehindOnTheRail() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(290.0, 0.0)
        walkTo(400.0, 0.0)
        repeat(OffRouteDetector.HOLD_MILLIS.toInt() / 1_000 + 1) { walkTo(400.0, 90.0) }

        val walking = session.walking
        assertEquals(listOf(TestWalk.statue), walking.stops.map { it.poi })
        assertEquals(listOf(TestWalk.fountain), walking.behind.map { it.poi })
        assertEquals(300.0, walking.behind.single().alongMeters, 1.0)
        assertEquals(setOf(TestWalk.fountain.id), walking.reached)
    }

    @Test
    fun withoutANewRouteTheOldOneStays() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        router.failure = RoutingException(RoutingException.Reason.Unavailable, "offline")
        walkTo(100.0, 0.0)
        repeat(11) { walkTo(100.0, 80.0) }

        assertEquals(1, router.requests.size)
        assertEquals(TestWalk.route, session.walking.route)
        assertFalse(session.walking.rerouting)
    }

    @Test
    fun aRouteSnappedAwayFromAStationaryWalkerIsNotRoutedAgainEveryTenSeconds() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(100.0, 0.0)
        // The router puts the new route's start on a way 50 m from the walker, who stands in a plaza.
        router.snapStart = at(100.0, 130.0)
        repeat(11) { walkTo(100.0, 80.0) }
        val requests = router.requests.size
        assertTrue(requests > 0)
        assertEquals(at(100.0, 130.0), session.walking.route.path.first())

        repeat(25) { walkTo(100.0, 80.0) }
        assertEquals(requests, router.requests.size)
        assertFalse(session.walking.rerouting)
    }

    @Test
    fun aReroutedCourseStillRoutesAgainOnceTheWalkerHasLeftIt() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(100.0, 0.0)
        router.snapStart = at(100.0, 130.0)
        repeat(11) { walkTo(100.0, 80.0) }
        val requests = router.requests.size

        // The walker moves away from where the route was planned and stays off it.
        repeat(12) { walkTo(400.0, 300.0) }
        assertTrue(router.requests.size > requests)
    }

    @Test
    fun aSinglePoorFixFarAwayDoesNotEngageAReroutedCourse() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(100.0, 0.0)
        router.snapStart = at(100.0, 130.0)
        repeat(11) { walkTo(100.0, 80.0) }
        val requests = router.requests.size

        // One spike 200 m away; the walker stands where they were.
        advanceTimeBy(1_000)
        location.send(at(-100.0, 80.0), accuracyMeters = 60f)
        runCurrent()
        repeat(25) { walkTo(100.0, 80.0) }
        assertEquals(requests, router.requests.size)

        // A good fix that far away does engage it.
        repeat(12) { walkTo(-100.0, 80.0) }
        assertTrue(router.requests.size > requests)
    }

    @Test
    fun aFixOf35MetersReachesAStopButOneOf45DoesNot() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(250.0, 0.0)

        advanceTimeBy(1_000)
        location.send(at(300.0, 0.0), accuracyMeters = 45f)
        runCurrent()
        assertTrue(session.walking.reached.isEmpty())

        advanceTimeBy(1_000)
        location.send(at(300.0, 0.0), accuracyMeters = 35f)
        runCurrent()
        assertEquals(setOf(TestWalk.fountain.id), session.walking.reached)
    }

    @Test
    fun aPoorFixAtTheDestinationDoesNotEndTheWalkAndAGoodOneDoes() = runTest(dispatcher) {
        val session = session()
        val events = events(session)
        session.start(TestWalk.walk())
        runCurrent()
        for (x in listOf(100.0, 290.0, 500.0, 600.0)) walkTo(x, 0.0)
        val before = session.walking
        val announced = events.filterIsInstance<NavigationEvent.Announce>().size

        advanceTimeBy(1_000)
        val poor = at(795.0, 0.0)
        location.send(poor, accuracyMeters = 120f)
        runCurrent()
        val after = session.walking
        assertEquals(1, location.fixes.subscriptionCount.value)
        // Only the position moved: no early "arrived", no countdown to zero, no progress at the end.
        assertEquals(poor, after.fix?.position)
        assertEquals(before.progress, after.progress)
        assertEquals(before.extraSeconds, after.extraSeconds, 0.0)
        assertEquals(announced, events.filterIsInstance<NavigationEvent.Announce>().size)

        walkTo(795.0, 0.0)
        assertTrue(session.state.value is NavigationState.Arrived)
        val last = events.filterIsInstance<NavigationEvent.Announce>().last()
        assertEquals(ManeuverKind.Arrive, last.announcement.maneuver.maneuver.kind)
        assertEquals(announced + 1, events.filterIsInstance<NavigationEvent.Announce>().size)
    }

    /** Counts the dispatches that go to [delegate]. */
    private class CountingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatched = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatched++
            delegate.dispatch(context, block)
        }
    }

    /** The test walk on a path with a point every 25 m, so a fix near the end is not hidden by long segments. */
    private fun denseWalk(extraStops: List<PlannedStop> = emptyList()): Walk {
        val walk = TestWalk.walk()
        val route = walk.plan.route.copy(path = (0..32).map { at(it * 25.0, 0.0) }, maneuvers = TestWalk.route.maneuvers.dropLast(1) + TestWalk.route.maneuvers.last().copy(pathIndex = 32))
        return Walk(
            plan = walk.plan.copy(route = route, stops = walk.plan.stops + extraStops),
            end = walk.end,
            detour = walk.detour,
            score = walk.score,
            others = walk.others,
            languages = walk.languages,
        )
    }

    @Test
    fun twoCoarseFixesNearTheEndChangeNothingButThePosition() = runTest(dispatcher) {
        val session = session()
        val events = events(session)
        session.start(denseWalk())
        runCurrent()
        for (x in 25..600 step 25) walkTo(x.toDouble(), 0.0)
        val before = session.walking
        val announced = events.filterIsInstance<NavigationEvent.Announce>().size

        repeat(2) {
            advanceTimeBy(1_000)
            location.send(at(795.0, 0.0), accuracyMeters = 120f)
            runCurrent()
            val after = session.walking
            assertEquals(before.progress, after.progress)
            assertEquals(before.extraSeconds, after.extraSeconds, 0.0)
            assertEquals(announced, events.filterIsInstance<NavigationEvent.Announce>().size)
        }
        // The next poor fix is followed from where the walker was.
        advanceTimeBy(1_000)
        location.send(at(610.0, 0.0), accuracyMeters = 120f)
        runCurrent()
        assertEquals(610.0, session.walking.progress!!.alongMeters, 1.0)
        assertTrue(router.requests.isEmpty())
    }

    @Test
    fun aCoarseFixPastTheEndDoesNotKeepTheArrivalFromBeingAnnounced() = runTest(dispatcher) {
        val session = session()
        val events = events(session)
        session.start(denseWalk())
        runCurrent()
        for (x in 25..650 step 25) walkTo(x.toDouble(), 0.0)
        advanceTimeBy(1_000)
        location.send(at(810.0, 0.0), accuracyMeters = 120f)
        runCurrent()
        assertTrue(session.state.value is NavigationState.Walking)

        walkTo(790.0, 0.0)
        assertTrue(session.state.value is NavigationState.Arrived)
        val last = events.filterIsInstance<NavigationEvent.Announce>().last()
        assertEquals(ManeuverKind.Arrive, last.announcement.maneuver.maneuver.kind)
    }

    @Test
    fun aCoarseFixBeyondTheEndChangesNothingButThePosition() = runTest(dispatcher) {
        val session = session()
        val events = events(session)
        session.start(denseWalk())
        runCurrent()
        for (x in 25..650 step 25) walkTo(x.toDouble(), 0.0)
        val before = session.walking
        val announced = events.filterIsInstance<NavigationEvent.Announce>().size

        advanceTimeBy(1_000)
        location.send(at(850.0, 0.0), accuracyMeters = 120f)
        runCurrent()
        val after = session.walking
        assertEquals(before.progress, after.progress)
        assertEquals(before.extraSeconds, after.extraSeconds, 0.0)
        assertEquals(announced, events.filterIsInstance<NavigationEvent.Announce>().size)

        for (x in listOf(760.0, 790.0)) walkTo(x, 0.0)
        assertTrue(session.state.value is NavigationState.Arrived)
        val last = events.filterIsInstance<NavigationEvent.Announce>().last()
        assertEquals(ManeuverKind.Arrive, last.announcement.maneuver.maneuver.kind)
    }

    @Test
    fun aPoorFixReachesNoStopAndAGoodOneDoes() = runTest(dispatcher) {
        val session = session()
        val events = events(session)
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(250.0, 0.0)

        // 35 m from the fountain, but the fix could be anywhere within 120 m.
        advanceTimeBy(1_000)
        location.send(at(300.0, -15.0), accuracyMeters = 120f)
        runCurrent()
        assertTrue(session.walking.near.isEmpty())
        assertTrue(session.walking.reached.isEmpty())
        assertTrue(visits.recorded.isEmpty())
        assertTrue(events.filterIsInstance<NavigationEvent.Passing>().isEmpty())

        advanceTimeBy(1_000)
        location.send(at(300.0, -15.0), accuracyMeters = 10f)
        runCurrent()
        assertEquals(setOf(TestWalk.fountain.id), session.walking.reached)
        assertEquals(listOf(TestWalk.fountain), visits.recorded)
    }

    @Test
    fun aPoorFixDoesNotJumpTheWalkerAlongTheRoute() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(100.0, 0.0)
        advanceTimeBy(1_000)
        location.send(at(700.0, 0.0), accuracyMeters = 120f)
        runCurrent()
        // Held to the stretch around where it was; a good fix there is a skip ahead.
        // The window reaches to 300 m, and takes in whole path segments: the one ending at 400 m.
        assertTrue(session.walking.progress!!.alongMeters <= 400.0)
        walkTo(700.0, 0.0)
        assertEquals(700.0, session.walking.progress!!.alongMeters, 1.0)
    }

    @Test
    fun aFailedVisitWriteDoesNotEndTheWalk() = runTest(dispatcher) {
        visits.failure = IllegalStateException("database or disk is full")
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(290.0, 0.0)
        walkTo(310.0, 0.0)

        assertEquals(setOf(TestWalk.fountain.id), session.walking.reached)
        assertEquals(1, location.fixes.subscriptionCount.value)
    }

    @Test
    fun anUnexpectedFailureWhileRoutingAgainKeepsTheOldRoute() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        router.failure = IllegalStateException("boom")
        walkTo(100.0, 0.0)
        repeat(11) { walkTo(100.0, 80.0) }

        assertEquals(1, router.requests.size)
        assertEquals(TestWalk.route, session.walking.route)
        assertFalse(session.walking.rerouting)
    }

    @Test
    fun aWalkWaitingForAPermissionAnswerIsKeptByTheSession() = runTest(dispatcher) {
        val session = session()
        val walk = TestWalk.walk()
        // Held by the session, not by a screen, so a recreated screen finds it when the answer comes.
        session.pendingStart = walk
        assertEquals(walk, session.pendingStart)
        assertEquals(NavigationState.Idle, session.state.value)
    }

    @Test
    fun theWalkEndsAtTheDestination() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        for (x in listOf(100.0, 290.0, 500.0, 600.0, 700.0, 790.0)) walkTo(x, 0.0)

        val arrived = session.state.value as NavigationState.Arrived
        assertEquals(setOf(TestWalk.fountain.id, TestWalk.statue.id), arrived.reached)
        // The positions stop.
        assertEquals(0, location.fixes.subscriptionCount.value)
    }

    @Test
    fun endingStopsThePositions() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        assertEquals(1, location.fixes.subscriptionCount.value)

        session.end()
        runCurrent()
        assertEquals(NavigationState.Idle, session.state.value)
        assertEquals(0, location.fixes.subscriptionCount.value)
    }

    private fun stop(id: String, x: Double, y: Double, alongMeters: Double) =
        PlannedStop(Candidate(Poi(id, Category.Art, at(x, y), Attribution(SourceKind.OpenStreetMap, "ODbL"), name = id)), alongMeters)

    /** A fix at ([x], [y]) meters with [accuracy], a second after the last. */
    private fun TestScope.fixTo(x: Double, y: Double, accuracy: Float) {
        advanceTimeBy(1_000)
        location.send(at(x, y), accuracyMeters = accuracy)
        runCurrent()
    }

    @Test
    fun aFixBesideTheEndThatCouldReachAStopDoesNotMoveTheWalk() = runTest(dispatcher) {
        val session = session()
        val events = events(session)
        session.start(denseWalk())
        runCurrent()
        for (x in 25..650 step 25) walkTo(x.toDouble(), 0.0)
        val before = session.walking
        val announced = events.filterIsInstance<NavigationEvent.Announce>().size

        // 40 m beside the end, accuracy 35 m: good enough to reach a stop, but no arrival.
        fixTo(800.0, 40.0, 35f)
        val after = session.walking
        assertEquals(at(800.0, 40.0), after.fix?.position)
        assertEquals(before.progress, after.progress)
        assertEquals(before.extraSeconds, after.extraSeconds, 0.0)
        assertEquals(announced, events.filterIsInstance<NavigationEvent.Announce>().size)

        // The way in is still ahead: the turn-by-turn goes on and the arrival is announced.
        walkTo(710.0, 0.0)
        assertEquals(710.0, session.walking.progress!!.alongMeters, 1.0)
        // The arrival is announced 100 m and 30 m before the end, the last one with the arrival itself.
        assertEquals(announced + 1, events.filterIsInstance<NavigationEvent.Announce>().size)
        walkTo(760.0, 0.0)
        assertEquals(announced + 1, events.filterIsInstance<NavigationEvent.Announce>().size)
        walkTo(790.0, 0.0)
        assertTrue(session.state.value is NavigationState.Arrived)
        val last = events.filterIsInstance<NavigationEvent.Announce>().last()
        assertEquals(ManeuverKind.Arrive, last.announcement.maneuver.maneuver.kind)
        assertEquals(30.0, last.announcement.thresholdMeters, 0.0)
        assertEquals(announced + 2, events.filterIsInstance<NavigationEvent.Announce>().size)
    }

    @Test
    fun aStopNearTheEndIsReachedByAFixBesideTheEnd() = runTest(dispatcher) {
        val session = session()
        val events = events(session)
        val lookout = stop("lookout", 790.0, 20.0, alongMeters = 790.0)
        session.start(denseWalk(listOf(lookout)))
        runCurrent()
        for (x in 25..650 step 25) walkTo(x.toDouble(), 0.0)
        val before = session.walking

        fixTo(800.0, 40.0, 35f)
        val after = session.walking
        assertEquals(setOf(TestWalk.fountain.id, TestWalk.statue.id, "lookout"), after.reached)
        assertEquals(listOf("lookout"), after.near.map { it.poi.id })
        assertEquals(listOf("lookout"), visits.recorded.map { it.id }.filter { it == "lookout" })
        assertEquals(listOf("lookout"), events.filterIsInstance<NavigationEvent.Passing>().map { it.stop.id }.filter { it == "lookout" })
        assertEquals(before.progress, after.progress)
        assertEquals(before.extraSeconds, after.extraSeconds, 0.0)
    }

    @Test
    fun aWalkerWhoOvershootsTheDestinationOnCoarseFixesIsRoutedAgainFromThere() = runTest(dispatcher) {
        val session = session()
        // One stop ahead of where the walker gets to, one behind that was never reached.
        val ahead = stop("ahead", 700.0, 100.0, alongMeters = 700.0)
        val behind = stop("behind", 500.0, 100.0, alongMeters = 500.0)
        session.start(denseWalk(listOf(behind, ahead)))
        runCurrent()
        for (x in 25..650 step 25) walkTo(x.toDouble(), 0.0)
        val kept = session.walking.progress

        // Only coarse fixes, 150 m past the end, for longer than the off-route time.
        repeat(OffRouteDetector.HOLD_MILLIS.toInt() / 1_000 + 2) { fixTo(950.0, 0.0, 60f) }

        val walking = session.walking
        assertTrue(router.requests.isNotEmpty())
        // The first request is the direct walk from here; the next goes through the stop ahead, not the one behind.
        assertEquals(listOf(at(950.0, 0.0), TestWalk.end), router.requests[0].map { it.position })
        assertEquals(listOf(at(950.0, 0.0), ahead.candidate.poi.position, TestWalk.end), router.requests[1].map { it.position })
        assertEquals(at(950.0, 0.0), walking.route.path.first())
        // The rail goes on from the last progress kept, not from the end.
        assertEquals(kept!!.alongMeters, walking.behindMeters, 1.0)
        assertTrue(walking.behindMeters < 700.0)
    }

    @Test
    fun aLaterRerouteRoundDoesNotStartFromAPoorFix() = runTest(dispatcher) {
        val session = session()
        session.start(TestWalk.walk())
        runCurrent()
        walkTo(100.0, 0.0)
        var slow = true
        router.latency = { waypoints -> if (waypoints.size > 2 && slow) 3_000L.also { slow = false } else 0L }
        repeat(11) { walkTo(100.0, 80.0) }
        assertTrue(session.walking.rerouting)
        // The walker reaches the statue while the planner works, so the answer is stale and a second
        // round follows. The newest fix by then is a poor one, 250 m wide and far off.
        walkTo(600.0, -5.0)
        assertEquals(setOf(TestWalk.statue.id), session.walking.reached)
        fixTo(600.0, 300.0, 250f)

        advanceTimeBy(3_000)
        runCurrent()
        val second = router.requests.drop(2)
        assertTrue(second.isNotEmpty())
        // The round starts where the first one did, not from the poor fix.
        assertEquals(at(100.0, 80.0), second.first().first().position)
    }
}
