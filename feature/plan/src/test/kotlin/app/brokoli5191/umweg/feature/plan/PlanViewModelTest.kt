package app.brokoli5191.umweg.feature.plan

import androidx.lifecycle.SavedStateHandle
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.data.location.LocationReadiness
import app.brokoli5191.umweg.core.wander.geo.Corridor
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.boundsWidenedBy
import app.brokoli5191.umweg.core.wander.nav.RouteTracker
import app.brokoli5191.umweg.core.wander.plan.WanderPlanner
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import java.io.IOException
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlanViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val geocoder = FakeGeocoder()
    private val router = FakeRouter()
    private val location = FakeLocationSource()
    private val places = FakePlaces()
    private val visits = FakeVisits()
    private val hidden = MutableStateFlow<Set<Category>>(emptySet())

    /** The elapsed-realtime clock of the view model, in milliseconds. */
    private var now = 0L

    /** The phone's clock: a Monday morning, the phone in a time zone without summer time. */
    private var clock = at(LocalDateTime.of(2026, 12, 7, 10, 0))

    private fun at(time: LocalDateTime) = Clock.fixed(time.toInstant(ZoneOffset.UTC), ZoneOffset.UTC)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /**
     * A view model whose state is collected, as the screen does. The state is derived on the
     * main dispatcher, so a test lets it run ([runCurrent]) before reading it.
     */
    private fun TestScope.viewModel(saved: SavedStateHandle = SavedStateHandle(), compute: CoroutineDispatcher = dispatcher): PlanViewModel {
        val vm = PlanViewModel(geocoder, router, location, places, visits, hiddenCategories = hidden, language = { "de" }, compute = compute, saved = saved, elapsedRealtime = { now }, clock = clock)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        runCurrent()
        return vm
    }

    @Test
    fun typingSearchesOnceAfterAPause() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        for (text in listOf("M", "Ma", "Mar", "Market square")) {
            vm.onQueryChange(PlanField.Destination, text)
            advanceTimeBy(100)
        }
        assertTrue(geocoder.requests.isEmpty())
        advanceUntilIdle()
        assertEquals(listOf("Market square"), geocoder.requests.map { it.query })
        assertEquals("de", geocoder.requests.single().language)
        assertEquals(listOf("Market square"), vm.state.value.suggestions.map { it.name })
    }

    @Test
    fun oneLetterIsNoSearch() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onQueryChange(PlanField.Destination, "S")
        advanceUntilIdle()
        assertTrue(geocoder.requests.isEmpty())
        assertTrue(vm.state.value.suggestions.isEmpty())
    }

    @Test
    fun theSearchLeansTowardThePositionElseTheMap() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onMapMoved(There, zoom = 14.0)
        vm.onQueryChange(PlanField.Destination, "Park")
        advanceUntilIdle()
        assertEquals(There, geocoder.requests.last().near)

        vm.onMapMoved(There, zoom = 3.0) // The whole continent: no hint.
        vm.onQueryChange(PlanField.Destination, "Parks")
        advanceUntilIdle()
        assertNull(geocoder.requests.last().near)

        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.fixes.emit(Fix(Here, bearing = null, accuracyMeters = 10f))
        runCurrent()
        vm.onQueryChange(PlanField.Destination, "Parkhaus")
        advanceUntilIdle()
        assertEquals(Here, geocoder.requests.last().near)
    }

    @Test
    fun aFailedSearchSaysSo() = runTest(dispatcher) {
        geocoder.failure = IOException("offline")
        val vm = viewModel()
        vm.onQueryChange(PlanField.Destination, "Fairground")
        advanceUntilIdle()
        assertEquals(SearchStatus.Failed, vm.state.value.search)
    }

    @Test
    fun aSearchThatFailsInAnyWayIsAFailedSearch() = runTest(dispatcher) {
        // SerializationException, which the geocoder's parser may throw, is an IllegalArgumentException.
        for (failure in listOf(IllegalStateException("unexpected"), IllegalArgumentException("not json"))) {
            geocoder.failure = failure
            val vm = viewModel()
            vm.onQueryChange(PlanField.Destination, "Fairground")
            advanceUntilIdle()
            assertEquals(failure.toString(), SearchStatus.Failed, vm.state.value.search)
            assertTrue(vm.state.value.suggestions.isEmpty())
        }
    }

    @Test
    fun pickingADestinationRoutesFromThePosition() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.fixes.emit(Fix(Here, bearing = null, accuracyMeters = 10f))
        runCurrent()
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()

        assertEquals(listOf(Waypoint(Here), Waypoint(There)), router.requests.single())
        val state = vm.state.value
        assertEquals("Fairground", state.destinationQuery)
        assertNull(state.editing)
        val ready = state.route as RouteState.Ready
        assertEquals(0.0, ready.extraSeconds, 0.0)
    }

    @Test
    fun withoutPermissionTheScreenAsksOnceAndPlansOnYes() = runTest(dispatcher) {
        location.current = Fix(Here, bearing = null, accuracyMeters = 20f)
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.NotGranted)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        assertTrue(vm.state.value.askForLocation)
        assertEquals(RouteState.Locating, vm.state.value.route)

        vm.onLocationAskShown()
        runCurrent()
        assertFalse(vm.state.value.askForLocation)
        vm.onLocationPermissionResult(LocationAccess.Granted)
        advanceUntilIdle()
        assertEquals(Here, router.requests.single().first().position)
        assertTrue(vm.state.value.route is RouteState.Ready)
    }

    @Test
    fun aRefusedPermissionOpensTheStartField() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.NotGranted)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        vm.onLocationAskShown()
        vm.onLocationPermissionResult(LocationAccess.NotGranted)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(RouteState.Failed(RouteFailure.NoStart), state.route)
        assertTrue(state.startFieldShown)
        assertTrue(router.requests.isEmpty())

        // Not asked again: a typed start is the way on.
        vm.onEditingChange(PlanField.Start)
        vm.onPlacePicked(place("Station", Here))
        advanceUntilIdle()
        assertFalse(vm.state.value.askForLocation)
        assertEquals(listOf(Waypoint(Here), Waypoint(There)), router.requests.single())
    }

    @Test
    fun noPositionInTimeOpensTheStartField() = runTest(dispatcher) {
        location.current = null
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        assertEquals(RouteState.Failed(RouteFailure.NoStart), vm.state.value.route)
        assertTrue(vm.state.value.startFieldShown)
    }

    @Test
    fun routingFailuresAreNamedAndUnavailableCanBeRetried() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onShowStartField()
        vm.onPlacePicked(place("Station", Here))
        val failures = mapOf(
            RoutingException.Reason.NoRoute to RouteFailure.NoRoute,
            RoutingException.Reason.TooFar to RouteFailure.TooFar,
            RoutingException.Reason.Unavailable to RouteFailure.Unavailable,
        )
        for ((reason, failure) in failures) {
            router.answer = { throw RoutingException(reason, "test") }
            vm.onEditingChange(PlanField.Destination)
            vm.onPlacePicked(place("Fairground"))
            advanceUntilIdle()
            assertEquals(RouteState.Failed(failure), vm.state.value.route)
        }
        router.answer = { waypoints -> route(waypoints.map { it.position }) }
        vm.onRetry()
        advanceUntilIdle()
        assertTrue(vm.state.value.route is RouteState.Ready)
    }

    @Test
    fun clearingTheStartGoesBackToThePosition() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.fixes.emit(Fix(Here, bearing = null, accuracyMeters = 10f))
        runCurrent()
        vm.onShowStartField()
        runCurrent()
        assertEquals(PlanField.Start, vm.state.value.editing)
        vm.onPlacePicked(place("Somewhere else", There))
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground", There))
        advanceUntilIdle()
        assertEquals(There, router.requests.last().first().position)

        vm.onClearField(PlanField.Start)
        advanceUntilIdle()
        assertFalse(vm.state.value.startFieldShown)
        assertNull(vm.state.value.start)
        assertEquals(Here, router.requests.last().first().position)
    }

    @Test
    fun clearingTheStartFieldRestoresTheDestinationText() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        vm.onEditingChange(PlanField.Destination)
        vm.onQueryChange(PlanField.Destination, "Zoo")
        vm.onShowStartField()
        runCurrent()
        assertEquals("Zoo", vm.state.value.destinationQuery)

        vm.onClearField(PlanField.Start)
        advanceUntilIdle()
        assertNull(vm.state.value.editing)
        assertEquals("Fairground", vm.state.value.destinationQuery)
    }

    @Test
    fun aLocationSourceThatThrowsMeansNoStart() = runTest(dispatcher) {
        location.failure = IllegalStateException("provider died")
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        assertEquals(RouteState.Failed(RouteFailure.NoStart), vm.state.value.route)
        assertTrue(vm.state.value.startFieldShown)
    }

    @Test
    fun aNewPlanForgetsTheRouteButKeepsTheDetour() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onDetourChange(4)
        vm.onShowStartField()
        vm.onPlacePicked(place("Station", Here))
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        vm.onNewPlan()
        runCurrent()
        val state = vm.state.value
        assertEquals(RouteState.Idle, state.route)
        assertNull(state.destination)
        assertEquals("", state.destinationQuery)
        assertEquals(4, state.detourStop)
    }

    @Test
    fun aPickedPlaceStopsThePendingSearch() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        vm.onQueryChange(PlanField.Destination, "Prat")
        advanceTimeBy(100)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        assertTrue(geocoder.requests.isEmpty())
        assertTrue(vm.state.value.suggestions.isEmpty())
    }

    @Test
    fun aPickedPlaceIsHandedToTheFieldAndItsEchoIsNoSearch() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        runCurrent()
        assertEquals(1, vm.state.value.queryRevision)
        // The field takes the name over and reports it back.
        vm.onQueryChange(PlanField.Destination, "Fairground")
        advanceUntilIdle()
        assertTrue(geocoder.requests.isEmpty())
        assertNull(vm.state.value.editing)
    }

    @Test
    fun positionsAreOnlyAskedForWithThePermission() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.NotGranted)
        runCurrent()
        assertEquals(0, location.updatesRequested)
        vm.onLocationAccessChecked(LocationAccess.Granted)
        runCurrent()
        assertEquals(1, location.updatesRequested)
        location.fixes.emit(Fix(Here, bearing = 90f, accuracyMeters = 5f))
        runCurrent()
        assertEquals(Here, vm.state.value.position?.position)
    }

    /** A route from [Here] to [There] through the position, and the places found for it. */
    private fun TestScope.planned(vm: PlanViewModel) {
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
    }

    @Test
    fun theWalkGoesThroughTheBestPlacesTheDetourAllowsInWalkingOrder() = runTest(dispatcher) {
        router.answer = ::walked
        val middle = LatLon(48.205, 16.375)
        places.places = listOf(
            poi("osm:statue", Category.Art, middle, name = "Statue"),
            // The same statue from another source, a few meters off: merged.
            poi("wikipedia:statue", Category.Art, LatLon(48.20505, 16.37502), name = "Statue", source = SourceKind.Wikipedia),
            poi("osm:fountain", Category.Fountain, LatLon(48.2045, 16.3755), name = "Fountain"),
            poi("osm:park", Category.Park, LatLon(48.2055, 16.3745), name = "Park"),
            // Inside the box, outside the corridor of a 30 % detour.
            poi("osm:far", Category.Curiosity, LatLon(48.2, 16.38), name = "Far"),
        )
        // The pack makes fountains count most.
        places.packs = listOf(CityPacks.parsePack(TEST_PACK))
        val vm = viewModel()
        planned(vm)

        val find = places.finds.single()
        assertEquals("de", find.language)
        assertTrue(Here in find.box && There in find.box)
        val state = vm.state.value
        assertEquals(listOf("osm:fountain", "osm:statue", "osm:park"), state.stops.map { it.id })
        assertEquals("Statue", state.stops[1].name)
        // The direct walk, then the walk through the stops, passed without stopping.
        val (direct, wander) = router.requests
        assertEquals(listOf(Here, There), direct.map { it.position })
        assertEquals(listOf(false, true, true, true, false), wander.map { it.passThrough })
        val ready = state.route as RouteState.Ready
        assertEquals(wander.map { it.position }, ready.route.path)
        assertEquals(direct.map { it.position }, state.baseline)
        assertEquals(walked(direct).durationSeconds, ready.baselineSeconds, 1e-6)
        assertTrue(ready.extraSeconds > 0.0)
        assertFalse(state.replanning)
    }

    @Test
    fun stonesAtOneAddressAreOneCandidateAndNeverAStop() = runTest(dispatcher) {
        router.answer = ::walked
        val middle = LatLon(48.205, 16.375)
        fun stone(node: Int, name: String, at: LatLon, key: String = "stolperstein|spiegelgasse|3") =
            poi("osm:node/$node", Category.Historic, at, name = name).copy(group = key)
        places.places = listOf(
            stone(105, "Eva Roth", LatLon(middle.lat + 0.000004, middle.lon)),
            stone(101, "Anna Roth", middle),
            stone(104, "Dora Roth", LatLon(middle.lat + 0.000003, middle.lon)),
            stone(102, "Berta Roth", LatLon(middle.lat + 0.000001, middle.lon)),
            stone(103, "Carl Roth", LatLon(middle.lat + 0.000002, middle.lon)),
            poi("osm:fountain", Category.Fountain, LatLon(48.2045, 16.3755), name = "Fountain"),
        )
        val vm = viewModel()
        planned(vm)

        // The address is one place for the walk's map (the screen shows it only where the route
        // passes), and no stone, alone or bundled, is a stop.
        assertEquals(setOf("osm:fountain"), vm.state.value.stops.map { it.id }.toSet())
        val walk = vm.walk ?: throw AssertionError("no walk to start")
        val bundle = walk.others.single { it.isBundle }
        assertEquals("osm:node/101", bundle.id)
        assertEquals(listOf("Anna Roth", "Berta Roth", "Carl Roth", "Dora Roth", "Eva Roth"), bundle.members.map { it.name })
        assertNull(bundle.name)
        assertTrue(walk.others.none { it.id.startsWith("osm:node/10") && it.id != "osm:node/101" })
    }

    @Test
    fun aPlaceWalkedPastLatelyCountsForLess() = runTest(dispatcher) {
        router.answer = ::walked
        val frame = LocalFrame(Here)
        val across = frame.point(There)
        val side = Vec(across.y, -across.x).unit()
        // On either side of the middle of the walk; the detour has room for one of them.
        places.places = listOf(
            poi("osm:seen", Category.Art, frame.latLon(across * 0.5 + side * 280.0)),
            poi("osm:new", Category.Art, frame.latLon(across * 0.5 - side * 300.0)),
        )
        val fresh = viewModel()
        planned(fresh)
        assertEquals(listOf("osm:seen"), fresh.state.value.stops.map { it.id })

        visits.recent = setOf("osm:seen")
        val again = viewModel()
        planned(again)
        assertEquals(listOf("osm:new"), again.state.value.stops.map { it.id })
    }

    @Test
    fun whileTheDetourIsPlannedTheDirectWalkShowsDashed() = runTest(dispatcher) {
        router.answer = ::walked
        places.findMillis = 1_000
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceTimeBy(500)
        assertEquals(RouteState.Planning, vm.state.value.route)
        assertEquals(listOf(Here, There), vm.state.value.baseline)
        advanceUntilIdle()
        // Nothing to visit: the direct walk itself, solid.
        val ready = vm.state.value.route as RouteState.Ready
        assertEquals(listOf(Here, There), ready.route.path)
        assertTrue(vm.state.value.baseline.isEmpty())
    }

    @Test
    fun treeLinedStreetsAreStopsCreditedToTheirSource() = runTest(dispatcher) {
        router.answer = ::walked
        // A row of 16 trees, 150 m, across the middle of the walk.
        places.trees = List(16) { i -> TreePoint("city-trees:$i", LatLon(48.2045 + i * 0.00009, 16.3755), "Tilia cordata") }
        val credit = Attribution(SourceKind.CityData, "CC BY 4.0", name = "Street trees")
        places.treeCredits = mapOf("city-trees" to credit)
        val vm = viewModel()
        planned(vm)

        val stop = vm.state.value.stops.single()
        assertEquals(Category.Tree, stop.category)
        assertEquals(credit, stop.attribution)
        assertEquals("Tilia cordata", stop.text?.value)
        // Walked from one end of the row to the other.
        assertEquals(4, router.requests.last().size)
    }

    @Test
    fun aTappedStopOpensWithWhatIsKnownAndIsFilledIn() = runTest(dispatcher) {
        places.places = listOf(poi("osm:statue", Category.Art, LatLon(48.205, 16.375), name = "Statue"))
        places.languages = listOf("de", "en")
        places.detailsMillis = 1_000
        val vm = viewModel()
        planned(vm)

        vm.onStopClick("osm:statue")
        runCurrent()
        assertEquals("osm:statue", vm.state.value.selected?.id)
        assertNull(vm.state.value.selected?.text)
        advanceUntilIdle()
        assertEquals(listOf("osm:statue" to listOf("de", "en")), places.details)
        assertEquals("More about Statue.", vm.state.value.selected?.text?.value)

        vm.onStopClick("unknown")
        runCurrent()
        assertEquals("osm:statue", vm.state.value.selected?.id)
        vm.onStopDismiss()
        runCurrent()
        assertNull(vm.state.value.selected)
    }

    @Test
    fun theDetourSliderPlansAgainOnceItRests() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(
            poi("osm:near", Category.Art, LatLon(48.2052, 16.3748)),
            poi("osm:wider", Category.Art, LatLon(48.2075, 16.3705)),
        )
        val vm = viewModel()
        planned(vm)
        assertEquals(1, places.finds.size)
        val planned = vm.state.value.route

        vm.onDetourChange(4)
        // The last plan stays, faded, until the new one is there.
        runCurrent()
        assertTrue(vm.state.value.replanning)
        assertEquals(planned, vm.state.value.route)
        advanceTimeBy(PlanViewModel.REPLAN_DEBOUNCE_MS / 2)
        vm.onDetourChange(3)
        advanceTimeBy(PlanViewModel.REPLAN_DEBOUNCE_MS / 2)
        assertEquals(1, places.finds.size)
        advanceUntilIdle()
        assertEquals(2, places.finds.size)
        assertFalse(vm.state.value.replanning)
        // 50 % more is a wider corridor than 30 % more.
        val (before, after) = places.finds.map { it.box }
        assertTrue(after.north > before.north && after.west < before.west)

        vm.onDetourChange(3)
        advanceUntilIdle()
        assertEquals(2, places.finds.size)
        // The direct walk does not change with the detour: asked for once.
        assertEquals(1, router.requests.count { it.size == 2 })

        // No detour: the direct walk, with the places right on it.
        vm.onDetourChange(0)
        advanceUntilIdle()
        val ready = vm.state.value.route as RouteState.Ready
        assertEquals(listOf(Here, There), ready.route.path)
        assertTrue(vm.state.value.baseline.isEmpty())
        assertEquals(listOf("osm:near"), vm.state.value.stops.map { it.id })
    }

    @Test
    fun theStateSaysWhenAReplanStartsAndWhenItsRouteHasCome() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(poi("osm:near", Category.Art, LatLon(48.2052, 16.3748)))
        val vm = viewModel()
        planned(vm)
        val first = vm.state.value
        assertEquals(1, first.routeRevision)

        // There and back before the slider rests: the same detour, planned again.
        vm.onDetourChange(3)
        runCurrent()
        assertTrue(vm.state.value.replanning)
        assertEquals(1, vm.state.value.routeRevision)
        vm.onDetourChange(first.detourStop)
        advanceTimeBy(PlanViewModel.REPLAN_DEBOUNCE_MS - 1)
        assertTrue(vm.state.value.replanning)
        assertEquals(first.route, vm.state.value.route)
        advanceUntilIdle()
        // The new route is the same as the old one; the revision still says it has come, in the update that ends the re-plan.
        val again = vm.state.value
        assertFalse(again.replanning)
        assertEquals(first.route, again.route)
        assertEquals(2, again.routeRevision)

        // A new plan does not count back: its first route is a new value too.
        vm.onNewPlan()
        assertEquals(2, vm.state.value.routeRevision)
        planned(vm)
        assertEquals(3, vm.state.value.routeRevision)
    }

    @Test
    fun theRoutesAreCountedUnderATokenOfTheViewModel() = runTest(dispatcher) {
        router.answer = ::walked
        val vm = viewModel()
        val token = vm.state.value.routeToken
        planned(vm)
        vm.onNewPlan()
        planned(vm)
        assertEquals(2, vm.state.value.routeRevision)
        assertEquals(token, vm.state.value.routeToken)
        // One made again (after the process ended, say) counts from the start under another.
        assertNotEquals(token, viewModel().state.value.routeToken)
    }

    // What the map is given while a walk is planned again, and around it (see PlanOverlayTest).

    @Test
    fun aReplanTakesTheWalkAndItsStopsOffTheMapAndShowsTheDirectWalk() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue)
        val vm = viewModel()
        planned(vm)
        val last = vm.state.value
        assertEquals(listOf("osm:statue"), last.stops.map { it.id })

        vm.onDetourChange(3)
        runCurrent()
        val replanning = vm.state.value
        assertTrue(replanning.replanning)
        // The numbers stay, for the faded summary; the stops leave at once; the direct walk shows, dashed.
        assertEquals(last.route, replanning.route)
        assertEquals(emptyList<String>(), replanning.stops.map { it.id })
        assertEquals(listOf(Here, There), replanning.baseline)
        assertEquals(last.routeRevision, replanning.routeRevision)

        advanceUntilIdle()
        assertFalse(vm.state.value.replanning)
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
        assertEquals(last.routeRevision + 1, vm.state.value.routeRevision)
    }

    @Test
    fun aReplanOfTheDirectWalkShowsItDashedToo() = runTest(dispatcher) {
        router.answer = ::walked
        val vm = viewModel()
        planned(vm)
        // Nothing to visit: the direct walk itself, solid, with no dashed line under it.
        assertTrue(vm.state.value.baseline.isEmpty())

        vm.onDetourChange(3)
        runCurrent()
        assertTrue(vm.state.value.replanning)
        assertEquals(listOf(Here, There), vm.state.value.baseline)
        advanceUntilIdle()
        assertTrue(vm.state.value.baseline.isEmpty())
    }

    @Test
    fun aFailedReplanLeavesTheDirectWalkDashedWithoutARouteOrStops() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue)
        val vm = viewModel()
        planned(vm)
        router.answer = { waypoints ->
            if (waypoints.size > 2) throw RoutingException(RoutingException.Reason.Unavailable, "offline")
            walked(waypoints)
        }
        vm.onDetourChange(3)
        advanceUntilIdle()
        val failed = vm.state.value
        assertEquals(RouteState.Failed(RouteFailure.Unavailable), failed.route)
        assertFalse(failed.replanning)
        assertTrue(failed.stops.isEmpty())
        assertEquals(listOf(Here, There), failed.baseline)
    }

    @Test
    fun aFailedWalkTriedAgainIsPlannedAgainWhileTheDirectWalkStaysDashed() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue)
        val vm = viewModel()
        planned(vm)
        // The router stops answering: the slider's walk fails, the direct walk stays, dashed.
        router.answer = { throw RoutingException(RoutingException.Reason.Unavailable, "offline") }
        vm.onDetourChange(3)
        advanceUntilIdle()
        assertEquals(RouteState.Failed(RouteFailure.Unavailable), vm.state.value.route)
        assertTrue(canRetry(vm.state.value))
        val revision = vm.state.value.routeRevision
        val direct = router.requests.count { it.size == 2 }

        // Tried again while it is still down: only the walk is planned again. There are no numbers
        // to keep: the summary says the walk is being planned, and the direct walk never leaves the map.
        places.findMillis = 1_000
        val seen = mutableListOf<PlanUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { seen += it } }
        vm.onRetry()
        runCurrent()
        assertEquals(listOf(Here, There), vm.state.value.baseline)
        assertEquals(RouteState.Planning, vm.state.value.route)
        advanceUntilIdle()
        assertEquals(RouteState.Failed(RouteFailure.Unavailable), vm.state.value.route)
        assertEquals("states without the direct walk", 0, seen.count { it.baseline != listOf(Here, There) })
        assertEquals("the direct walk asked for again", direct, router.requests.count { it.size == 2 })

        // Once the router answers, the walk comes, a new route.
        router.answer = ::walked
        places.findMillis = 0
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
        assertEquals(revision + 1, vm.state.value.routeRevision)
        assertEquals("the direct walk asked for again", direct, router.requests.count { it.size == 2 })
    }

    @Test
    fun theSliderMovedAfterAFailedWalkSaysAtOnceThatTheWalkIsPlanned() = runTest(dispatcher) {
        router.answer = { waypoints ->
            if (waypoints.size > 2) throw RoutingException(RoutingException.Reason.Unavailable, "offline")
            walked(waypoints)
        }
        places.places = listOf(statue)
        val vm = viewModel()
        planned(vm)
        assertEquals(RouteState.Failed(RouteFailure.Unavailable), vm.state.value.route)

        vm.onDetourChange(3)
        runCurrent()
        // As for a retry: the failure gives way while the walk is planned again, the direct walk stays.
        assertEquals(RouteState.Planning, vm.state.value.route)
        assertEquals(listOf(Here, There), vm.state.value.baseline)
        router.answer = ::walked
        advanceUntilIdle()
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
    }

    @Test
    fun aFailedDirectWalkTriedAgainIsPlannedFromTheStart() = runTest(dispatcher) {
        router.answer = { throw RoutingException(RoutingException.Reason.Unavailable, "offline") }
        places.places = listOf(statue)
        val vm = viewModel()
        planned(vm)
        assertEquals(RouteState.Failed(RouteFailure.Unavailable), vm.state.value.route)
        assertTrue(vm.state.value.baseline.isEmpty())
        assertTrue(canRetry(vm.state.value))

        router.answer = ::walked
        router.requests.clear()
        vm.onRetry()
        advanceUntilIdle()
        // The direct walk first, then the walk through the stops.
        assertEquals(listOf(listOf(Here, There)), router.requests.take(1).map { waypoints -> waypoints.map { it.position } })
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
    }

    @Test
    fun theSliderMovedAgainBeforeTheWalkCameKeepsTheMapClearUntilTheLastOneComes() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue)
        val vm = viewModel()
        planned(vm)
        val first = vm.state.value
        places.findMillis = 1_000
        vm.onDetourChange(3)
        advanceTimeBy(PlanViewModel.REPLAN_DEBOUNCE_MS + 500)
        // The places for 50 % are on their way when the slider moves on.
        vm.onDetourChange(4)
        runCurrent()
        val waiting = vm.state.value
        assertTrue(waiting.replanning)
        assertEquals(emptyList<String>(), waiting.stops.map { it.id })
        assertEquals(listOf(Here, There), waiting.baseline)
        assertEquals(first.routeRevision, waiting.routeRevision)

        advanceUntilIdle()
        // One route has come, the last one asked for.
        assertEquals(first.routeRevision + 1, vm.state.value.routeRevision)
        assertFalse(vm.state.value.replanning)
        assertEquals(4, vm.state.value.detourStop)
    }

    @Test
    fun aNewDestinationWhileReplanningNeverBringsTheLastWalkBack() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue)
        val vm = viewModel()
        planned(vm)
        val last = vm.state.value.route
        vm.onDetourChange(3)
        runCurrent()
        assertTrue(vm.state.value.replanning)

        // Every state, as a screen collecting them would get it: none may say the last walk is
        // there again, which the map would draw at once (its revision was drawn in before).
        val seen = mutableListOf<PlanUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { seen += it } }
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Zoo", LatLon(48.215, 16.36)))
        advanceUntilIdle()
        assertEquals("states with the last walk back on the map", 0, seen.count { it.route == last && !it.replanning })
        val ready = vm.state.value.route as RouteState.Ready
        assertEquals(LatLon(48.215, 16.36), ready.route.path.last())
    }

    // The stumbling stones on the route: drawn and opened like stops, never stops themselves.

    /** A stumbling stone at its own address, as Overpass reads one. */
    private fun stone(id: String, position: LatLon) = poi(id, Category.Historic, position, name = null).copy(group = "stolperstein|gasse|$id")

    /** On the direct walk, a quarter of the way: on every route of these tests. */
    private val stoneOnTheWay = stone("osm:stone-on", LatLon(48.2025, 16.3725))

    /** Among the places the walk is chosen from, a few hundred metres from it. */
    private val stoneOffTheWay = stone("osm:stone-off", LatLon(48.2025, 16.3775))

    /** Plans the walk to [There] with [compute] run by hand: the main thread and the worker by turns, until the walk is there. */
    private fun TestScope.plannedWith(vm: PlanViewModel, worker: TestCoroutineScheduler) {
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        untilWalkIsThere(vm, worker)
    }

    /** Runs the main thread and [worker] by turns until a walk is there and not being planned again, checked after each turn of the main thread. */
    private fun TestScope.untilWalkIsThere(vm: PlanViewModel, worker: TestCoroutineScheduler) {
        repeat(100) {
            advanceUntilIdle()
            if (vm.state.value.route is RouteState.Ready && !vm.state.value.replanning) return
            worker.advanceUntilIdle()
        }
        fail("no walk came")
    }

    @Test
    fun theStonesOnTheRouteAreFoundOffTheMainThreadJustAfterIt() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue, stoneOnTheWay, stoneOffTheWay)
        val worker = TestCoroutineScheduler()
        val vm = viewModel(compute = StandardTestDispatcher(worker, "worker"))
        plannedWith(vm, worker)
        // The walk is there; the main thread does not look for its stones, and does not wait for them.
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
        assertEquals(emptyList<String>(), vm.state.value.stones.map { it.id })

        worker.runCurrent()
        runCurrent()
        assertEquals(listOf("osm:stone-on"), vm.state.value.stones.map { it.id })
        // Never a stop, and the walk is the same.
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
        assertEquals(listOf("osm:statue"), vm.walk?.plan?.stops?.map { it.poi.id })
    }

    @Test
    fun theStonesLeaveWithTheirRouteAndComeBackOnlyWhenFoundForTheNext() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue, stoneOnTheWay)
        val worker = TestCoroutineScheduler()
        val vm = viewModel(compute = StandardTestDispatcher(worker, "worker"))
        plannedWith(vm, worker)
        worker.runCurrent()
        runCurrent()
        assertEquals(listOf("osm:stone-on"), vm.state.value.stones.map { it.id })

        vm.onDetourChange(3)
        runCurrent()
        // The walk leaves the map, and its stones with it, at once.
        assertTrue(vm.state.value.replanning)
        assertEquals(emptyList<String>(), vm.state.value.stones.map { it.id })
        // The next walk is there: the stones found for the last one are not its, until found for it.
        untilWalkIsThere(vm, worker)
        assertEquals(emptyList<String>(), vm.state.value.stones.map { it.id })
        worker.runCurrent()
        runCurrent()
        assertEquals(listOf("osm:stone-on"), vm.state.value.stones.map { it.id })
    }

    @Test
    fun theStonesAreLookedForOncePerRoute() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue, stoneOnTheWay)
        val vm = viewModel()
        planned(vm)
        val found = vm.state.value.stones
        assertEquals(listOf("osm:stone-on"), found.map { it.id })
        // The screen's state changes, the walk does not: the same stones, not looked for again.
        location.fixes.emit(Fix(LatLon(48.2001, 16.3701), bearing = null, accuracyMeters = 8f))
        vm.onMapMoved(There, 15.0)
        advanceUntilIdle()
        assertTrue(vm.state.value.position != null)
        assertSame(found, vm.state.value.stones)
    }

    @Test
    fun aNewWalkOnTheSamePathHasNoStonesUntilTheyAreFoundForIt() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(stoneOnTheWay)
        val worker = TestCoroutineScheduler()
        val vm = viewModel(compute = StandardTestDispatcher(worker, "worker"))
        vm.onDetourChange(0)
        plannedWith(vm, worker)
        worker.runCurrent()
        runCurrent()
        val first = vm.state.value
        assertEquals(listOf("osm:stone-on"), first.stones.map { it.id })

        // The stones' category is switched off: the direct walk is planned again, on the very same path.
        hidden.value = setOf(Category.Historic)
        untilWalkIsThere(vm, worker)
        val next = vm.state.value
        assertSame((first.route as RouteState.Ready).route.path, (next.route as RouteState.Ready).route.path)
        assertEquals(first.routeRevision + 1, next.routeRevision)
        // The stones found for the last walk are not this one's.
        assertEquals(emptyList<String>(), next.stones.map { it.id })
        worker.runCurrent()
        runCurrent()
        assertEquals(emptyList<String>(), vm.state.value.stones.map { it.id })
    }

    @Test
    fun theStonesStayWhileTheScreenIsAwayAndAreNotLookedForAgainWhenItIsBack() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue, stoneOnTheWay)
        val worker = TestCoroutineScheduler()
        val vm = PlanViewModel(geocoder, router, location, places, visits, hiddenCategories = hidden, language = { "de" }, compute = StandardTestDispatcher(worker, "worker"), elapsedRealtime = { now })
        // The screen collects the state, as viewModel() does, in a job of its own: it stops when the screen goes.
        val screen = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        runCurrent()
        plannedWith(vm, worker)
        worker.advanceUntilIdle()
        runCurrent()
        val found = vm.state.value.stones
        assertEquals(listOf("osm:stone-on"), found.map { it.id })

        // The settings are open, or the app is in the background, for longer than the state is kept up.
        screen.cancel()
        advanceTimeBy(PlanViewModel.STOP_TIMEOUT_MS + 1_000)
        val seen = mutableListOf<List<String>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { seen += it.stones.map { stone -> stone.id } } }
        runCurrent()
        worker.advanceUntilIdle()
        runCurrent()
        // Back: the same stones all along, not looked for again.
        assertEquals(listOf(listOf("osm:stone-on")), seen.distinct())
        assertSame(found, vm.state.value.stones)
    }

    @Test
    fun aStoneOnTheRouteOpensItsSheet() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue, stoneOnTheWay)
        val vm = viewModel()
        planned(vm)
        vm.onStopClick("osm:stone-on")
        runCurrent()
        assertEquals("osm:stone-on", vm.state.value.selected?.id)
        advanceUntilIdle()
        assertEquals(listOf("osm:stone-on"), places.details.map { it.first })
        // A place that is neither a stop nor a stone on the route opens nothing.
        vm.onStopDismiss()
        vm.onStopClick("osm:stone-off")
        runCurrent()
        assertNull(vm.state.value.selected)
    }

    @Test
    fun anUnreachableRouterWhileWanderingCanBeRetried() = runTest(dispatcher) {
        places.places = listOf(poi("osm:statue", Category.Art, LatLon(48.205, 16.375)))
        router.answer = { waypoints ->
            if (waypoints.size > 2) throw RoutingException(RoutingException.Reason.Unavailable, "offline")
            walked(waypoints)
        }
        val vm = viewModel()
        planned(vm)
        assertEquals(RouteState.Failed(RouteFailure.Unavailable), vm.state.value.route)
        assertTrue(vm.state.value.stops.isEmpty())

        router.answer = ::walked
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
    }

    @Test
    fun aNewPlanForgetsTheStopsAndAFailedLookupKeepsTheRoute() = runTest(dispatcher) {
        places.places = listOf(poi("osm:statue", Category.Art, LatLon(48.205, 16.375)))
        val vm = viewModel()
        planned(vm)
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
        vm.onStopClick("osm:statue")
        vm.onNewPlan()
        runCurrent()
        assertTrue(vm.state.value.stops.isEmpty())
        assertTrue(vm.state.value.baseline.isEmpty())
        assertNull(vm.state.value.selected)

        places.failure = IOException("offline")
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        // The direct walk without stops.
        val ready = vm.state.value.route as RouteState.Ready
        assertEquals(listOf(Here, There), ready.route.path)
        assertTrue(vm.state.value.stops.isEmpty())
    }

    @Test
    fun aLookupThatFailsInAnyWayKeepsTheDirectWalk() = runTest(dispatcher) {
        for (failure in listOf(IllegalStateException("unexpected"), IllegalArgumentException("not json"))) {
            places.failure = failure
            val vm = viewModel()
            planned(vm)
            // The same state as for an IOException: the direct walk without stops.
            val ready = vm.state.value.route as RouteState.Ready
            assertEquals(failure.toString(), listOf(Here, There), ready.route.path)
            assertTrue(vm.state.value.stops.isEmpty())
        }
    }

    @Test
    fun theSheetSaysItsDetailsAreLoadingUntilTheLookupEnds() = runTest(dispatcher) {
        places.places = listOf(poi("osm:statue", Category.Art, LatLon(48.205, 16.375), name = "Statue"))
        places.detailsMillis = 1_000
        val vm = viewModel()
        planned(vm)

        vm.onStopClick("osm:statue")
        runCurrent()
        assertTrue(vm.state.value.selectedLoading)
        advanceUntilIdle()
        assertFalse(vm.state.value.selectedLoading)

        // A failed lookup ends it too.
        places.detailsFailure = IllegalStateException("unexpected")
        vm.onStopClick("osm:statue")
        runCurrent()
        assertTrue(vm.state.value.selectedLoading)
        advanceUntilIdle()
        assertFalse(vm.state.value.selectedLoading)
        places.detailsFailure = null

        // So does closing the sheet.
        vm.onStopClick("osm:statue")
        runCurrent()
        vm.onStopDismiss()
        runCurrent()
        assertFalse(vm.state.value.selectedLoading)

        // Tapped again while loading: the lookup it replaced does not end the new one's loading.
        vm.onStopClick("osm:statue")
        advanceTimeBy(500)
        vm.onStopClick("osm:statue")
        advanceTimeBy(600)
        runCurrent()
        assertTrue(vm.state.value.selectedLoading)
        advanceUntilIdle()
        assertFalse(vm.state.value.selectedLoading)
        assertEquals("More about Statue.", vm.state.value.selected?.text?.value)
    }

    @Test
    fun aStopTappedAgainWhileLoadingKeepsLoadingOnAnImmediateMainDispatcher() = runTest(dispatcher) {
        // viewModelScope runs on Dispatchers.Main.immediate: a lookup that is cancelled there can
        // end inside cancel(), before the new one has started. An unconfined dispatcher does the same.
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        places.places = listOf(poi("osm:statue", Category.Art, LatLon(48.205, 16.375), name = "Statue"))
        places.detailsMillis = 1_000
        val vm = viewModel()
        planned(vm)

        vm.onStopClick("osm:statue")
        advanceTimeBy(500)
        vm.onStopClick("osm:statue")
        runCurrent()
        assertTrue(vm.state.value.selectedLoading)
        advanceUntilIdle()
        assertFalse(vm.state.value.selectedLoading)
        assertEquals("More about Statue.", vm.state.value.selected?.text?.value)
    }

    @Test
    fun detailsThatFailInAnyWayLeaveTheSheetAsItIs() = runTest(dispatcher) {
        places.places = listOf(poi("osm:statue", Category.Art, LatLon(48.205, 16.375), name = "Statue"))
        places.detailsFailure = IllegalStateException("unexpected")
        val vm = viewModel()
        planned(vm)
        vm.onStopClick("osm:statue")
        advanceUntilIdle()
        assertEquals("osm:statue", vm.state.value.selected?.id)
        assertNull(vm.state.value.selected?.text)

        // Planning on goes on: no crash, the plan is still there.
        assertTrue(vm.state.value.route is RouteState.Ready)
    }

    @Test
    fun aReadyPlanIsTheWalkTheStartButtonSetsOffOn() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(
            poi("osm:statue", Category.Art, LatLon(48.205, 16.375), name = "Statue"),
            // Near the direct walk, outside the corridor of a 30 % detour.
            poi("osm:far", Category.Curiosity, LatLon(48.2, 16.38), name = "Far"),
        )
        val vm = viewModel()
        assertNull(vm.walk)
        planned(vm)

        val walk = vm.walk ?: throw AssertionError("no walk to start")
        val ready = vm.state.value.route as RouteState.Ready
        assertEquals(ready.route, walk.plan.route)
        assertEquals(There, walk.end)
        assertEquals(0.3, walk.detour, 1e-9)
        assertEquals(listOf("osm:statue"), walk.plan.stops.map { it.poi.id })
        // What re-routing on the way needs, the scores; and for the eye, the places around the
        // walk, the one the detour cannot reach too.
        assertTrue(walk.score(walk.plan.stops.single().poi) > 0.0)
        assertEquals(setOf("osm:statue", "osm:far"), walk.others.map { it.id }.toSet())
        assertEquals(listOf("de", "en"), walk.languages)

        vm.onNewPlan()
        assertNull(vm.walk)
    }

    @Test
    fun aCategorySwitchedOffIsLeftOutAndTheWalkIsPlannedAgain() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(
            poi("osm:statue", Category.Art, LatLon(48.205, 16.375), name = "Statue"),
            poi("osm:far", Category.Curiosity, LatLon(48.2, 16.38), name = "Far"),
        )
        val vm = viewModel()
        planned(vm)
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
        // Finding the places takes a moment this time, to see the walk while it is planned.
        places.findMillis = 1_000

        hidden.value = setOf(Category.Art)
        runCurrent()
        // The old walk stays on the map, but cannot be started, until the new one is there.
        assertTrue(vm.state.value.replanning)
        advanceUntilIdle()
        assertFalse(vm.state.value.replanning)
        // Nothing left worth the detour: the direct walk, which needs no new route.
        assertTrue(vm.state.value.stops.isEmpty())
        val walk = vm.walk ?: throw AssertionError("no walk to start")
        assertEquals(setOf("osm:far"), walk.others.map { it.id }.toSet())

        hidden.value = emptySet()
        advanceUntilIdle()
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
    }

    /** A park that closes at nine at night, a statue in it, and a fountain outside. */
    private fun parkAndStatue(hours: String = "Mo-Su 06:00-21:00") = listOf(
        poi("osm:garden", Category.Park, LatLon(48.2055, 16.3745), name = "Garden").copy(
            park = ParkArea(
                listOf(Polyline.encode(listOf(LatLon(48.2051, 16.3739), LatLon(48.2051, 16.3751), LatLon(48.2059, 16.3751), LatLon(48.2059, 16.3739), LatLon(48.2051, 16.3739)))),
                hours,
            ),
        ),
        poi("osm:statue", Category.Art, LatLon(48.2058, 16.3749), name = "Statue"),
        poi("osm:fountain", Category.Fountain, LatLon(48.2045, 16.3755), name = "Fountain"),
    )

    @Test
    fun aWalkGoesIntoAParkWhileItIsOpen() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = parkAndStatue()
        val vm = viewModel()
        planned(vm)
        val stops = vm.state.value.stops.map { it.id }
        assertTrue("$stops", "osm:garden" in stops && "osm:statue" in stops)
    }

    @Test
    fun aWalkKeepsOutOfAParkThatClosesBeforeItEnds() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = parkAndStatue()
        // A quarter to nine: the direct walk takes 22 minutes, and the 30 % detour 29, so the
        // walk could still be under way when the gates close.
        clock = at(LocalDateTime.of(2026, 12, 7, 20, 45))
        val vm = viewModel()
        planned(vm)
        assertEquals(listOf("osm:fountain"), vm.state.value.stops.map { it.id })
        // Nor are they shown as places the walk leaves out.
        assertEquals(setOf("osm:fountain"), vm.walk?.others.orEmpty().map { it.id }.toSet())
    }

    /**
     * The time at the stops counts too: from twenty past eight the walk takes 29 minutes and is
     * over before nine, but not with a stop or two on the way.
     */
    @Test
    fun aWalkKeepsOutOfAParkThatClosesWhileItsWalkerIsAtTheStops() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = parkAndStatue()
        clock = at(LocalDateTime.of(2026, 12, 7, 20, 20))
        val vm = viewModel()
        planned(vm)
        assertEquals(listOf("osm:fountain"), vm.state.value.stops.map { it.id })
    }

    /** The hours are read on the clocks of the city the walk is in: a phone on UTC shows 19:45 when it is 20:45 there. */
    @Test
    fun aParksHoursAreReadOnTheClocksOfItsCity() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = parkAndStatue()
        clock = at(LocalDateTime.of(2026, 12, 7, 19, 45))
        val vm = viewModel()
        planned(vm)
        // Without a city pack, the phone's clock: open until the walk and its stops are over.
        assertTrue(vm.state.value.stops.map { it.id }.toString(), "osm:garden" in vm.state.value.stops.map { it.id })

        places.packs = listOf(CityPacks.parsePack(TEST_PACK))
        val inTheCity = viewModel()
        planned(inTheCity)
        assertEquals(listOf("osm:fountain"), inTheCity.state.value.stops.map { it.id })
    }

    /** On the night the clocks go forward, 45 minutes from 01:50 end at 03:35, after a park open until three has closed. */
    @Test
    fun theWalkOfTheNightTheClocksGoForwardEndsAnHourLaterOnThem() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = parkAndStatue("Mo-Su 06:00-03:00")
        places.packs = listOf(CityPacks.parsePack(TEST_PACK))
        // 01:50 in the city.
        clock = at(LocalDateTime.of(2027, 3, 28, 0, 50))
        val vm = viewModel()
        planned(vm)
        assertEquals(listOf("osm:fountain"), vm.state.value.stops.map { it.id })
    }

    /** A park across the direct walk from [Here] to [There], 107 m of it, closed from nine at night. */
    private fun crossedPark() = poi("osm:crossed", Category.Park, LatLon(48.2051, 16.3749), name = "Crossed").copy(
        park = ParkArea(
            listOf(Polyline.encode(listOf(LatLon(48.2046, 16.3744), LatLon(48.2046, 16.3754), LatLon(48.2056, 16.3754), LatLon(48.2056, 16.3744), LatLon(48.2046, 16.3744)))),
            "Mo-Su 06:00-21:00",
        ),
    )

    /**
     * At night the direct walk keeps out of a closed park across it: the router is asked once
     * more, and once only, whatever the slider does, and the walk handed on keeps the park's
     * ground for a walk planned again on the way.
     */
    @Test
    fun atNightTheDirectWalkGoesAroundAClosedPark() = runTest(dispatcher) {
        router.answer = ::walked
        val around = route(listOf(Here, LatLon(48.205, 16.372), There), seconds = 1_400.0, meters = 1_750.0)
        router.around = { _, _ -> around }
        val park = crossedPark()
        places.places = listOf(park)
        clock = at(LocalDateTime.of(2026, 12, 7, 22, 0))
        val vm = viewModel()
        planned(vm)

        assertEquals(listOf(listOf(Here, There), listOf(Here, There)), router.requests.map { r -> r.map { it.position } })
        assertEquals(listOf(emptyList(), park.park!!.rings), router.avoided)
        val ready = vm.state.value.route as RouteState.Ready
        assertEquals(around.path, ready.route.path)
        assertEquals(1_400.0, ready.baselineSeconds, 0.0)
        assertEquals(listOf(park.park), vm.walk?.closed)

        vm.onDetourChange(4)
        advanceUntilIdle()
        vm.onDetourChange(0)
        advanceUntilIdle()
        assertEquals(1, router.avoided.count { it.isNotEmpty() })
        assertEquals(around.path, (vm.state.value.route as RouteState.Ready).route.path)
    }

    /** By day the park is open: nothing more is asked. Where the router finds no way around, the direct walk stays, asked for once. */
    @Test
    fun byDayOrWithoutAWayAroundTheDirectWalkStays() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(crossedPark())
        planned(viewModel())
        assertTrue(router.avoided.all { it.isEmpty() })

        router.requests.clear()
        router.avoided.clear()
        router.around = { _, _ -> throw RoutingException(RoutingException.Reason.NoRoute, "no way around") }
        clock = at(LocalDateTime.of(2026, 12, 7, 22, 0))
        val vm = viewModel()
        planned(vm)
        assertEquals(listOf(Here, There), (vm.state.value.route as RouteState.Ready).route.path)
        vm.onDetourChange(4)
        advanceUntilIdle()
        assertEquals(1, router.avoided.count { it.isNotEmpty() })
    }

    /** The way around [crossedPark] for the direct walk: west of the park, by a bend. */
    private val aroundThePark = route(listOf(Here, LatLon(48.205, 16.372), There), seconds = 1_400.0, meters = 1_750.0)

    /**
     * A way around a closed park asked for while the router is out of reach is no answer: the
     * walk keeps to the direct walk this once, and does not fail for it, and the next plan asks
     * again.
     */
    @Test
    fun aWayAroundAskedForWhileTheRouterIsOutOfReachIsAskedForAgain() = runTest(dispatcher) {
        router.answer = ::walked
        var reachable = false
        router.around = { _, _ -> if (reachable) aroundThePark else throw RoutingException(RoutingException.Reason.Unavailable, "offline") }
        places.places = listOf(crossedPark())
        clock = at(LocalDateTime.of(2026, 12, 7, 22, 0))
        val vm = viewModel()
        vm.onDetourChange(0)
        planned(vm)
        val through = vm.state.value.route as RouteState.Ready
        assertEquals(listOf(Here, There), through.route.path)
        assertNull(through.note)

        reachable = true
        vm.onDetourChange(1)
        advanceUntilIdle()
        assertEquals(aroundThePark.path, (vm.state.value.route as RouteState.Ready).route.path)
        assertEquals(2, router.avoided.count { it.isNotEmpty() })
    }

    /**
     * The router's answer on a way around is kept for the plan, also where it found none; a
     * retry asks everything again, that answer too.
     */
    @Test
    fun aRetryAsksForTheWayAroundAClosedParkAgain() = runTest(dispatcher) {
        router.answer = ::walked
        var found = false
        router.around = { _, _ -> if (found) aroundThePark else throw RoutingException(RoutingException.Reason.NoRoute, "no way around") }
        places.places = listOf(crossedPark())
        places.failedSources = listOf("wikipedia")
        clock = at(LocalDateTime.of(2026, 12, 7, 22, 0))
        val vm = viewModel()
        planned(vm)
        val first = vm.state.value.route as RouteState.Ready
        assertEquals(RouteNote.PlacesFailed, first.note)
        assertEquals(listOf(Here, There), first.route.path)
        vm.onDetourChange(3)
        advanceUntilIdle()
        assertEquals(1, router.avoided.count { it.isNotEmpty() })

        places.failedSources = emptyList()
        found = true
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(2, router.avoided.count { it.isNotEmpty() })
        assertEquals(aroundThePark.path, (vm.state.value.route as RouteState.Ready).route.path)
    }

    /**
     * While a walk is planned again, the map shows, dashed, the direct walk the last one was
     * planned on: at night the way around a closed park, as before and after, not the walk
     * through the park.
     */
    @Test
    fun whilePlannedAgainTheWayAroundAClosedParkStaysDashed() = runTest(dispatcher) {
        router.answer = ::walked
        router.around = { _, _ -> aroundThePark }
        // South-east of the park: the walk through it does not cross the park.
        val fountain = poi("osm:fountain", Category.Fountain, LatLon(48.203, 16.378), name = "Fountain")
        places.places = listOf(crossedPark(), fountain)
        clock = at(LocalDateTime.of(2026, 12, 7, 22, 0))
        val vm = viewModel()
        planned(vm)
        assertEquals(listOf("osm:fountain"), vm.state.value.stops.map { it.id })
        assertEquals(aroundThePark.path, vm.state.value.baseline)

        vm.onDetourChange(3)
        runCurrent()
        assertTrue(vm.state.value.replanning)
        assertEquals(aroundThePark.path, vm.state.value.baseline)
        advanceUntilIdle()
        assertFalse(vm.state.value.replanning)
        assertEquals(aroundThePark.path, vm.state.value.baseline)
    }

    /**
     * Planned again for no detour at night, the walk is the way around a closed park, and so is
     * the dashed line shown meanwhile: the map keeps it until the pen has drawn over it.
     */
    @Test
    fun plannedAgainForNoDetourTheDashedLineIsTheWalkThatComes() = runTest(dispatcher) {
        router.answer = ::walked
        router.around = { _, _ -> aroundThePark }
        places.places = listOf(crossedPark())
        clock = at(LocalDateTime.of(2026, 12, 7, 22, 0))
        val vm = viewModel()
        planned(vm)
        assertEquals(aroundThePark.path, (vm.state.value.route as RouteState.Ready).route.path)

        vm.onDetourChange(0)
        runCurrent()
        assertTrue(vm.state.value.replanning)
        val dashed = vm.state.value.baseline
        advanceUntilIdle()
        assertEquals(aroundThePark.path, (vm.state.value.route as RouteState.Ready).route.path)
        assertEquals(aroundThePark.path, dashed)
    }

    /**
     * A stumbling stone on the ground of a closed park is no candidate, as nothing there is, but
     * where the router finds no way around and the walk still runs through the park, it is drawn
     * where the walk passes it, and the walk handed on has it.
     */
    @Test
    fun aStoneOnAClosedParksGroundIsDrawnWhereTheWalkStillCrossesIt() = runTest(dispatcher) {
        router.answer = ::walked
        router.around = { _, _ -> throw RoutingException(RoutingException.Reason.NoRoute, "no way around") }
        val stone = poi("osm:stone-in-park", Category.Historic, LatLon(48.2051, 16.3751), name = null).copy(group = "stolperstein|gasse|1")
        places.places = listOf(crossedPark(), stone)
        clock = at(LocalDateTime.of(2026, 12, 7, 22, 0))
        val vm = viewModel()
        vm.onDetourChange(0)
        planned(vm)
        assertEquals(listOf(Here, There), (vm.state.value.route as RouteState.Ready).route.path)
        assertEquals(listOf("osm:stone-in-park"), vm.state.value.stones.map { it.id })
        assertEquals(listOf("osm:stone-in-park"), vm.walk?.others.orEmpty().map { it.id })
    }

    /** With parks switched off, a park that counts as something else is a place like any other: no walk goes into it for being a park. */
    @Test
    fun withParksSwitchedOffAHistoricParkIsVisitedWhereItsPlaceIs() = runTest(dispatcher) {
        router.answer = ::walked
        // An L whose bounding box's middle, the place Overpass gives, lies outside it.
        val l = listOf(LatLon(48.205, 16.374), LatLon(48.205, 16.376), LatLon(48.2056, 16.376), LatLon(48.2056, 16.3748), LatLon(48.2068, 16.3748), LatLon(48.2068, 16.374), LatLon(48.205, 16.374))
        val castle = poi("osm:castle-park", Category.Historic, LatLon(48.2059, 16.375), name = "Castle park").copy(park = ParkArea(listOf(Polyline.encode(l))))
        places.places = listOf(castle)
        val vm = viewModel()
        planned(vm)
        assertNotEquals(castle.position, vm.state.value.stops.single().position)

        hidden.value = setOf(Category.Park)
        advanceUntilIdle()
        assertEquals(castle.position, vm.state.value.stops.single().position)
    }

    @Test
    fun treesSwitchedOffMakeNoTreeLinedStretches() = runTest(dispatcher) {
        router.answer = ::walked
        hidden.value = setOf(Category.Tree)
        // The row of trees that makes a stop when trees are on (treeLinedStreetsAreStops…).
        places.trees = List(16) { i -> TreePoint("city-trees:$i", LatLon(48.2045 + i * 0.00009, 16.3755), "Tilia cordata") }
        val vm = viewModel()
        planned(vm)
        assertTrue(vm.state.value.stops.isEmpty())
        assertTrue(vm.walk?.others.orEmpty().isEmpty())
    }

    @Test
    fun afterArrivingANewPlanBegins() = runTest(dispatcher) {
        val vm = viewModel()
        planned(vm)
        vm.onWalkEnded(arrived = true)
        runCurrent()
        assertNull(vm.state.value.destination)
        assertEquals(RouteState.Idle, vm.state.value.route)
        assertNull(vm.walk)
    }

    @Test
    fun aWalkEndedOnTheWayIsPlannedAgainFromWhereTheWalkerIs() = runTest(dispatcher) {
        val vm = viewModel()
        planned(vm)
        val further = LatLon(48.203, 16.372)
        location.current = Fix(further, bearing = null, accuracyMeters = 10f)
        router.requests.clear()

        vm.onWalkEnded(arrived = false)
        advanceUntilIdle()
        assertEquals(listOf(further, There), router.requests.first().map { it.position })
        assertEquals("Fairground", vm.state.value.destinationQuery)
        assertNotNull(vm.walk)
    }

    @Test
    fun theSearchKeyIgnoresSuggestionsForAnOlderQuery() = runTest(dispatcher) {
        geocoder.places = { query -> listOf(place(if (query == "Kar") "Karlsruhe" else "Karlsplatz")) }
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        vm.onQueryChange(PlanField.Destination, "Kar")
        advanceUntilIdle()
        assertEquals(listOf("Karlsruhe"), vm.state.value.suggestions.map { it.name })

        vm.onQueryChange(PlanField.Destination, "Karlsplatz")
        advanceTimeBy(100) // Within the pause: the list is still the old one.
        vm.onSubmit(PlanField.Destination)
        advanceUntilIdle()
        assertEquals("Karlsplatz", vm.state.value.destination?.name)
        assertEquals(listOf("Kar", "Karlsplatz"), geocoder.requests.map { it.query })
    }

    @Test
    fun theSearchKeyTakesTheFirstOfCurrentSuggestions() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        vm.onQueryChange(PlanField.Destination, "Karlsplatz")
        advanceUntilIdle()
        vm.onSubmit(PlanField.Destination)
        advanceUntilIdle()
        assertEquals("Karlsplatz", vm.state.value.destination?.name)
        assertEquals(1, geocoder.requests.size)
    }

    @Test
    fun afterArrivingTheNextWalkStartsWhereTheWalkerIs() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.fixes.emit(Fix(Here, bearing = null, accuracyMeters = 10f))
        runCurrent()
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        assertEquals(Here, router.requests.first().first().position)

        vm.onWalkEnded(arrived = true)
        runCurrent()
        val elsewhere = LatLon(48.3, 16.5)
        location.current = Fix(elsewhere, bearing = null, accuracyMeters = 10f)
        router.requests.clear()
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        assertEquals(elsewhere, router.requests.first().first().position)
    }

    @Test
    fun editingWithoutANewPickRestoresTheFieldsPlace() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onShowStartField()
        vm.onPlacePicked(place("Station", Here))
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        for ((field, name) in listOf(PlanField.Destination to "Fairground", PlanField.Start to "Station")) {
            for (typed in listOf("Stephan", "")) {
                val revision = vm.state.value.queryRevision
                vm.onEditingChange(field)
                vm.onQueryChange(field, typed)
                vm.onEditingChange(null)
                runCurrent()
                val state = vm.state.value
                assertEquals(name, state.query(field))
                assertEquals(revision + 1, state.queryRevision)
                assertTrue(state.route is RouteState.Ready)
            }
        }
    }

    @Test
    fun aSearchKeyResultDoesNotLandInTheFieldOpenedMeanwhile() = runTest(dispatcher) {
        geocoder.places = { query -> listOf(place(if (query == "Kar") "Karlsruhe" else "Karlsplatz")) }
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        vm.onQueryChange(PlanField.Destination, "Kar")
        advanceUntilIdle()
        vm.onQueryChange(PlanField.Destination, "Karlsplatz")
        geocoder.millis = 1_000
        vm.onSubmit(PlanField.Destination) // Stale suggestions: a search starts.
        runCurrent()
        vm.onShowStartField()
        advanceUntilIdle()
        val state = vm.state.value
        assertNull(state.start)
        assertNull(state.destination)
        assertEquals(PlanField.Start, state.editing)
        assertTrue(router.requests.isEmpty())
    }

    @Test
    fun anEditedDestinationIsRestoredWhenAStartIsPicked() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        vm.onEditingChange(PlanField.Destination)
        vm.onQueryChange(PlanField.Destination, "Stephan")
        vm.onShowStartField()
        vm.onPlacePicked(place("Station", Here))
        advanceUntilIdle()
        assertEquals("Fairground", vm.state.value.destinationQuery)
        assertEquals(There, router.requests.last().last().position)
    }

    @Test
    fun aStartThatWasNeverPickedIsEmptyOnceEditingEnds() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onShowStartField()
        vm.onQueryChange(PlanField.Start, "Westbahnhof")
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals("", state.startQuery)
        assertTrue(state.startFieldShown)
        assertEquals(Here, router.requests.first().first().position)
    }

    @Test
    fun movingBetweenTheFieldsKeepsWhatIsTyped() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onShowStartField()
        vm.onPlacePicked(place("Station", Here))
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        vm.onEditingChange(PlanField.Start)
        vm.onQueryChange(PlanField.Start, "Westb")
        vm.onEditingChange(PlanField.Destination)
        vm.onQueryChange(PlanField.Destination, "Pra")
        vm.onEditingChange(PlanField.Start)
        runCurrent()
        assertEquals("Westb", vm.state.value.startQuery)
        assertEquals("Pra", vm.state.value.destinationQuery)
        vm.onEditingChange(null)
        runCurrent()
        assertEquals("Station", vm.state.value.startQuery)
        assertEquals("Fairground", vm.state.value.destinationQuery)
    }

    @Test
    fun aRouterThatFailsInAnyWayIsUnavailable() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onShowStartField()
        vm.onPlacePicked(place("Station", Here))
        router.answer = { throw IllegalStateException("unexpected") }
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        assertEquals(RouteState.Failed(RouteFailure.Unavailable), vm.state.value.route)

        // The direct walk is there, the wander walk's router call fails.
        router.answer = { waypoints -> if (waypoints.size > 2) throw IllegalStateException("unexpected") else route(waypoints.map { it.position }) }
        places.places = listOf(poi("osm:statue", Category.Art, LatLon(48.205, 16.375)))
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(RouteState.Failed(RouteFailure.Unavailable), vm.state.value.route)
        assertNull(vm.walk)
    }

    @Test
    fun aFieldWithoutAPickedPlaceKeepsItsText() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        vm.onQueryChange(PlanField.Destination, "Stephan")
        vm.onEditingChange(null)
        runCurrent()
        assertEquals("Stephan", vm.state.value.destinationQuery)
        assertEquals(0, vm.state.value.queryRevision)
    }

    @Test
    fun visitsThatCannotBeReadCountAsNoVisits() = runTest(dispatcher) {
        places.places = listOf(poi("osm:statue", Category.Art, LatLon(48.205, 16.375)))
        visits.failure = IllegalStateException("database or disk is full")
        val vm = viewModel()
        planned(vm)
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
    }

    @Test
    fun aFailedSecondLookupKeepsTheFirst() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(poi("osm:statue", Category.Art, LatLon(48.205, 16.375)))
        places.packs = listOf(CityPacks.parsePack(TEST_PACK.replace("\"timezone\"", "\"circuity\": 1.1, \"timezone\"")))
        places.failureFromFind = 2
        val vm = viewModel()
        planned(vm)
        assertEquals(2, places.finds.size)
        assertTrue(vm.state.value.route is RouteState.Ready)
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
    }

    // A plan without stops says why.

    /** The statue of the walks of these tests: on the direct walk, so it is a stop at any detour. */
    private val statue = poi("osm:statue", Category.Art, LatLon(48.205, 16.375))

    private fun TestScope.ready(vm: PlanViewModel) = vm.state.value.route as RouteState.Ready

    @Test
    fun placesThatCouldNotBeLoadedLeaveTheDirectWalkWithANoteAndANewTryPlansTheDetourAgain() = runTest(dispatcher) {
        router.answer = ::walked
        places.failure = IOException("offline")
        val vm = viewModel()
        planned(vm)
        assertEquals(RouteNote.PlacesFailed, ready(vm).note)
        assertTrue(vm.state.value.stops.isEmpty())
        // The direct walk can be walked.
        assertNotNull(vm.walk)

        places.failure = null
        places.places = listOf(statue)
        val directRoutes = router.requests.count { it.size == 2 }
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
        assertNull(ready(vm).note)
        // The baseline is not asked for again.
        assertEquals(directRoutes, router.requests.count { it.size == 2 })
    }

    @Test
    fun aSourceThatCouldNotBeAskedIsNoPlacesLoadedUnlessThereAreStops() = runTest(dispatcher) {
        router.answer = ::walked
        places.failedSources = listOf("osm")
        val vm = viewModel()
        planned(vm)
        assertEquals(RouteNote.PlacesFailed, ready(vm).note)

        // What the others had is enough for a walk: no note.
        places.places = listOf(statue)
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
        assertNull(ready(vm).note)
    }

    @Test
    fun aDetourWithNothingWorthItSaysSoButADirectWalkDoesNot() = runTest(dispatcher) {
        router.answer = ::walked
        val vm = viewModel()
        planned(vm)
        assertEquals(RouteNote.NoPlaces, ready(vm).note)

        // At 0 % direct is what was asked, whether the places came or not.
        vm.onDetourChange(0)
        advanceUntilIdle()
        assertNull(ready(vm).note)
        places.failure = IOException("offline")
        vm.onNewPlan()
        planned(vm)
        assertNull(ready(vm).note)
    }

    @Test
    fun aWalkTooLongForTheSearchIsPlannedDirectWithoutSearching() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue)
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Faraway", LatLon(49.2, 16.37)))
        advanceUntilIdle()

        assertTrue(places.finds.isEmpty())
        assertEquals(RouteNote.TooLong, ready(vm).note)
        assertTrue(vm.state.value.stops.isEmpty())
        assertNotNull(vm.walk)

        // At 0 % there is no note, and the places are not searched either.
        vm.onDetourChange(0)
        advanceUntilIdle()
        assertTrue(places.finds.isEmpty())
        assertNull(ready(vm).note)
    }

    @Test
    fun aWalkJustWithinTheCapIsSearched() = runTest(dispatcher) {
        router.answer = ::walked
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Across town", LatLon(Here.lat + 0.08, Here.lon)))
        advanceUntilIdle()
        assertEquals(1, places.finds.size)
        assertTrue(SearchCells.count(places.finds.single().box) <= SearchCells.MAX)
    }

    @Test
    fun theWiderSecondSearchIsSkippedOverTheCapAndTheFirstResultStays() = runTest(dispatcher) {
        router.answer = ::walked
        val circuity = 1.1
        // The distance north where the first box is within the cap and the wider one is not.
        fun cells(north: Double, circuity: Double): Long {
            val end = LatLon(Here.lat + north, Here.lon)
            val path = walked(listOf(Waypoint(Here), Waypoint(end)))
            val budget = path.lengthMeters * (1 + 0.3)
            val box = Corridor.forBudget(Here, end, budget, circuity).bounds() union path.path.boundsWidenedBy(WanderPlanner.ON_THE_WAY_METERS)!!
            return SearchCells.count(box)
        }
        val north = generateSequence(0.05) { it + 0.005 }.takeWhile { it < 1.0 }
            .first { cells(it, Corridor.CIRCUITY) <= SearchCells.MAX && cells(it, circuity) > SearchCells.MAX }
        places.packs = listOf(CityPacks.parsePack(TEST_PACK.replace("\"timezone\"", "\"circuity\": $circuity, \"timezone\"")))
        val middle = LatLon(Here.lat + north / 2, Here.lon)
        places.places = listOf(poi("osm:middle", Category.Art, middle))
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Far north", LatLon(Here.lat + north, Here.lon)))
        advanceUntilIdle()

        assertEquals(1, places.finds.size)
        assertTrue(SearchCells.count(places.finds.single().box) <= SearchCells.MAX)
        assertEquals(listOf("osm:middle"), vm.state.value.stops.map { it.id })
    }

    @Test
    fun theStopsAreChosenOnTheComputeDispatcherNotOnMain() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue)
        val compute = StandardTestDispatcher(testScheduler)
        val vm = viewModel(compute = compute)
        planned(vm)
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
        // The direct walk is asked for from Main; the walk through the stops from the compute dispatcher.
        val (direct, wander) = router.requests.indices.partition { router.requests[it].size == 2 }
        assertTrue(direct.all { router.dispatchers[it] !== compute })
        assertTrue(wander.isNotEmpty() && wander.all { router.dispatchers[it] === compute })
    }

    // The same spot.

    @Test
    fun startAndDestinationAtTheSameSpotAreAlreadyThere() = runTest(dispatcher) {
        router.answer = { waypoints -> route(waypoints.map { it.position }, meters = RouteTracker.ARRIVAL_METERS) }
        val vm = viewModel()
        planned(vm)
        assertEquals(RouteState.Failed(RouteFailure.AlreadyThere), vm.state.value.route)
        assertNull(vm.walk)
        assertTrue(vm.state.value.baseline.isEmpty())
        // No detour search.
        assertTrue(places.finds.isEmpty())
        assertEquals(1, router.requests.size)

        // A little further is a walk.
        router.answer = { waypoints -> route(waypoints.map { it.position }, meters = RouteTracker.ARRIVAL_METERS + 1) }
        vm.onNewPlan()
        planned(vm)
        assertTrue(vm.state.value.route is RouteState.Ready)
    }

    // Positions age.

    private val Elsewhere = LatLon(48.3, 16.5)

    @Test
    fun aPositionOlderThanTwoMinutesIsNotTheStart() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.fixes.emit(Fix(Here, bearing = null, accuracyMeters = 10f))
        runCurrent()
        now += PlanViewModel.FIX_MAX_AGE_MS
        location.current = Fix(Elsewhere, bearing = null, accuracyMeters = 10f)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        assertEquals(Here, router.requests.last().first().position)

        now += 1
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(Elsewhere, router.requests.last().first().position)
    }

    @Test
    fun anOldPositionIsNotShownAndNoLongerBiasesTheSearch() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        val fix = Fix(Here, bearing = null, accuracyMeters = 10f)
        location.fixes.emit(fix)
        runCurrent()
        assertEquals(fix, vm.state.value.position)
        vm.onMapMoved(There, zoom = 14.0)
        vm.onQueryChange(PlanField.Destination, "Park")
        advanceUntilIdle()
        assertEquals(Here, geocoder.requests.last().near)

        now += PlanViewModel.FIX_MAX_AGE_MS + 1
        // Any change of the state shows the position is gone.
        vm.onEditingChange(null)
        runCurrent()
        assertNull(vm.state.value.position)
        vm.onQueryChange(PlanField.Destination, "Parkhaus")
        advanceUntilIdle()
        assertEquals(There, geocoder.requests.last().near)
    }

    // No way out of "no start".

    @Test
    fun noPositionWithPermissionOffersANewTry() = runTest(dispatcher) {
        location.current = null
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        assertEquals(RouteState.Failed(RouteFailure.NoStart), vm.state.value.route)
        assertTrue(canRetry(vm.state.value))

        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(Here, router.requests.first().first().position)
        assertTrue(vm.state.value.route is RouteState.Ready)
    }

    @Test
    fun permissionGrantedLaterInTheSettingsPlansAgainAfterNoStart() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.NotGranted)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        vm.onLocationAskShown()
        vm.onLocationPermissionResult(LocationAccess.NotGranted)
        advanceUntilIdle()
        assertEquals(RouteState.Failed(RouteFailure.NoStart), vm.state.value.route)
        // Without the permission, a new try would only fail again.
        assertFalse(canRetry(vm.state.value))

        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onLocationAccessChecked(LocationAccess.Granted)
        advanceUntilIdle()
        assertEquals(Here, router.requests.first().first().position)
        assertTrue(vm.state.value.route is RouteState.Ready)
    }

    @Test
    fun aStartTypedInIsNotPlannedOverWhenTheScreenChecksThePermission() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.NotGranted)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        vm.onLocationAskShown()
        vm.onLocationPermissionResult(LocationAccess.NotGranted)
        vm.onEditingChange(PlanField.Start)
        vm.onPlacePicked(place("Station", Elsewhere))
        advanceUntilIdle()
        val requests = router.requests.size

        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onLocationAccessChecked(LocationAccess.Granted)
        advanceUntilIdle()
        assertEquals(requests, router.requests.size)
        assertEquals(Elsewhere, router.requests.last().first().position)
    }

    // Process death.

    @Test
    fun thePicksAreWrittenToTheSavedState() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val vm = viewModel(saved)
        vm.onShowStartField()
        vm.onPlacePicked(place("Station", Here))
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        vm.onDetourChange(4)
        advanceUntilIdle()

        val picks = Picks.from(saved)
        assertEquals(place("Station", Here), picks.start)
        assertEquals(place("Fairground"), picks.destination)
        assertEquals(4, picks.detourStop)
        assertTrue(picks.startFieldShown)

        vm.onNewPlan()
        advanceUntilIdle()
        assertNull(Picks.from(saved).destination)
        assertNull(Picks.from(saved).start)
        // The detour stays with a new plan.
        assertEquals(4, Picks.from(saved).detourStop)
    }

    @Test
    fun aViewModelBuiltFromSavedStateRestoresItsPicksAndPlans() = runTest(dispatcher) {
        router.answer = ::walked
        places.places = listOf(statue)
        val saved = SavedStateHandle()
        Picks(place("Fairground"), place("Station", Here), detourStop = 3, startFieldShown = true).saveTo(saved)

        val vm = viewModel(saved)
        val before = vm.state.value
        assertEquals("Fairground", before.destinationQuery)
        assertEquals("Station", before.startQuery)
        assertEquals(3, before.detourStop)
        assertTrue(before.startFieldShown)
        assertNull(before.editing)
        advanceUntilIdle()

        assertEquals(Here, router.requests.first().first().position)
        assertEquals(listOf("osm:statue"), vm.state.value.stops.map { it.id })
        assertNotNull(vm.walk)
    }

    @Test
    fun theFirstStateOfARestoredPlanHasItsPlacesBeforeAnyoneCollects() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        Picks(place("Fairground"), place("Station", Here), detourStop = 3, startFieldShown = true).saveTo(saved)
        // No collector: all the screen has, when it is first composed, is the state's current value,
        // and the place fields are made from that. They must not start out empty.
        val vm = PlanViewModel(geocoder, router, location, places, visits, hiddenCategories = hidden, language = { "de" }, compute = dispatcher, saved = saved, elapsedRealtime = { now })
        val first = vm.state.value
        assertEquals("Fairground", first.destinationQuery)
        assertEquals("Station", first.startQuery)
        assertEquals(place("Fairground"), first.destination)
        assertTrue(first.startFieldShown)
        assertEquals(3, first.detourStop)
    }

    @Test
    fun aRestoredPlanWithoutAStartWaitsForThePermissionCheck() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        Picks(place("Fairground"), start = null, detourStop = 1, startFieldShown = false).saveTo(saved)
        val vm = viewModel(saved)
        advanceUntilIdle()
        assertEquals(RouteState.Idle, vm.state.value.route)
        assertFalse(vm.state.value.askForLocation)

        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        vm.onLocationAccessChecked(LocationAccess.Granted)
        advanceUntilIdle()
        assertEquals(Here, router.requests.first().first().position)
        assertTrue(vm.state.value.route is RouteState.Ready)
    }

    // An approximate position is not a start.

    private fun TestScope.pickFairground(vm: PlanViewModel) {
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
    }

    /** The screen showed the request and the user answered it with [access]. */
    private fun TestScope.answered(vm: PlanViewModel, access: LocationAccess) {
        vm.onLocationAskShown()
        vm.onLocationPermissionResult(access)
        advanceUntilIdle()
    }

    @Test
    fun approximateAccessIsAskedToBecomePreciseOnceThenRoughStart() = runTest(dispatcher) {
        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Approximate)
        pickFairground(vm)
        assertTrue(vm.state.value.askForLocation)
        assertEquals(RouteState.Locating, vm.state.value.route)

        answered(vm, LocationAccess.Approximate)
        val state = vm.state.value
        assertEquals(RouteState.Failed(RouteFailure.RoughStart), state.route)
        assertTrue(state.startFieldShown)
        assertFalse(state.askForLocation)
        assertEquals(0, location.currentCalls)
        assertTrue(router.requests.isEmpty())
        assertFalse(canRetry(state))

        // Not asked again.
        vm.onLocationAccessChecked(LocationAccess.Approximate)
        vm.onRetry()
        advanceUntilIdle()
        assertFalse(vm.state.value.askForLocation)
        assertEquals(RouteState.Failed(RouteFailure.RoughStart), vm.state.value.route)
    }

    @Test
    fun anApproximateFixIsNeverTheStartButStillBiasesTheSearchAndHidesTheDot() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Approximate)
        runCurrent()
        assertEquals(1, location.updatesRequested)
        location.fixes.emit(Fix(Here, bearing = null, accuracyMeters = 1_500f))
        runCurrent()
        assertNull(vm.state.value.position)
        vm.onQueryChange(PlanField.Destination, "Park")
        advanceUntilIdle()
        assertEquals(Here, geocoder.requests.last().near)
    }

    private val rough = Fix(Here, bearing = null, accuracyMeters = 1_500f)
    private val gps = Fix(Here, bearing = null, accuracyMeters = 12f)

    @Test
    fun aRoughBalancedFixAndAPreciseAnswerPlanFromThePreciseOne() = runTest(dispatcher) {
        location.current = rough
        location.preciseCurrent = Fix(Elsewhere, bearing = null, accuracyMeters = 12f)
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        pickFairground(vm)
        assertEquals(Elsewhere, router.requests.first().first().position)
        assertTrue(vm.state.value.route is RouteState.Ready)
        assertEquals(1, location.preciseCalls)
    }

    @Test
    fun aRoughBalancedFixAndNoPreciseAnswerIsARoughStartWithOnePreciseAsk() = runTest(dispatcher) {
        location.current = rough
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        pickFairground(vm)
        assertEquals(RouteState.Failed(RouteFailure.RoughStart), vm.state.value.route)
        assertEquals(1, location.preciseCalls)
        assertTrue(router.requests.isEmpty())
    }

    @Test
    fun aPreciseAskThatThrowsKeepsTheBalancedFix() = runTest(dispatcher) {
        location.current = rough
        location.preciseFailure = IllegalStateException("gps broke")
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        pickFairground(vm)
        assertEquals(RouteState.Failed(RouteFailure.RoughStart), vm.state.value.route)
    }

    @Test
    fun noBalancedFixButAPreciseOneStillPlans() = runTest(dispatcher) {
        location.preciseCurrent = gps
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        pickFairground(vm)
        assertEquals(Here, router.requests.first().first().position)
        assertTrue(vm.state.value.route is RouteState.Ready)
        assertEquals(1, location.currentCalls)
        assertEquals(1, location.preciseCalls)
    }

    @Test
    fun noFixAtAllIsNoStart() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        pickFairground(vm)
        assertEquals(RouteState.Failed(RouteFailure.NoStart), vm.state.value.route)
        assertEquals(1, location.preciseCalls)
    }

    @Test
    fun withoutThePrecisePermissionThereIsNeverAPreciseAsk() = runTest(dispatcher) {
        location.current = gps
        location.preciseCurrent = gps
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Approximate)
        pickFairground(vm)
        answered(vm, LocationAccess.Approximate)
        val denied = viewModel()
        denied.onLocationAccessChecked(LocationAccess.NotGranted)
        pickFairground(denied)
        answered(denied, LocationAccess.NotGranted)
        assertEquals(0, location.preciseCalls)
    }

    @Test
    fun withLocationOffThereIsNoStartAtOnceAndNoAsk() = runTest(dispatcher) {
        location.readiness = LocationReadiness.LocationOff
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        pickFairground(vm)
        assertEquals(RouteState.Failed(RouteFailure.NoStart), vm.state.value.route)
        assertEquals(0, location.currentCalls)
        assertEquals(0, location.preciseCalls)
    }

    @Test
    fun aBalancedAskThatTimesOutIsNotFollowedByAPreciseAsk() = runTest(dispatcher) {
        location.hangs = true
        location.preciseCurrent = gps
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        pickFairground(vm)
        assertEquals(RouteState.Failed(RouteFailure.NoStart), vm.state.value.route)
        assertEquals(0, location.preciseCalls)
        assertEquals(PlanViewModel.LOCATE_TIMEOUT_MS, testScheduler.currentTime)
    }

    @Test
    fun aRoughUpdateFarFromTheKeptPreciseFixReplacesIt() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        runCurrent()
        location.fixes.emit(gps)
        runCurrent()
        assertEquals(gps, vm.state.value.position)
        // 900 m accuracy, 1.3 km away: the precise fix is outside that circle.
        now += 110_000
        location.fixes.emit(Fix(LatLon(Here.lat + 0.0117, Here.lon), bearing = null, accuracyMeters = 900f))
        runCurrent()
        assertNull(vm.state.value.position)
    }

    @Test
    fun aPreciseBalancedFixIsNotFollowedByAPreciseAsk() = runTest(dispatcher) {
        location.current = gps
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        pickFairground(vm)
        assertTrue(vm.state.value.route is RouteState.Ready)
        assertEquals(0, location.preciseCalls)
    }

    @Test
    fun aRoughUpdateAfterAPreciseFixDoesNotReplaceIt() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        runCurrent()
        location.fixes.emit(gps)
        runCurrent()
        location.fixes.emit(rough)
        runCurrent()
        assertEquals(gps, vm.state.value.position)
        // An old precise fix does not hold the place: the rough one is all there is by then.
        now += PlanViewModel.FIX_MAX_AGE_MS + 1
        location.fixes.emit(rough)
        runCurrent()
        assertNull(vm.state.value.position)
    }

    @Test
    fun theDotShowsOnlyAPreciseFix() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        runCurrent()
        location.fixes.emit(Fix(Here, bearing = null, accuracyMeters = 1_000f))
        runCurrent()
        assertNull(vm.state.value.position)
        location.fixes.emit(gps)
        runCurrent()
        assertEquals(gps, vm.state.value.position)
    }

    @Test
    fun tryAgainForgetsFailedPlaceSourcesBeforeItPlansAgain() = runTest(dispatcher) {
        router.answer = ::walked
        val vm = viewModel()
        planned(vm)
        places.calls.clear()
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(listOf("forget", "find"), places.calls)
    }

    @Test
    fun tryAgainForgetsFailedPlaceSourcesBeforeItWandersAgain() = runTest(dispatcher) {
        router.answer = ::walked
        places.failure = IOException("offline")
        val vm = viewModel()
        planned(vm)
        assertEquals(RouteNote.PlacesFailed, ready(vm).note)
        places.failure = null
        places.calls.clear()
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(listOf("forget", "find"), places.calls)
    }

    @Test
    fun aFreshFixOfFifteenHundredMetersIsARoughStart() = runTest(dispatcher) {
        location.current = Fix(Here, bearing = null, accuracyMeters = 1_500f)
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        pickFairground(vm)
        val state = vm.state.value
        assertEquals(RouteState.Failed(RouteFailure.RoughStart), state.route)
        assertTrue(state.startFieldShown)
        assertTrue(router.requests.isEmpty())
        assertTrue(canRetry(state))

        // A better fix on the next try is a start.
        location.current = Fix(Here, bearing = null, accuracyMeters = 30f)
        vm.onRetry()
        advanceUntilIdle()
        assertEquals(Here, router.requests.first().first().position)
        assertTrue(vm.state.value.route is RouteState.Ready)
    }

    @Test
    fun aGoodOrUnmeasuredFixIsTheStart() = runTest(dispatcher) {
        for (accuracy in listOf(50f, PlanViewModel.START_ACCURACY_METERS, null)) {
            router.requests.clear()
            location.current = Fix(Here, bearing = null, accuracyMeters = accuracy)
            val vm = viewModel()
            vm.onLocationAccessChecked(LocationAccess.Granted)
            pickFairground(vm)
            assertEquals("$accuracy", Here, router.requests.first().first().position)
            assertTrue("$accuracy", vm.state.value.route is RouteState.Ready)
        }
    }

    @Test
    fun aRecentRoughFixIsNoReasonToGiveUpTheFreshOneMayBeBetter() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        location.fixes.emit(Fix(Elsewhere, bearing = null, accuracyMeters = 900f))
        runCurrent()
        location.current = Fix(Here, bearing = null, accuracyMeters = 12f)
        pickFairground(vm)
        assertEquals(1, location.currentCalls)
        assertEquals(Here, router.requests.first().first().position)
    }

    @Test
    fun theUpgradeToPreciseReplansFromARoughStart() = runTest(dispatcher) {
        location.current = Fix(Here, bearing = null, accuracyMeters = 10f)
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Approximate)
        pickFairground(vm)
        answered(vm, LocationAccess.Approximate)
        assertEquals(RouteState.Failed(RouteFailure.RoughStart), vm.state.value.route)

        // Granted in the system settings, or by the walk starter's request, then back on this screen.
        vm.onLocationAccessChecked(LocationAccess.Granted)
        advanceUntilIdle()
        assertEquals(Here, router.requests.first().first().position)
        assertTrue(vm.state.value.route is RouteState.Ready)
    }

    @Test
    fun aRoughStartWithATypedStartIsLeftAlone() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Approximate)
        vm.onEditingChange(PlanField.Start)
        vm.onPlacePicked(place("Station", Here))
        pickFairground(vm)
        val requests = router.requests.size
        vm.onLocationAccessChecked(LocationAccess.Granted)
        advanceUntilIdle()
        assertEquals(requests, router.requests.size)
        assertEquals(0, location.currentCalls)
    }

    @Test
    fun anAccessChangeForgetsTheFixFromBefore() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Approximate)
        runCurrent()
        location.fixes.emit(Fix(Here, bearing = null, accuracyMeters = 1_500f))
        runCurrent()

        // The new request starts silent (the fake would replay the old fix).
        location.fixes.resetReplayCache()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        runCurrent()
        assertEquals(2, location.updatesRequested)
        assertNull(vm.state.value.position)

        val fix = Fix(There, bearing = null, accuracyMeters = 8f)
        location.fixes.emit(fix)
        runCurrent()
        assertEquals(fix, vm.state.value.position)
    }

    @Test
    fun theSameAccessCheckedAgainKeepsTheFix() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        runCurrent()
        val fix = Fix(Here, bearing = null, accuracyMeters = 8f)
        location.fixes.emit(fix)
        runCurrent()
        vm.onLocationAccessChecked(LocationAccess.Granted)
        runCurrent()
        assertEquals(fix, vm.state.value.position)
        assertEquals(1, location.updatesRequested)
    }

    @Test
    fun savedStateThatIsNotAPlaceIsNoPlace() = runTest(dispatcher) {
        val saved = SavedStateHandle(mapOf("destination.id" to "x", "detourStop" to 99, "destination.position" to doubleArrayOf(1.0)))
        val picks = Picks.from(saved)
        assertNull(picks.destination)
        assertEquals(DetourPercents.lastIndex, picks.detourStop)
        val vm = viewModel(saved)
        advanceUntilIdle()
        assertEquals(RouteState.Idle, vm.state.value.route)
    }

    private companion object {
        val TEST_PACK = """
            {
              "id": "test-pack",
              "names": { "en": "Test pack" },
              "languages": ["de"],
              "area": { "type": "Polygon", "coordinates": [[[16.3, 48.1], [16.5, 48.1], [16.5, 48.3], [16.3, 48.3], [16.3, 48.1]]] },
              "timezone": "Europe/Vienna",
              "categoryWeights": { "fountain": 3.0 }
            }
        """.trimIndent()
    }
}
