package app.brokoli5191.umweg.core.design.map

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.wander.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The plan's route as its effect draws it on the map (docs/SPEC.md, section 2, "Motion"): the pen
 * after the camera (what frees it, too), each glyph as the pen reaches it, stones that come while
 * it draws, a map made again, a re-plan to the same route, and the direct walk planned again. The
 * map is a recording of what the effect sends to MapLibre, with the test clock's time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlanRouteTest {
    @get:Rule
    val compose = createComposeRule()

    private val map = RecordedMap { compose.mainClock.currentTime }

    @Test
    fun aStoneFoundWhileThePenDrawsJoinsItAndPopsInWhenThePenGetsThere() {
        var overlay by mutableStateOf(MapOverlay(route = route, routeRevision = 1, stops = listOf(statue)))
        compose.showPlanRoute(map, UmwegMapState()) { overlay }
        compose.mainClock.advanceTimeBy(300)
        // The stone three quarters of the way, found a moment after its route.
        change { overlay = overlay.copy(stops = listOf(statue, stone)) }
        compose.mainClock.advanceTimeBy(2_000)

        // The route was drawn once, from the start to the destination: not started again, nor
        // shown whole when the stone came.
        val drawn = map.reveals.map { it.value }
        assertEquals(drawn.sorted(), drawn)
        assertTrue("the route was whole after ${map.wholeAfter()} ms", map.wholeAfter() >= PEN_MILLIS - FRAME_MILLIS)
        // The stone popped in from nothing when the pen got there, as the statue did.
        for (id in listOf("statue", "stone")) {
            val first = map.stops.first { id in it.value }
            assertTrue("$id came in at ${first.value[id]}", first.value.getValue(id) < 0.25f)
            assertEquals(if (id == "stone") 0.75f else 0.25f, map.revealAt(first.time), 0.02f)
        }
        assertEquals(mapOf("statue" to 1f, "stone" to 1f), map.stops.last().value)
    }

    @Test
    fun aStoneFoundAfterThePenHasPassedItIsThereAtOnce() {
        var overlay by mutableStateOf(MapOverlay(route = route, routeRevision = 1, stops = listOf(statue)))
        compose.showPlanRoute(map, UmwegMapState()) { overlay }
        compose.mainClock.advanceTimeBy(700)
        change { overlay = overlay.copy(stops = listOf(statue, stoneNearTheStart)) }
        compose.mainClock.advanceTimeBy(2 * FRAME_MILLIS)

        val first = map.stops.first { "early" in it.value }
        assertEquals(1f, first.value.getValue("early"))
        // While the pen still draws.
        assertTrue(map.revealAt(first.time) < 1f)
    }

    @Test
    fun thePenWaitsForTheCameraFlightAtMostASecond() {
        val state = UmwegMapState()
        // The screen fits the camera to the route: a flight, whose end this map, not made, never
        // reports. (One that lands frees the pen at once, as in the other tests.)
        state.showAll(route)
        compose.showPlanRoute(map, state) { MapOverlay(route = route, routeRevision = 1, stops = listOf(statue)) }
        compose.mainClock.advanceTimeBy(900)
        // The line is there, hidden, and no glyph: the pen waits.
        assertEquals(route, map.route)
        assertEquals(listOf(0f), map.reveals.map { it.value }.distinct())
        assertTrue(map.stops.all { it.value.isEmpty() })
        compose.mainClock.advanceTimeBy(400)
        assertTrue(map.reveals.last().value > 0f)
    }

    // What frees the pen, with this map's flights started and ended by hand, as MapLibre would.

    @Test
    fun aFlightCutShortFreesThePen() {
        val state = UmwegMapState()
        val flight = state.landing(state.startFlight())
        compose.showPlanRoute(map, state) { MapOverlay(route = route, routeRevision = 1, stops = listOf(statue)) }
        compose.mainClock.advanceTimeBy(300)
        assertEquals(listOf(0f), map.reveals.map { it.value }.distinct())

        // A hand on the map stops the flight: MapLibre calls onCancel, and the pen sets off.
        change { flight.onCancel() }
        compose.mainClock.advanceTimeBy(100)
        assertTrue("drawn to ${map.reveals.last().value}", map.reveals.last().value > 0f)
    }

    @Test
    fun onlyTheEndOfTheLatestFlightFreesThePen() {
        val state = UmwegMapState()
        val first = state.landing(state.startFlight())
        // The next fit is asked for before the first has landed.
        val second = state.landing(state.startFlight())
        compose.showPlanRoute(map, state) { MapOverlay(route = route, routeRevision = 1, stops = listOf(statue)) }
        compose.mainClock.advanceTimeBy(100)

        // MapLibre cuts the first one short for the second, which flies on: the pen waits for it.
        change { first.onCancel() }
        compose.mainClock.advanceTimeBy(300)
        assertEquals(listOf(0f), map.reveals.map { it.value }.distinct())
        change { second.onFinish() }
        compose.mainClock.advanceTimeBy(100)
        assertTrue("drawn to ${map.reveals.last().value}", map.reveals.last().value > 0f)
    }

    @Test
    fun aFitAskedInTheSameFrameAsTheRouteHoldsThePen() {
        val state = UmwegMapState()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val overlay = MapOverlay(route = route, routeRevision = 1, stops = listOf(statue))
            PlanRoute(map, overlay, 1, state)
            // The screen fits the camera to the route it has just been given, composed after the
            // map here: its effect starts after the pen's, in the same frame.
            LaunchedEffect(overlay.routeRevision) { state.showAll(overlay.route) }
        }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(listOf(0f), map.reveals.map { it.value }.distinct())
        assertTrue(state.cameraBusy)
    }

    @Test
    fun aMapMadeAgainForTheSameRouteShowsItWholeAtOnce() {
        val state = UmwegMapState()
        var layers by mutableStateOf<RouteLayers>(map)
        var shown by mutableStateOf(true)
        val overlay = MapOverlay(route = route, routeRevision = 1, stops = listOf(statue))
        compose.mainClock.autoAdvance = false
        compose.setContent { if (shown) PlanRoute(layers, overlay, 1, state) }
        compose.mainClock.advanceTimeBy(400)

        // The theme changed: the new style comes with new layers.
        val restyled = RecordedMap { compose.mainClock.currentTime }
        change { layers = restyled }
        compose.mainClock.advanceTimeBy(2 * FRAME_MILLIS)
        assertEquals(route, restyled.route)
        assertEquals(listOf(1f), restyled.reveals.map { it.value })
        assertEquals(mapOf("statue" to 1f), restyled.stops.last().value)

        // The screen went and came back with the same state.
        change { shown = false }
        compose.mainClock.advanceTimeBy(FRAME_MILLIS)
        val again = RecordedMap { compose.mainClock.currentTime }
        change {
            layers = again
            shown = true
        }
        compose.mainClock.advanceTimeBy(2 * FRAME_MILLIS)
        assertEquals(listOf(1f), again.reveals.map { it.value })
        assertEquals(mapOf("statue" to 1f), again.stops.last().value)
    }

    @Test
    fun aReplanToTheSameRouteIsDrawnInAgain() {
        var overlay by mutableStateOf(MapOverlay(route = route, routeRevision = 1, stops = listOf(statue), baseline = direct))
        compose.showPlanRoute(map, UmwegMapState()) { overlay }
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(1f, map.reveals.last().value)

        // Planned again: the walk and its glyphs leave the map, the direct walk stays, dashed.
        change { overlay = MapOverlay(routeRevision = 1, baseline = direct) }
        compose.mainClock.advanceTimeBy(100)
        assertTrue(map.route.isEmpty())
        assertEquals(direct, map.baseline)
        assertEquals(emptyMap<String, Float>(), map.stops.last().value)

        // The new walk is the same as the last one, and it is drawn in again.
        val replanned = compose.mainClock.currentTime
        change { overlay = MapOverlay(route = route, routeRevision = 2, stops = listOf(statue), baseline = direct) }
        compose.mainClock.advanceTimeBy(300)
        val again = map.reveals.filter { it.time > replanned }.map { it.value }
        assertEquals(0f, again.first())
        assertTrue("drawn to ${again.last()}", again.last() > 0f && again.last() < 1f)
    }

    @Test
    fun theDirectWalkPlannedAgainKeepsItsDashesUntilThePenHasDrawnOverIt() {
        // The direct walk is planned again: meanwhile it shows dashed.
        var overlay by mutableStateOf(MapOverlay(routeRevision = 1, baseline = route))
        compose.showPlanRoute(map, UmwegMapState()) { overlay }
        compose.mainClock.advanceTimeBy(100)
        assertEquals(route, map.baseline)

        // It comes as the walk, a solid line with no dashed one under it, once the pen is over.
        change { overlay = MapOverlay(route = route, routeRevision = 2) }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(route, map.baseline)
        assertTrue(map.reveals.last().value < 1f)
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(1f, map.reveals.last().value)
        assertTrue(map.baseline.isEmpty())
    }
}

