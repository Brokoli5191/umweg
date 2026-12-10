package app.brokoli5191.umweg

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.gallery.GalleryLanguage
import app.brokoli5191.umweg.gallery.GalleryRenderer
import app.brokoli5191.umweg.gallery.GallerySize
import app.brokoli5191.umweg.gallery.Look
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
 * The gallery draws every screen with a phone's empty status bar (24 dp) and gesture bar (16 dp)
 * as window insets, from the first measure on, as a phone does. Robolectric dispatches insets of
 * its own, none, on a window's first traversal; a probe that goes through the renderer's own path
 * writes down what Compose's WindowInsets said each time it was measured:
 *
 * - the activity's window: both bars, at every measure;
 * - a bottom sheet (material3's ModalBottomSheet, a window of its own that fills the screen under
 *   the bars): both bars, as on a phone;
 * - a dialog (Compose's Dialog, a window that fits between the bars): none, as on a phone.
 *
 * One test on purpose, as in GalleryScreenshots: a second test that composes would not see its
 * dialog or sheet open.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryInsetsTest {
    @get:Rule val folder = TemporaryFolder()

    private val app: Application = ApplicationProvider.getApplicationContext()

    /** Status bar top and gesture bar bottom, in px, as measured. */
    private class Measured {
        val statusTops = mutableListOf<Int>()
        val gestureBottoms = mutableListOf<Int>()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun windowsSeeTheBarsAPhoneGivesThem() {
        val activity = Measured()
        val dialog = Measured()
        val sheet = Measured()
        val look = Look(GalleryLanguage.English, Palette.Light, 1f, GallerySize.Phone)
        GalleryRenderer(app, folder.newFolder()).draw("probe", "insets", look, "phone", GallerySize.Phone.heightDp, true, {}) {
            Probe(activity, Modifier.fillMaxSize())
            Dialog(onDismissRequest = {}) { Probe(dialog, Modifier.size(100.dp)) }
            ModalBottomSheet(onDismissRequest = {}, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                Probe(sheet, Modifier.size(100.dp))
            }
        }
        val density = app.resources.displayMetrics.density
        val status = (24 * density).toInt()
        val gesture = (16 * density).toInt()
        for ((name, measured) in listOf("activity" to activity, "sheet" to sheet)) {
            assertTrue("$name was never measured", measured.statusTops.isNotEmpty())
            assertEquals("$name: status bar at every measure", List(measured.statusTops.size) { status }, measured.statusTops)
            assertEquals("$name: gesture bar at every measure", List(measured.gestureBottoms.size) { gesture }, measured.gestureBottoms)
        }
        assertTrue("the dialog was never measured", dialog.statusTops.isNotEmpty())
        assertEquals("dialog: no status bar", List(dialog.statusTops.size) { 0 }, dialog.statusTops)
        assertEquals("dialog: no gesture bar", List(dialog.gestureBottoms.size) { 0 }, dialog.gestureBottoms)
    }

    @Composable
    private fun Probe(into: Measured, modifier: Modifier) {
        val density = LocalDensity.current
        val status = WindowInsets.statusBars
        val gesture = WindowInsets.navigationBars
        Box(
            modifier.layout { measurable, constraints ->
                into.statusTops += status.getTop(density)
                into.gestureBottoms += gesture.getBottom(density)
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            },
        )
    }
}
