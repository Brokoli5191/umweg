package app.brokoli5191.umweg.core.design.map

import androidx.compose.runtime.saveable.SaverScope
import app.brokoli5191.umweg.core.wander.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The camera and what was drawn in survive the screen being made again (a rotation, the settings). */
@RunWith(RobolectricTestRunner::class)
class UmwegMapStateTest {
    private val route = listOf(LatLon(52.50, 13.40), LatLon(52.51, 13.42), LatLon(52.52, 13.41))
    private val otherRoute = listOf(LatLon(52.50, 13.40), LatLon(52.49, 13.38))
    private val camera = MapCamera(LatLon(52.505, 13.405), 14.5)

    /** What the saved-state registry gives back after the screen left and came again. */
    private fun UmwegMapState.restored(): UmwegMapState {
        val saved = with(UmwegMapState.Saver) { SaverScope { true }.save(this@restored) }
        return UmwegMapState.Saver.restore(checkNotNull(saved))!!
    }

    /** A state that fitted [route] and came to rest at [camera], as one that was shown. */
    private fun shown(): UmwegMapState {
        val state = UmwegMapState(restoredCamera = camera)
        state.showAll(route)
        state.revealedRoute = route.hashCode()
        state.shownStops = setOf("a", "b")
        return state
    }

    @Test
    fun aFreshMapFitsTheRouteItIsAskedFor() {
        val state = UmwegMapState()
        state.showAll(route)
        assertEquals(UmwegMapState.Move.Fit(route), state.pending)
    }

    @Test
    fun aRestoredMapKeepsItsCameraWhenAskedForTheRouteItShowedBefore() {
        val state = shown().restored()
        assertEquals(camera, state.camera)
        state.showAll(route)
        // Nothing to refit: the restored camera is the only thing the map goes to.
        assertNull(state.pending)
    }

    @Test
    fun aRestoredMapStillFitsAnotherRoute() {
        val state = shown().restored()
        state.showAll(otherRoute)
        assertEquals(UmwegMapState.Move.Fit(otherRoute), state.pending)
    }

    @Test
    fun theRepeatIsDroppedOnlyOnce() {
        val state = shown().restored()
        state.showAll(route)
        // The same route asked for again, by hand or by the walk's end, is a real request.
        state.showAll(route)
        assertEquals(UmwegMapState.Move.Fit(route), state.pending)
    }

    @Test
    fun aRestoredMapKeepsItsCameraWhenAskedForThePlaceItCenteredOnBefore() {
        val place = LatLon(52.5, 13.4)
        val first = UmwegMapState(restoredCamera = camera)
        first.center(place)
        val state = first.restored()
        state.center(place)
        assertNull(state.pending)
        state.center(LatLon(52.6, 13.5))
        assertNotNull(state.pending)
    }

    @Test
    fun theCameraAndWhatWasDrawnInAreSaved() {
        val state = shown().restored()
        assertEquals(camera, state.camera)
        assertEquals(route.hashCode(), state.revealedRoute)
        assertEquals(setOf("a", "b"), state.shownStops)
    }

    @Test
    fun aMapThatNeverMovedSavesNoCamera() {
        val state = UmwegMapState().restored()
        assertNull(state.camera)
        assertNull(state.revealedRoute)
        assertTrue(state.shownStops.isEmpty())
    }
}