/** With the system's animations off ("remove animations": an animation scale of 0). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlanRouteWithoutMotionTest {
    @get:Rule
    val compose = createComposeRule(ComposeUiTestConfig(effectContext = NoMotion))

    @Test
    fun theRouteAndItsGlyphsAreThereAtOnce() {
        val map = RecordedMap { compose.mainClock.currentTime }
        compose.showPlanRoute(map, UmwegMapState()) { MapOverlay(route = route, routeRevision = 1, stops = listOf(statue, stone)) }
        compose.mainClock.advanceTimeBy(FRAME_MILLIS)
        assertEquals(listOf(1f), map.reveals.map { it.value }.distinct())
        assertEquals(mapOf("statue" to 1f, "stone" to 1f), map.stops.first().value)
    }

    private object NoMotion : MotionDurationScale {
        override val scaleFactor = 0f
    }
}

private val start = LatLon(48.2, 16.37)

/** [meters] north of [start]. */
private fun at(meters: Double) = LatLon(start.lat + meters / 111_195.0, start.lon)

/** 1 km north, a point every 10 m: the pen draws it in its shortest time (see penMillis). */
private val route = List(101) { i -> at(i * 10.0) }
private const val PEN_MILLIS = 1_000L
private const val FRAME_MILLIS = 16L

