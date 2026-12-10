package app.brokoli5191.umweg.core.design.map

import android.graphics.PointF
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

/**
 * A fit on a real map, MapLibre with its native part (so on a device or an emulator only): asked
 * for again while the camera rests all but there, it is not flown; with the camera far off, it
 * is. The JVM tests cover the decision itself (MovesHardlyTest, UmwegMapStateTest); this one what
 * it is made from, MapLibre's fit and projection (UmwegMapState.showsAlmost).
 *
 * Between the two fits the test moves the camera a little: MapLibre itself drops a move to
 * exactly where its camera is, which the second of two fits of the same walk would be.
 */
@RunWith(AndroidJUnit4::class)
class CameraFitTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val state = UmwegMapState()
    private lateinit var map: MapLibreMap

    /** Where the first fit put the camera. */
    private lateinit var fitted: CameraPosition

    /** The camera moves MapLibre has started since the test last moved the camera itself. */
    private var moves = 0

    @Before
    fun fitTheWalk() {
        compose.runOnUiThread { MapLibre.getInstance(compose.activity) }
        compose.setContent { UmwegTheme { UmwegMap(Modifier.fillMaxSize(), state = state) } }
        compose.runOnUiThread { state.showAll(walk) }
        awaitRest()
        compose.runOnUiThread {
            map = checkNotNull(compose.activity.window.decorView.findMapView()).readyMap()
            fitted = map.cameraPosition
            map.addOnCameraMoveStartedListener { moves++ }
        }
    }

    @Test
    fun theSameFitWithTheCameraAFewPixelsOffIsNotFlown() {
        moveBy(3f)
        val moved = compose.runOnUiThread { map.cameraPosition }
        compose.runOnUiThread { state.showAll(walk) }
        compose.waitForIdle()
        assertEquals("camera moves after the second fit", 0, compose.runOnUiThread { moves })
        assertFalse("the pen waits", compose.runOnUiThread { state.cameraBusy })
        assertEquals(moved, compose.runOnUiThread { map.cameraPosition })
    }

    @Test
    fun theSameFitWithTheCameraFarOffIsFlown() {
        moveBy(200f)
        compose.runOnUiThread { state.showAll(walk) }
        compose.waitUntil("a camera move", 5_000) { compose.runOnUiThread { moves > 0 } }
        awaitRest()
        // Back where the first fit put it.
        val off = compose.runOnUiThread {
            val now = map.projection.toScreenLocation(checkNotNull(map.cameraPosition.target))
            val then = map.projection.toScreenLocation(checkNotNull(fitted.target))
            hypot(now.x - then.x, now.y - then.y)
        }
        assertTrue("$off px from the first fit", off < 1f)
    }

    /** Moves the camera [px] to the east at once, as a hand would, and waits until it rests there. */
    private fun moveBy(px: Float) {
        compose.runOnUiThread {
            val now = map.cameraPosition
            val at = map.projection.toScreenLocation(checkNotNull(now.target))
            val target = map.projection.fromScreenLocation(PointF(at.x + px, at.y))
            map.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(now).target(target).build()))
        }
        awaitRest()
        compose.runOnUiThread { moves = 0 }
    }

    /** Waits until MapLibre says the camera rests, with no flight of the state's under way. */
    private fun awaitRest() {
        compose.waitUntil("the camera at rest", 10_000) {
            compose.runOnUiThread { state.camera != null && !state.cameraMoving && !state.cameraBusy }
        }
    }
}

private fun View.findMapView(): MapView? = when (this) {
    is MapView -> this
    is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).findMapView() }
    else -> null
}

/** The map of a view that has one already: MapLibre then hands it over at once. */
private fun MapView.readyMap(): MapLibreMap {
    var ready: MapLibreMap? = null
    getMapAsync { ready = it }
    return checkNotNull(ready) { "the map is not ready" }
}

/** 1 km north, a point every 10 m. */
private val walk = List(101) { i -> LatLon(48.2 + i * 10.0 / 111_195.0, 16.37) }
