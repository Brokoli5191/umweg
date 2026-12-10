package app.brokoli5191.umweg.core.design.map

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.brokoli5191.umweg.core.wander.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The walk's route as its effect draws it on the map (docs/SPEC.md, section 2, "Motion"): each new
 * route drawn in, in about 900 ms; a map made again while it is drawn in (the device turned, the
 * theme changed) shows it whole at once. The map is a recording of what the effect sends to
 * MapLibre, with the test clock's time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WalkRouteTest {
    @get:Rule
    val compose = createComposeRule()

    private fun recorded() = RecordedMap { compose.mainClock.currentTime }

    @Test
    fun eachNewRouteIsDrawnIn() {
        val map = recorded()
        var overlay by mutableStateOf(MapOverlay(route = walk))
        compose.mainClock.autoAdvance = false
        compose.setContent { WalkRoute(map, overlay, rememberUmwegMapState()) }
        compose.mainClock.advanceTimeBy(1_200)
        val drawn = map.reveals.map { it.value }
        assertEquals(0f, drawn.first())
        assertEquals(drawn.sorted(), drawn)
        assertTrue("whole after ${map.wholeAfter()} ms", map.wholeAfter() in RevealMillis - 50L..RevealMillis + 50L)

        // A re-route, and the walk goes on along it: drawn in too.
        val rerouted = compose.mainClock.currentTime
        change { overlay = MapOverlay(route = reroute) }
        compose.mainClock.advanceTimeBy(300)
        val again = map.reveals.filter { it.time > rerouted }.map { it.value }
        assertEquals(reroute, map.route)
        assertEquals(0f, again.first())
        assertTrue("drawn to ${again.last()}", again.last() > 0f && again.last() < 1f)
    }

    @Test
    fun aMapMadeAgainWhileTheRouteIsDrawnInShowsItWholeAtOnce() {
        // The device turns, or the system's theme changes, while the first route is drawn in: the
        // activity saves its state, goes, and is made again from it, with a new map. The test does
        // what a StateRestorationTester does, step by step: that one waits for idle between its
        // steps, which with the clock stopped makes no frame (nothing is made again), and with the
        // clock running lets the draw-in end before the state is saved.
        var registry by mutableStateOf(SaveableStateRegistry(null) { true })
        var shown by mutableStateOf(true)
        var map = recorded()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                if (shown) WalkRoute(map, MapOverlay(route = walk), rememberUmwegMapState())
            }
        }
        compose.mainClock.advanceTimeBy(300)
        assertTrue("drawn to ${map.reveals.last().value}", map.reveals.last().value in 0.01f..0.99f)

        val saved = registry.performSave()
        change { shown = false }
        compose.mainClock.advanceTimeBy(FRAME_MILLIS)
        map = recorded()
        change {
            registry = SaveableStateRegistry(saved) { true }
            shown = true
        }
        compose.mainClock.advanceTimeBy(2 * FRAME_MILLIS)
        assertEquals(walk, map.route)
        assertEquals(listOf(1f), map.reveals.map { it.value })
    }

    @Test
    fun aNewStyleWhileTheRouteIsDrawnInShowsItWholeAtOnce() {
        val state = UmwegMapState()
        var layers by mutableStateOf<RouteLayers>(recorded())
        compose.mainClock.autoAdvance = false
        compose.setContent { WalkRoute(layers, MapOverlay(route = walk), state) }
        compose.mainClock.advanceTimeBy(300)

        // The theme changed in the settings: the new style comes with new layers.
        val restyled = recorded()
        change { layers = restyled }
        compose.mainClock.advanceTimeBy(2 * FRAME_MILLIS)
        assertEquals(walk, restyled.route)
        assertEquals(listOf(1f), restyled.reveals.map { it.value })
    }
}

private val start = LatLon(48.2, 16.37)

/** [meters] north of [start], and [east] meters east. */
private fun at(meters: Double, east: Double = 0.0) = LatLon(start.lat + meters / 111_195.0, start.lon + east / 74_000.0)

/** 1 km north, a point every 10 m. */
private val walk = List(101) { i -> at(i * 10.0) }

/** From halfway along [walk], a block to the east and on north. */
private val reroute = List(51) { i -> at(500.0 + i * 10.0, east = 100.0) }

private const val FRAME_MILLIS = 16L
