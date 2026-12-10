package app.brokoli5191.umweg

import app.brokoli5191.umweg.gallery.GalleryLanguage
import app.brokoli5191.umweg.gallery.GalleryRenderer
import app.brokoli5191.umweg.gallery.GallerySize
import app.brokoli5191.umweg.gallery.Look

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.design.theme.Palette
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The gallery draws every screen with a phone's empty status bar and gesture bar, as window
 * insets from the first measure on. A probe goes through the renderer's own path and writes down
 * what Compose's WindowInsets said each time it was measured.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryInsetsTest {
    @get:Rule val folder = TemporaryFolder()

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun theScreensSeeTheBarsFromTheFirstMeasureOn() {
        val statusTops = mutableListOf<Int>()
        val gestureBottoms = mutableListOf<Int>()
        val look = Look(GalleryLanguage.English, Palette.Light, 1f, GallerySize.Phone)
        GalleryRenderer(app, folder.newFolder()).draw("probe", "insets", look, "phone", GallerySize.Phone.heightDp, true, {}) {
            val density = LocalDensity.current
            val status = WindowInsets.statusBars
            val gesture = WindowInsets.navigationBars
            Box(
                Modifier.fillMaxSize().layout { measurable, constraints ->
                    statusTops += status.getTop(density)
                    gestureBottoms += gesture.getBottom(density)
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                },
            )
        }
        val dp = app.resources.displayMetrics.density
        println("probe status tops: $statusTops, gesture bottoms: $gestureBottoms")
        assertTrue("never measured", statusTops.isNotEmpty())
        assertEquals("status bar at every measure", List(statusTops.size) { (24 * dp).toInt() }, statusTops)
        assertEquals("gesture bar at every measure", List(gestureBottoms.size) { (16 * dp).toInt() }, gestureBottoms)
    }
}
