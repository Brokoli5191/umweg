package app.brokoli5191.umweg.feature.plan

import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /**
     * A view model whose state is collected, as the screen does. The state is derived on the
     * main dispatcher, so a test lets it run ([runCurrent]) before reading it.
     */
    private fun TestScope.viewModel(): PlanViewModel {
        val vm = PlanViewModel(geocoder, router, location, places, language = { "de" })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        runCurrent()
        return vm
    }

    @Test
    fun typingSearchesOnceAfterAPause() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        for (text in listOf("S", "St", "Ste", "Stephansplatz")) {
            vm.onQueryChange(PlanField.Destination, text)
            advanceTimeBy(100)
        }
        assertTrue(geocoder.requests.isEmpty())
        advanceUntilIdle()
        assertEquals(listOf("Stephansplatz"), geocoder.requests.map { it.query })
        assertEquals("de", geocoder.requests.single().language)
        assertEquals(listOf("Stephansplatz"), vm.state.value.suggestions.map { it.name })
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
        vm.onQueryChange(PlanField.Destination, "Prater")
        advanceUntilIdle()
        assertEquals(SearchStatus.Failed, vm.state.value.search)
    }

    @Test
    fun pickingADestinationRoutesFromThePosition() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onLocationAccessChecked(granted = true)
        location.fixes.emit(Fix(Here, bearing = null, accuracyMeters = 10f))
        runCurrent()
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Prater"))
        advanceUntilIdle()

        assertEquals(listOf(Waypoint(Here), Waypoint(There)), router.requests.single())
        val state = vm.state.value
        assertEquals("Prater", state.destinationQuery)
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
        vm.onPlacePicked(place("Prater"))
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
        vm.onPlacePicked(place("Prater"))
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
        vm.onPlacePicked(place("Westbahnhof", Here))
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
        vm.onPlacePicked(place("Prater"))
        advanceUntilIdle()
        assertEquals(RouteState.Failed(RouteFailure.NoStart), vm.state.value.route)
        assertTrue(vm.state.value.startFieldShown)
    }

    @Test
    fun routingFailuresAreNamedAndUnavailableCanBeRetried() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onShowStartField()
        vm.onPlacePicked(place("Westbahnhof", Here))
        val failures = mapOf(
            RoutingException.Reason.NoRoute to RouteFailure.NoRoute,
            RoutingException.Reason.TooFar to RouteFailure.TooFar,
            RoutingException.Reason.Unavailable to RouteFailure.Unavailable,
        )
        for ((reason, failure) in failures) {
            router.answer = { throw RoutingException(reason, "test") }
            vm.onEditingChange(PlanField.Destination)
            vm.onPlacePicked(place("Prater"))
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
        vm.onPlacePicked(place("Prater", There))
        advanceUntilIdle()
        assertEquals(There, router.requests.last().first().position)

        vm.onClearField(PlanField.Start)
        advanceUntilIdle()
        assertFalse(vm.state.value.startFieldShown)
        assertNull(vm.state.value.start)
        assertEquals(Here, router.requests.last().first().position)
    }

    @Test
    fun aNewPlanForgetsTheRouteButKeepsTheDetour() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onDetourChange(4)
        vm.onShowStartField()
        vm.onPlacePicked(place("Westbahnhof", Here))
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Prater"))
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
        vm.onPlacePicked(place("Prater"))
        advanceUntilIdle()
        assertTrue(geocoder.requests.isEmpty())
        assertTrue(vm.state.value.suggestions.isEmpty())
    }

    @Test
    fun aPickedPlaceIsHandedToTheFieldAndItsEchoIsNoSearch() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Prater"))
        runCurrent()
        assertEquals(1, vm.state.value.queryRevision)
        // The field takes the name over and reports it back.
        vm.onQueryChange(PlanField.Destination, "Prater")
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
        vm.onPlacePicked(place("Prater"))
        advanceUntilIdle()
    }

    @Test
    fun theStopsAreTheBestPlacesInsideTheCorridor() = runTest(dispatcher) {
        val middle = LatLon(48.205, 16.375)
        places.places = listOf(
            poi("osm:statue", Category.Art, middle, name = "Statue"),
            // The same statue from another source, a few meters off: merged.
            poi("wikipedia:statue", Category.Art, LatLon(48.20505, 16.37502), name = "Statue", source = SourceKind.Wikipedia),
            poi("osm:fountain", Category.Fountain, LatLon(48.2045, 16.3755), name = "Fountain"),
            poi("osm:park", Category.Park, LatLon(48.2055, 16.3745), name = "Park"),
            // Inside the box, outside the ellipse.
            poi("osm:far", Category.Curiosity, LatLon(48.2, 16.38), name = "Far"),
        )
        // The pack makes fountains count most.
        places.packs = listOf(CityPacks.parsePack(TEST_PACK))
        val vm = viewModel()
        planned(vm)

        val find = places.finds.single()
        assertEquals("de", find.language)
        assertTrue(Here in find.box && There in find.box)
        assertEquals(listOf("osm:fountain", "osm:statue", "osm:park"), vm.state.value.stops.map { it.id })
        assertEquals("Statue", vm.state.value.stops[1].name)
        assertTrue(vm.state.value.route is RouteState.Ready)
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
    fun theDetourSliderLooksAgainOnceItRests() = runTest(dispatcher) {
        router.answer = { waypoints -> route(waypoints.map { it.position }, meters = 2_000.0) }
        val vm = viewModel()
        planned(vm)
        assertEquals(1, places.finds.size)

        vm.onDetourChange(4)
        advanceTimeBy(PlanViewModel.REPLAN_DEBOUNCE_MS / 2)
        vm.onDetourChange(3)
        advanceTimeBy(PlanViewModel.REPLAN_DEBOUNCE_MS / 2)
        assertEquals(1, places.finds.size)
        advanceUntilIdle()
        assertEquals(2, places.finds.size)
        // 50 % more than 2 km is a wider corridor than 30 % more.
        val (before, after) = places.finds.map { it.box }
        assertTrue(after.north > before.north && after.west < before.west)

        vm.onDetourChange(3)
        advanceUntilIdle()
        assertEquals(2, places.finds.size)
        // The direct way does not change with the detour.
        assertEquals(1, router.requests.size)
    }

    @Test
    fun aNewPlanForgetsTheStopsAndAFailedLookupKeepsTheRoute() = runTest(dispatcher) {
        places.places = listOf(poi("osm:statue", Category.Art, LatLon(48.205, 16.375)))
        val vm = viewModel()
        planned(vm)
        vm.onStopClick("osm:statue")
        vm.onNewPlan()
        runCurrent()
        assertTrue(vm.state.value.stops.isEmpty())
        assertNull(vm.state.value.selected)

        places.failure = IOException("offline")
        vm.onEditingChange(PlanField.Destination)
        vm.onPlacePicked(place("Prater"))
        advanceUntilIdle()
        assertTrue(vm.state.value.route is RouteState.Ready)
        assertTrue(vm.state.value.stops.isEmpty())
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
