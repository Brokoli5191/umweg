package app.brokoli5191.umweg.feature.navigate

import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import app.brokoli5191.umweg.feature.navigate.TestWalk.at
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NavigateViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val location = FakeLocationSource()
    private val router = FakeRouter()
    private val visits = FakeVisits()
    private val places = FakePlaces()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** A session with a walk started, and its screen's view model, collected as the screen does. */
    private fun TestScope.walking(walk: Walk = TestWalk.walk()): Pair<NavigationSession, NavigateViewModel> {
        val session = NavigationSession(location, router, visits, backgroundScope, elapsedMillis = { testScheduler.currentTime }, compute = StandardTestDispatcher(testScheduler))
        val vm = NavigateViewModel(session, places, wallClock = { NOON }, compute = StandardTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        session.start(walk)
        runCurrent()
        return session to vm
    }

    /** A fix at ([x], [y]) meters, a second after the last. */
    private fun TestScope.walkTo(x: Double, y: Double) {
        advanceTimeBy(1_000)
        location.send(at(x, y))
        runCurrent()
    }

    @Test
    fun theScreenShowsTheWalk() = runTest(dispatcher) {
        val (_, vm) = walking()
        var state = vm.state.value
        assertEquals(TestWalk.route.path, state.route)
        assertEquals(TestWalk.end, state.destination)
        assertNull(state.next)
        // The stops on the rail, at 300 and 600 of 800 m.
        assertEquals(listOf(TestWalk.fountain, TestWalk.statue), state.stops.map { it.poi })
        assertEquals(0.375f, state.stops[0].fraction, 0.005f)
        assertEquals(0.75f, state.stops[1].fraction, 0.005f)
        assertEquals(ExtraTime.Left(160.0), state.extra)
        assertEquals(NOON + 640_000, state.arrivalMillis)

        walkTo(200.0, 0.0)
        state = vm.state.value
        assertEquals(0.25f, state.walked, 0.005f)
        assertEquals(ManeuverKind.Left, state.next?.maneuver?.kind)
        assertEquals(600.0, state.remainingMeters, 1.0)
        assertEquals((NOON + 480_000).toDouble(), state.arrivalMillis.toDouble(), 1_000.0)
        assertFalse(state.arrived)
    }

    @Test
    fun theCardShowsTheStopBeingPassedWithItsPicture() = runTest(dispatcher) {
        val (_, vm) = walking()
        walkTo(250.0, 0.0)
        assertNull(vm.state.value.passing)

        walkTo(290.0, 0.0)
        val passing = vm.state.value.passing
        assertEquals(TestWalk.fountain.id, passing?.id)
        // Its details are looked up in the walk's languages, for the picture and its license.
        assertNotNull(passing?.image)
        assertEquals(listOf(TestWalk.fountain.id to listOf("de", "en")), places.details)
        assertTrue(vm.state.value.stops.single { it.poi.id == TestWalk.fountain.id }.reached)

        walkTo(400.0, 0.0)
        assertNull(vm.state.value.passing)
    }

    @Test
    fun withoutDetailsTheCardShowsWhatIsKnown() = runTest(dispatcher) {
        val (_, vm) = walking()
        places.failure = IOException("offline")
        walkTo(250.0, 0.0)
        walkTo(290.0, 0.0)
        assertEquals(TestWalk.fountain, vm.state.value.passing)
    }

    @Test
    fun detailsThatFailInAnyWayLeaveTheCardAsItWas() = runTest(dispatcher) {
        val (_, vm) = walking()
        places.failure = IllegalStateException("unexpected")
        walkTo(250.0, 0.0)
        walkTo(290.0, 0.0)
        assertEquals(TestWalk.fountain, vm.state.value.passing)
    }

    @Test
    fun detailsThatFailInAnyWayLeaveTheSheetAsItWas() = runTest(dispatcher) {
        val (_, vm) = walking()
        // SerializationException, which a details parser may throw, is an IllegalArgumentException.
        places.failure = IllegalArgumentException("not json")
        vm.onStopClick(TestWalk.statue.id)
        runCurrent()
        assertEquals(TestWalk.statue, vm.state.value.selected)
    }

    @Test
    fun theSheetSaysItsDetailsAreLoadingUntilTheyAreThere() = runTest(dispatcher) {
        val (_, vm) = walking()
        places.detailsMillis = 1_000
        vm.onStopClick(TestWalk.statue.id)
        runCurrent()
        assertTrue(vm.state.value.selectedLoading)
        advanceTimeBy(1_001)
        runCurrent()
        assertFalse(vm.state.value.selectedLoading)
        assertNotNull(vm.state.value.selected?.image)

        // Known details open without loading; a failed lookup ends it.
        vm.onStopDismiss()
        vm.onStopClick(TestWalk.statue.id)
        runCurrent()
        assertFalse(vm.state.value.selectedLoading)
        vm.onStopDismiss()
        places.failure = IllegalStateException("unexpected")
        vm.onStopClick(TestWalk.fountain.id)
        runCurrent()
        assertTrue(vm.state.value.selectedLoading)
        advanceTimeBy(1_001)
        runCurrent()
        assertFalse(vm.state.value.selectedLoading)
    }

    @Test
    fun aTappedStopOpensItsSheetWithTheDetails() = runTest(dispatcher) {
        val (_, vm) = walking()
        vm.onStopClick(TestWalk.statue.id)
        runCurrent()
        assertEquals(TestWalk.statue.id, vm.state.value.selected?.id)
        assertNotNull(vm.state.value.selected?.image)

        vm.onStopDismiss()
        runCurrent()
        assertNull(vm.state.value.selected)
    }

    @Test
    fun aStopLeftBehindByARerouteStillOpensItsSheet() = runTest(dispatcher) {
        val (session, vm) = walking()
        walkTo(290.0, 0.0)
        walkTo(400.0, 0.0)
        repeat(11) { walkTo(400.0, 90.0) }
        val walking = session.state.value as NavigationState.Walking
        assertEquals(listOf(TestWalk.fountain), walking.behind.map { it.poi })
        assertTrue(walking.stops.none { it.poi.id == TestWalk.fountain.id })

        // The rail still draws it, so a tap on it must open something.
        vm.onStopClick(TestWalk.fountain.id)
        runCurrent()
        assertEquals(TestWalk.fountain.id, vm.state.value.selected?.id)
    }

    @Test
    fun aStopTheNewPlanDroppedStillOpensItsSheet() = runTest(dispatcher) {
        // Without a detour the new plan keeps only the stops on its way; the walker is led far from the statue.
        val direct = TestWalk.walk().let { Walk(it.plan, it.end, detour = 0.0, score = it.score, others = emptyList(), languages = it.languages) }
        val (session, vm) = walking(direct)
        walkTo(100.0, 0.0)
        repeat(11) { walkTo(100.0, 400.0) }
        val walking = session.state.value as NavigationState.Walking
        assertTrue(walking.route != TestWalk.route)
        assertTrue(walking.stops.none { it.poi.id == TestWalk.statue.id })
        assertTrue(walking.behind.none { it.poi.id == TestWalk.statue.id })

        vm.onStopClick(TestWalk.statue.id)
        runCurrent()
        assertEquals(TestWalk.statue.id, vm.state.value.selected?.id)
    }

    @Test
    fun theBannerShowsTheStartInstructionUntilTheWalkerIs30MetersOn() = runTest(dispatcher) {
        val (_, vm) = walking()
        walkTo(5.0, 0.0)
        // The depart maneuver counts as passed on the first fix, but the banner says where to start.
        assertEquals(ManeuverKind.Depart, vm.state.value.next?.maneuver?.kind)
        assertEquals("Walk east.", vm.state.value.next?.maneuver?.instruction)
        assertEquals(395.0, vm.state.value.next!!.distanceMeters, 1.0)

        walkTo(40.0, 0.0)
        assertEquals(ManeuverKind.Left, vm.state.value.next?.maneuver?.kind)
        assertEquals(360.0, vm.state.value.next!!.distanceMeters, 1.0)
    }

    @Test
    fun atTheEndOfTheRouteTheBannerKeepsTheLastManeuverWhileFixesComeInThatDoNotArrive() = runTest(dispatcher) {
        val (session, vm) = walking()
        for (x in listOf(100.0, 290.0, 500.0, 600.0, 700.0)) walkTo(x, 0.0)
        repeat(3) {
            advanceTimeBy(1_000)
            location.send(at(795.0, 0.0), accuracyMeters = 120f)
            runCurrent()
            // Not "waiting for your position": that is for no progress at all.
            assertTrue(session.state.value is NavigationState.Walking)
            assertEquals(ManeuverKind.Arrive, vm.state.value.next?.maneuver?.kind)
        }
    }

    @Test
    fun theEyeShowsThePlacesOffTheRoute() = runTest(dispatcher) {
        val (_, vm) = walking()
        assertTrue(vm.state.value.others.isEmpty())

        vm.onShowOthersChange(true)
        runCurrent()
        assertTrue(vm.state.value.showOthers)
        assertEquals(listOf(TestWalk.bench), vm.state.value.others)
        // Those open their sheet too.
        vm.onStopClick(TestWalk.bench.id)
        runCurrent()
        assertEquals(TestWalk.bench.id, vm.state.value.selected?.id)

        vm.onShowOthersChange(false)
        runCurrent()
        assertTrue(vm.state.value.others.isEmpty())
    }

    @Test
    fun theStonesOnTheRouteAreAlwaysOnTheMapAndTheEyeAddsNoStoneOffIt() = runTest(dispatcher) {
        fun stone(id: String, y: Double) = TestWalk.bench.copy(id = id, name = null, group = "stolperstein|gasse|$id", position = TestWalk.at(500.0, y))
        val onRoute = stone("on", 8.0)
        val off = stone("off", 60.0)
        val walk = TestWalk.walk().let { Walk(it.plan, it.end, it.detour, it.score, others = it.others + listOf(onRoute, off), languages = it.languages) }
        val (_, vm) = walking(walk)

        // The eye is off: the stone on the route is drawn, the bench and the stone off the route are not.
        assertEquals(listOf("on"), vm.state.value.others.map { it.id })
        vm.onStopClick("on")
        runCurrent()
        assertEquals("on", vm.state.value.selected?.id)

        vm.onShowOthersChange(true)
        runCurrent()
        assertEquals(setOf("on", "bench"), vm.state.value.others.map { it.id }.toSet())
        vm.onShowOthersChange(false)
        runCurrent()
        assertEquals(listOf("on"), vm.state.value.others.map { it.id })
    }

    private fun stoneAt(id: String, x: Double, y: Double) =
        TestWalk.bench.copy(id = id, name = null, group = "stolperstein|gasse|$id", position = TestWalk.at(x, y))

    private fun walkWith(others: List<Poi>) = TestWalk.walk().let { Walk(it.plan, it.end, it.detour, it.score, others = others, languages = it.languages) }

    /** A view model whose stones are looked for on [workerScheduler], which the test runs by hand. */
    private fun TestScope.withWorker(workerScheduler: TestCoroutineScheduler, walk: Walk, subscribeFirst: Boolean = true): Pair<NavigationSession, NavigateViewModel> {
        val session = NavigationSession(location, router, visits, backgroundScope, elapsedMillis = { testScheduler.currentTime }, compute = StandardTestDispatcher(testScheduler))
        val vm = NavigateViewModel(session, places, wallClock = { NOON }, compute = StandardTestDispatcher(workerScheduler, "worker"))
        if (subscribeFirst) backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        session.start(walk)
        runCurrent()
        if (!subscribeFirst) backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        runCurrent()
        return session to vm
    }

    @Test
    fun theStonesAreFoundOffTheMainThread() = runTest(dispatcher) {
        val workerScheduler = TestCoroutineScheduler()
        val (_, vm) = withWorker(workerScheduler, walkWith(TestWalk.walk().others + stoneAt("on", 500.0, 8.0)))
        // The main thread does not look for them: until the worker runs, there are none.
        assertTrue(vm.state.value.others.isEmpty())
        workerScheduler.runCurrent()
        runCurrent()
        assertEquals(listOf("on"), vm.state.value.others.map { it.id })
    }

    @Test
    fun theWalkIsNotHeldBackWhileTheStonesAreBeingLookedFor() = runTest(dispatcher) {
        val workerScheduler = TestCoroutineScheduler()
        // As in the app: the walk starts, then the screen subscribes.
        val (_, vm) = withWorker(workerScheduler, walkWith(TestWalk.walk().others + stoneAt("on", 500.0, 8.0)), subscribeFirst = false)
        walkTo(100.0, 0.0)
        val state = vm.state.value
        assertTrue(state.route.isNotEmpty())
        assertEquals(2, state.stops.size)
        assertTrue(state.position != null)
        assertTrue(state.others.isEmpty())
    }

    @Test
    fun aNewRouteIsNotDrawnWithTheStonesOfTheOldOne() = runTest(dispatcher) {
        val workerScheduler = TestCoroutineScheduler()
        val (_, vm) = withWorker(workerScheduler, walkWith(TestWalk.walk().others + listOf(stoneAt("old", 100.0, 5.0), stoneAt("new", 500.0, 45.0))))
        workerScheduler.runCurrent()
        runCurrent()
        val firstRoute = vm.state.value.route
        assertEquals(listOf("old"), vm.state.value.others.map { it.id })
        walkTo(290.0, 0.0)
        walkTo(400.0, 0.0)
        repeat(11) { walkTo(400.0, 90.0) }

        // The worker has not looked at the new route yet: its stones are not the old route's.
        assertTrue(vm.state.value.route != firstRoute)
        assertTrue(vm.state.value.others.isEmpty())
        workerScheduler.runCurrent()
        runCurrent()
        assertEquals(listOf("new"), vm.state.value.others.map { it.id })
    }

    /** Counts how often the list is walked through: each search for the stones walks it once. */
    private class CountingList(private val delegate: List<Poi>) : List<Poi> by delegate {
        var iterations = 0

        override fun iterator(): Iterator<Poi> {
            iterations++
            return delegate.iterator()
        }
    }

    @Test
    fun theStonesAreLookedForOncePerRoute() = runTest(dispatcher) {
        val counting = CountingList(TestWalk.walk().others + listOf(stoneAt("old", 100.0, 5.0), stoneAt("new", 500.0, 45.0)))
        val (_, vm) = walking(walkWith(counting))
        assertEquals(1, counting.iterations)
        repeat(10) { walkTo(20.0 * (it + 1), 0.0) }
        vm.onFollowChange(false)
        runCurrent()
        assertEquals(1, counting.iterations)
        // A re-route is another route.
        walkTo(290.0, 0.0)
        walkTo(400.0, 0.0)
        repeat(11) { walkTo(400.0, 90.0) }
        repeat(5) { walkTo(450.0, 64.0) }
        assertEquals(2, counting.iterations)
    }

    @Test
    fun aStopLeftBehindByARerouteIsNotAnOtherPlace() = runTest(dispatcher) {
        val (session, vm) = walking()
        vm.onShowOthersChange(true)
        walkTo(290.0, 0.0)
        walkTo(400.0, 0.0)
        repeat(11) { walkTo(400.0, 90.0) }
        assertEquals(listOf(TestWalk.fountain), (session.state.value as NavigationState.Walking).behind.map { it.poi })

        val state = vm.state.value
        // The fountain stays on the rail, passed, below the walker; it is no other place.
        val fountain = state.stops.single { it.poi.id == TestWalk.fountain.id }
        assertTrue(fountain.reached)
        assertTrue(fountain.fraction < state.walked)
        assertEquals(listOf(TestWalk.bench), state.others)
    }

    @Test
    fun theMapMovedByHandStopsFollowingUntilRecentered() = runTest(dispatcher) {
        val (_, vm) = walking()
        assertTrue(vm.state.value.following)
        vm.onFollowChange(false)
        runCurrent()
        assertFalse(vm.state.value.following)
        vm.onFollowChange(true)
        runCurrent()
        assertTrue(vm.state.value.following)
    }

    @Test
    fun aNewWalkStartsWithACleanScreen() = runTest(dispatcher) {
        val (session, vm) = walking()
        vm.onShowOthersChange(true)
        vm.onFollowChange(false)
        runCurrent()

        val next = TestWalk.walk()
        session.start(next)
        runCurrent()
        assertFalse(vm.state.value.showOthers)
        assertTrue(vm.state.value.following)
        assertSame("the walk the screen is of", next, vm.state.value.walk)
    }

    @Test
    fun theExtraTimeCountsDownUntilTheDetoursAreWalked() = runTest(dispatcher) {
        val (_, vm) = walking()
        walkTo(200.0, 0.0)
        val left = vm.state.value.extra as ExtraTime.Left
        assertTrue(left.seconds < 160.0)
        // Past the fountain (20 m off the street) and the statue (15 m): both are reached.
        for (x in listOf(300.0, 400.0, 600.0, 700.0)) walkTo(x, 0.0)
        assertEquals(ExtraTime.Done, vm.state.value.extra)
    }

    @Test
    fun aRerouteThatDropsTheStopsLeftIsDirectNotWalked() = runTest(dispatcher) {
        // A detour so tight that the re-route from off the street cannot keep the statue.
        val (session, vm) = walking(TestWalk.walk(detour = 0.02))
        walkTo(290.0, 0.0)
        walkTo(400.0, 0.0)
        repeat(11) { walkTo(400.0, 90.0) }
        // On the new route, straight to the destination: no extra time is left.
        walkTo(500.0, 67.5)
        val walking = session.state.value as NavigationState.Walking
        assertEquals(listOf(TestWalk.fountain), walking.behind.map { it.poi })
        assertTrue(walking.stops.none { it.poi.id == TestWalk.statue.id })
        assertTrue(walking.extraSeconds < 30.0) // under the half minute that reads as direct
        assertEquals(ExtraTime.Direct, vm.state.value.extra)
    }

    @Test
    fun aStopStillAheadAfterARerouteIsNotWalked() = runTest(dispatcher) {
        // The re-route keeps the statue at little extra time: the walk is not done before it.
        val (session, vm) = walking()
        walkTo(290.0, 0.0)
        walkTo(400.0, 0.0)
        repeat(11) { walkTo(400.0, 90.0) }
        // On the new route's first leg, towards the statue.
        walkTo(500.0, 37.5)
        val walking = session.state.value as NavigationState.Walking
        assertTrue(walking.stops.any { it.poi.id == TestWalk.statue.id })
        assertTrue(TestWalk.statue.id !in walking.reached)
        assertTrue(walking.extraSeconds < 30.0) // under the half minute that reads as direct
        assertEquals(ExtraTime.Direct, vm.state.value.extra)
    }

    @Test
    fun aWalkWithoutADetourIsDirect() = runTest(dispatcher) {
        val (_, vm) = walking(TestWalk.walk(extraSeconds = 0.0))
        assertEquals(ExtraTime.Direct, vm.state.value.extra)
    }

    @Test
    fun theArrivalCountsTheStopsPassedAndDoneEndsTheWalk() = runTest(dispatcher) {
        val (session, vm) = walking()
        for (x in listOf(100.0, 290.0, 500.0, 600.0, 700.0, 790.0)) walkTo(x, 0.0)
        assertTrue(vm.state.value.arrived)
        assertEquals(2, vm.state.value.reachedCount)
        assertEquals(TestWalk.route.path, vm.state.value.route)

        vm.onEnd()
        runCurrent()
        assertEquals(NavigationState.Idle, session.state.value)
        assertFalse(vm.state.value.arrived)
    }

    @Test
    fun theScreenInFrontTakesOverFromTheNotifications() = runTest(dispatcher) {
        val (session, vm) = walking()
        vm.onVisibleChange(true)
        assertTrue(session.uiVisible.value)
        vm.onVisibleChange(false)
        assertFalse(session.uiVisible.value)
    }

    private companion object {
        /** Noon on 1 June 2026, UTC. */
        const val NOON = 1_780_315_200_000L
    }
}
