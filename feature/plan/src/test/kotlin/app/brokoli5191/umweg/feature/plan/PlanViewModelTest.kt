package app.brokoli5191.umweg.feature.plan

import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /**
     * A view model whose state is collected, as the screen does. The state is derived on the
     * main dispatcher, so a test lets it run ([runCurrent]) before reading it.
     */
    private fun TestScope.viewModel(): PlanViewModel {
        val vm = PlanViewModel(geocoder, router, location, places, visits, hiddenCategories = hidden, language = { "de" }, compute = dispatcher)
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

        vm.onLocationAccessChecked(granted = true)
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
        vm.onLocationAccessChecked(granted = true)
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
        vm.onLocationAccessChecked(granted = false)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        assertTrue(vm.state.value.askForLocation)
        assertEquals(RouteState.Locating, vm.state.value.route)

        vm.onLocationAskShown()
        runCurrent()
        assertFalse(vm.state.value.askForLocation)
        vm.onLocationPermissionResult(granted = true)
        advanceUntilIdle()
        assertEquals(Here, router.requests.single().first().position)
        assertTrue(vm.state.value.route is RouteState.Ready)
    }

    @Test
    fun aRefusedPermissionOpensTheStartField() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(granted = false)
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Fairground"))
        advanceUntilIdle()
        vm.onLocationAskShown()
        vm.onLocationPermissionResult(granted = false)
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
        vm.onLocationAccessChecked(granted = true)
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
        vm.onLocationAccessChecked(granted = true)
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
        vm.onLocationAccessChecked(granted = true)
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
        vm.onLocationAccessChecked(granted = false)
        runCurrent()
        assertEquals(0, location.updatesRequested)
        vm.onLocationAccessChecked(granted = true)
        runCurrent()
        assertEquals(1, location.updatesRequested)
        location.fixes.emit(Fix(Here, bearing = 90f, accuracyMeters = 5f))
        runCurrent()
        assertEquals(Here, vm.state.value.position?.position)
    }

    /** A route from [Here] to [There] through the position, and the places found for it. */
    private fun TestScope.planned(vm: PlanViewModel) {
        vm.onLocationAccessChecked(granted = true)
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
        vm.onLocationAccessChecked(granted = true)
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
        vm.onLocationAccessChecked(granted = true)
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
        vm.onLocationAccessChecked(granted = true)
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