/** The direct walk of a plan whose route is [route]. */
private val direct = listOf(route.first(), route.last())

private val statue = MapStop("statue", at(250.0), Glyph.CatArt, "statue")
private val stone = MapStop("stone", at(750.0), Glyph.CatHistoric, "stone")
private val stoneNearTheStart = MapStop("early", at(100.0), Glyph.CatHistoric, "early")

/** Shows the plan's route of [overlay] on [map], the clock moved on by hand. */
private fun ComposeContentTestRule.showPlanRoute(map: RouteLayers, state: UmwegMapState, overlay: () -> MapOverlay) {
    mainClock.autoAdvance = false
    setContent {
        val shown = overlay()
        PlanRoute(map, shown, shown.routeRevision ?: 0, state)
    }
}

/**
 * Changes state from the test, and lets Compose know as the app does before every frame: the
 * test's clock makes frames only for those that wait for one.
 */
private inline fun change(block: () -> Unit) {
    block()
    Snapshot.sendApplyNotifications()
}

/** What the route's effect sent to the map, each with the test clock's time in ms. */
private class RecordedMap(private val now: () -> Long) : RouteLayers {
    class At<T>(val time: Long, val value: T)

    var route: List<LatLon> = emptyList()
        private set
    var baseline: List<LatLon> = emptyList()
        private set
    val reveals = mutableListOf<At<Float>>()

    /** The stops drawn, by id, with how far each has popped in. */
    val stops = mutableListOf<At<Map<String, Float>>>()

    override fun setRoute(path: List<LatLon>) {
        route = path
    }

    override fun setBaseline(path: List<LatLon>) {
        baseline = path
    }

    override fun setReveal(fraction: Float) {
        reveals += At(now(), fraction)
    }

    override fun setStops(stops: List<MapStop>, progress: (String) -> Float) {
        this.stops += At(now(), stops.associate { it.id to progress(it.id) })
    }

    /** How long after the route came onto the map it was first whole, in ms. */
    fun wholeAfter(): Long = reveals.first { it.value >= 1f }.time - reveals.first().time

    /** How much of the route showed at [time]. */
    fun revealAt(time: Long): Float = reveals.last { it.time <= time }.value
}
