package app.brokoli5191.umweg.feature.plan

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.route.Route
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The "try again" button of the note about places that did not load is the last thing in the
 * panel's scrolling part. Keyboard focus on it draws a whole ink ring, also under the button, where
 * the scrolling part would clip it without room after its content. "Off we go" is the control that
 * is never at a scroll edge, and gives the ring's size to compare with.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RetryRingTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val walk = Route(listOf(Here, There), lengthMeters = 3_412.0, durationSeconds = 2_478.5, maneuvers = emptyList())
    private val destination = Place("test:1", "Fairground", emptyList(), There)
    private val state = PlanUiState(
        destinationQuery = destination.name,
        destination = destination,
        route = RouteState.Ready(walk, baselineSeconds = walk.durationSeconds, note = RouteNote.PlacesFailed),
    )

    private val actions = object : PlanActions {
        override fun onQueryChange(field: PlanField, text: String) = Unit
        override fun onEditingChange(field: PlanField?) = Unit
        override fun onPlacePicked(place: Place) = Unit
        override fun onSubmit(field: PlanField) = Unit
        override fun onShowStartField() = Unit
        override fun onClearField(field: PlanField) = Unit
        override fun onNewPlan() = Unit
        override fun onDetourChange(stop: Int) = Unit
        override fun onRetry() = Unit
        override fun onMapMoved(center: LatLon, zoom: Double) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    private fun root(): Bitmap = compose.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    private fun near(p: Int, c: androidx.compose.ui.graphics.Color) =
        abs(((p shr 16) and 255) - (c.red * 255).toInt()) <= 40 &&
            abs(((p shr 8) and 255) - (c.green * 255).toInt()) <= 40 &&
            abs((p and 255) - (c.blue * 255).toInt()) <= 40

    private fun retryRingIsWhole(fontScale: Float) {
        var palette by mutableStateOf(Palette.Light)
        var rtl by mutableStateOf(false)
        lateinit var inputMode: InputModeManager
        compose.setContent {
            inputMode = LocalInputModeManager.current
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalDensity provides Density(LocalDensity.current.density, fontScale = fontScale),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                UmwegTheme(palette) { PlanScreen(state, actions, onStart = {}, onSettings = {}) }
            }
        }
        settle()
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val retry = context.getString(R.string.plan_retry).lowercase()
        val settings = context.getString(R.string.plan_settings)
        for (direction in listOf(false, true)) {
            rtl = direction
            for (look in Palette.entries) {
                palette = look
                settle()
                // The ring added by the focus: ink that was not there with the focus on the settings button instead.
                compose.onNode(hasText(retry)).requestFocus()
                settle()
                compose.onNode(hasContentDescription(settings)).requestFocus()
                settle()
                val before = root()
                compose.onNode(hasText(retry)).requestFocus()
                settle()
                val after = root()
                val b = compose.onNode(hasText(retry)).fetchSemanticsNode().boundsInRoot
                var below = 0
                for (y in b.bottom.toInt() until minOf(after.height, b.bottom.toInt() + 5 * compose.density.density.toInt())) {
                    for (x in b.left.toInt() until b.right.toInt()) {
                        if (before.getPixel(x, y) != after.getPixel(x, y) && near(after.getPixel(x, y), look.colors.ink)) below++
                    }
                }
                // A whole ring has half the button's width in ink under it at the least; a clipped one has none.
                val need = b.width.toInt() / 2
                assertTrue(
                    "$look ${if (direction) "rtl" else "ltr"} font $fontScale: $below ring pixels under the retry button, wanted $need",
                    below >= need,
                )
            }
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
    fun retryRingIsWholeOnASmallPhone() = retryRingIsWhole(1f)

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
    fun retryRingIsWholeOnASmallPhoneAtDoubleFontSize() = retryRingIsWhole(2f)

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
    fun retryRingIsWholeOnAPhone() = retryRingIsWhole(1f)

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
    fun retryRingIsWholeOnAPhoneAtDoubleFontSize() = retryRingIsWhole(2f)
}
