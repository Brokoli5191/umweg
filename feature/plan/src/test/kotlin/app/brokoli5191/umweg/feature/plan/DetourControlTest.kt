package app.brokoli5191.umweg.feature.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The labels and the thumb of the detour slider. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class DetourControlTest {
    @get:Rule
    val compose = createComposeRule()

    private val resources get() = RuntimeEnvironment.getApplication().resources

    private fun text(id: Int) = resources.getString(id)

    private fun setContent(fontScale: Float, palette: Palette = Palette.Light, onColors: (Color) -> Unit = {}) {
        compose.setContent {
            UmwegTheme(palette) {
                onColors(UmwegTheme.colors.paperRaised)
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = fontScale)) {
                    Box(Modifier.width(320.dp)) { DetourControl(selected = 0, onSelectedChange = {}) }
                }
            }
        }
    }

    @Test
    fun theTwoLabelsKeepASpaceBetweenThemAtTheLargestFont() {
        setContent(fontScale = 2f)
        val start = compose.onNodeWithText(text(R.string.detour_direct), useUnmergedTree = true).getBoundsInRoot()
        val end = compose.onNodeWithText(text(R.string.detour_long_way), useUnmergedTree = true).getBoundsInRoot()
        assertTrue("start ends at ${start.right}, end begins at ${end.left}", end.left >= start.right + 16.dp)
    }

    @Test
    @Config(qualifiers = "de-w360dp-h640dp")
    fun theGermanEndLabelIsLowercaseLikeTheHeadingAboveIt() {
        setContent(fontScale = 1f)
        compose.onNodeWithText("auf umwegen", useUnmergedTree = true).assertExists()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-night")
    fun theRingAroundTheThumbIsInTheColourOfThePanelItSitsOn() {
        var surface = Color.Unspecified
        setContent(fontScale = 1f, palette = Palette.Dark) { surface = it }
        val bounds = compose.onNodeWithContentDescription(text(R.string.detour_control)).getBoundsInRoot()
        val image = compose.onNodeWithContentDescription(text(R.string.detour_control)).captureToImage().asAndroidBitmap()
        val density = resources.displayMetrics.density
        // The thumb sits at the start of the track; its ring reaches 11 dp from its centre, the thumb 8 dp: 9.5 dp above the centre is ring.
        val x = ((InkSliderEnd) * density).toInt()
        val y = (bounds.height.value / 2 * density - 9.5f * density).toInt()
        assertEquals(surface.toArgb(), image.getPixel(x, y))
    }

    private companion object {
        /** dp from the slider's start to the thumb's centre at the first stop (InkSliderDefaults.EndMargin). */
        const val InkSliderEnd = 18f
    }
}
