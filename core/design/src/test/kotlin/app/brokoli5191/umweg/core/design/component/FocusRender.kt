package app.brokoli5191.umweg.core.design.component

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.requestFocus
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** What keyboard focus on one control changed in the picture, in pixels. */
internal class FocusDelta(
    /** Pixels that are ink in the focused render and were not before: the ring. */
    val inkAdded: Int,
    /**
     * Changed pixels of the control itself: for a round one, any inside its circle; for a pill,
     * any that were not paper before (pen line, label), in its bounds. Must be none.
     */
    val damaged: Int,
    /** The ring's pixels in the strip above, below, left of and right of the control's centre. */
    val inkPerSide: List<Int>,
)

/**
 * Renders [target] with focus on [far] and with focus on [target] (keyboard mode must be on
 * already) and compares the two within [margin] px around the target's bounds.
 */
internal fun ComposeContentTestRule.focusDelta(
    target: () -> SemanticsNodeInteraction,
    far: () -> SemanticsNodeInteraction,
    ink: Color,
    paper: Color,
    margin: Int,
    round: Boolean = false,
): FocusDelta {
    fun root(): Bitmap = onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
    fun settle() {
        waitForIdle()
        mainClock.advanceTimeBy(2_000)
        waitForIdle()
    }
    far().requestFocus()
    settle()
    val before = root()
    target().requestFocus()
    settle()
    val after = root()
    val b = target().fetchSemanticsNode().boundsInRoot
    val left = b.left.toInt()
    val top = b.top.toInt()
    val right = b.right.toInt()
    val bottom = b.bottom.toInt()
    fun near(p: Int, c: Color) =
        abs(((p shr 16) and 255) - (c.red * 255).toInt()) <= 24 &&
            abs(((p shr 8) and 255) - (c.green * 255).toInt()) <= 24 &&
            abs((p and 255) - (c.blue * 255).toInt()) <= 24
    var inkAdded = 0
    var damaged = 0
    val side = IntArray(4)
    for (y in max(0, top - margin) until min(before.height, bottom + margin)) {
        for (x in max(0, left - margin) until min(before.width, right + margin)) {
            val was = before.getPixel(x, y)
            val now = after.getPixel(x, y)
            if (was == now) continue
            val cx = x + 0.5f - (left + right) / 2f
            val cy = y + 0.5f - (top + bottom) / 2f
            val own = if (round) {
                cx * cx + cy * cy < (right - left) * (right - left) / 4f - (right - left)
            } else {
                x in left until right && y in top until bottom && !near(was, paper)
            }
            if (own) damaged++
            if (!near(now, ink)) continue
            inkAdded++
            // The side by the larger offset, scaled by the box so a wide pill's ends count as its sides.
            val i = if (abs(cy) * (right - left) > abs(cx) * (bottom - top)) (if (cy < 0) 0 else 1) else (if (cx < 0) 2 else 3)
            side[i]++
        }
    }
    return FocusDelta(inkAdded, damaged, side.toList())
}

/** The asserts the focus tests share: a closed ink ring round the control, nothing of its own ink changed. */
internal fun assertInkRing(what: String, delta: FocusDelta, perimeterDp: Float, density: Float) {
    // At least 1 dp of ink all the way round (the ring is 2 dp wide, and part of it is anti-aliased).
    val need = (perimeterDp * density * density).toInt()
    org.junit.Assert.assertTrue("$what: ${delta.inkAdded} ink pixels added, wanted at least $need", delta.inkAdded >= need)
    org.junit.Assert.assertEquals("$what: focus changed pixels of the pen line, label or fill", 0, delta.damaged)
    org.junit.Assert.assertTrue("$what: ink on every side ${delta.inkPerSide}", delta.inkPerSide.all { it >= 8 })
}
