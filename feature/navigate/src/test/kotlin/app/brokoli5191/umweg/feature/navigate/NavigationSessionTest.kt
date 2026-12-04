package app.brokoli5191.umweg.feature.navigate

import app.brokoli5191.umweg.core.wander.nav.OffRouteDetector
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.feature.navigate.TestWalk.at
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

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationSessionTest {
    private val dispatcher = StandardTestDispatcher()
    private val location = FakeLocationSource()
    private val router = FakeRouter()
    private val visits = FakeVisits()

    private fun TestScope.session() =
        NavigationSession(location, router, visits, backgroundScope, elapsedMillis = { testScheduler.currentTime })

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
}
