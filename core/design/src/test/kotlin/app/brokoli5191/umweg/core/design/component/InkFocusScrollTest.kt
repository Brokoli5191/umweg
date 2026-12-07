package app.brokoli5191.umweg.core.design.component

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A ringed control that keyboard focus scrolls to the edge of a scrolling area shows its whole
 * ring there: the area is scrolled by the ring's outset as well, not only by the control's bounds
 * (a scrolling area clips at its viewport, and would cut the ring flat).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class InkFocusScrollTest {
    @get:Rule
    val compose = createComposeRule()

    private val count = 12

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    private fun root(): Bitmap = compose.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)

    private fun ink(p: Int, c: Color) =
        abs(((p shr 16) and 255) - (c.red * 255).toInt()) <= 24 &&
            abs(((p shr 8) and 255) - (c.green * 255).toInt()) <= 24 &&
            abs((p and 255) - (c.blue * 255).toInt()) <= 24

    /** Ring pixels in the strip of [strip] px above or below the bounds of the node tagged [tag], over its width. */
    private fun ringBeyond(tag: String, color: Color, below: Boolean, strip: Int): Int {
        val image = root()
        val b = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val ys = if (below) b.bottom.toInt() until (b.bottom.toInt() + strip) else (b.top.toInt() - strip) until b.top.toInt()
        var n = 0
        for (y in ys) for (x in b.left.toInt() until b.right.toInt()) if (ink(image.getPixel(x, y), color)) n++
        return n
    }

    private var palette by mutableStateOf(Palette.Light)

    private fun setUp(round: Boolean) {
        lateinit var inputMode: InputModeManager
        compose.setContent {
            inputMode = LocalInputModeManager.current
            UmwegTheme(palette) {
                Box(Modifier.background(UmwegTheme.colors.paper).padding(vertical = 24.dp).size(width = 411.dp, height = 300.dp)) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp)) {
                        repeat(count) { i ->
                            val gap = Modifier.padding(bottom = 40.dp)
                            if (round) {
                                val interactions = remember { MutableInteractionSource() }
                                Box(
                                    gap
                                        .size(48.dp)
                                        .testTag("item$i")
                                        .inkFocusRing(interactions, UmwegTheme.colors.ink, InkFocusShape.Circle)
                                        .selectable(false, interactionSource = interactions, indication = InkPressIndication, onClick = {}),
                                )
                            } else {
                                InkButton("item $i", onClick = {}, seed = i, modifier = gap.testTag("item$i"))
                            }
                        }
                    }
                }
            }
        }
        settle()
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
    }

    private fun check(round: Boolean) {
        setUp(round)
        val what = if (round) "round" else "pill"
        // The ring is 2 dp (4 px) wide: a round control's has a bow of about 90 px under it, a pill's more; a cut-off ring has none.
        val need = 50
        for (look in Palette.entries) {
            palette = look
            settle()
            val color = look.colors.ink
            // From the top, the page scrolls a control below the fold to the bottom edge; from the end, one above the fold to the top edge.
            compose.onNodeWithTag("item0").requestFocus()
            settle()
            compose.onNodeWithTag("item7").requestFocus()
            settle()
            val atBottom = ringBeyond("item7", color, below = true, strip = 8)
            compose.onNodeWithTag("item${count - 1}").requestFocus()
            settle()
            compose.onNodeWithTag("item5").requestFocus()
            settle()
            val atTop = ringBeyond("item5", color, below = false, strip = 8)
            assertTrue("$look $what: $atBottom ring pixels below the control at the bottom edge, wanted $need", atBottom >= need)
            assertTrue("$look $what: $atTop ring pixels above the control at the top edge, wanted $need", atTop >= need)
        }
    }

    @Test
    fun aPillShowsItsWholeRingAtBothEdgesOfAScrollingArea() = check(round = false)

    @Test
    fun aRoundControlShowsItsWholeRingAtBothEdgesOfAScrollingArea() = check(round = true)
}
