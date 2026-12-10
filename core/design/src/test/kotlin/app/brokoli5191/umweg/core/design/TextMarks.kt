package app.brokoli5191.umweg.core.design

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The marks text leaves in a picture, inside [area] (px of the picture): the pixels that differ
 * clearly from the area's most common colour, its ground. Lines and pieces are read from where
 * the marks are, as drawn. A text node's own layout result is no witness: GetTextLayoutResult
 * lays the text out anew, and need not lay it out as it was drawn.
 */
internal class TextMarks(bitmap: Bitmap, area: Rect) {
    /** The area's left edge in the picture, px. */
    val left = area.left.roundToInt().coerceIn(0, bitmap.width)
    private val top = area.top.roundToInt().coerceIn(0, bitmap.height)

    /** The area's width, px; columns are counted from its left edge. */
    val width = area.right.roundToInt().coerceIn(left, bitmap.width) - left
    private val height = area.bottom.roundToInt().coerceIn(top, bitmap.height) - top
    private val pixels = IntArray(width * height).also { bitmap.getPixels(it, 0, width, left, top, width, height) }
    private val ground = pixels.asSequence().groupingBy { it }.eachCount().maxBy { it.value }.key

    private fun mark(x: Int, y: Int): Boolean {
        val p = pixels[y * width + x]
        return maxOf(abs((p shr 16 and 255) - (ground shr 16 and 255)), abs((p shr 8 and 255) - (ground shr 8 and 255)), abs((p and 255) - (ground and 255))) > MARK
    }

    /** The drawn lines, top to bottom: bands of rows with marks, between rows without. */
    val lines: List<IntRange> by lazy { runs(height, 1) { y -> (0 until width).any { mark(it, y) } } }

    /**
     * The marks of [rows], left to right, in pieces that at least [gap] empty columns keep apart:
     * with a gap of 1, letters and signs (as far as they do not touch).
     */
    fun pieces(rows: IntRange, gap: Int = 1): List<IntRange> = runs(width, gap) { x -> rows.any { mark(x, it) } }

    /** The columns of [rows] that hold marks, from the first to the last. */
    fun extent(rows: IntRange): IntRange = pieces(rows).let { it.first().first..it.last().last }

    /** The two words of a line of two, split at its widest gap: their widths, left to right, px. */
    fun halves(rows: IntRange): Pair<Int, Int> {
        val pieces = pieces(rows)
        val split = (1 until pieces.size).maxBy { pieces[it].first - pieces[it - 1].last }
        return (pieces[split - 1].last - pieces.first().first + 1) to (pieces.last().last - pieces[split].first + 1)
    }

    /**
     * Whether [piece] of the line [rows] is a full stop: a small mark that keeps to the lower
     * half of the line, where a letter reaches higher.
     */
    fun isStop(piece: IntRange, rows: IntRange): Boolean {
        val marked = rows.filter { y -> piece.any { mark(it, y) } }
        val lineHeight = rows.last - rows.first + 1
        return piece.last - piece.first + 1 < lineHeight / 3 && marked.first() > rows.first + lineHeight / 2
    }

    /**
     * Which edge the lines of a paragraph keep to: "left" or "right" when its lines start or end
     * within [tolerance] px of each other there and spread at least three times as far at the
     * other edge, else "neither".
     */
    fun flushEdge(tolerance: Int = 3): String {
        val extents = lines.map(::extent)
        val lefts = extents.map { it.first }
        val rights = extents.map { it.last }
        val leftSpread = lefts.max() - lefts.min()
        val rightSpread = rights.max() - rights.min()
        return when {
            leftSpread <= tolerance && rightSpread >= 3 * tolerance -> "left"
            rightSpread <= tolerance && leftSpread >= 3 * tolerance -> "right"
            else -> "neither (line starts $lefts, ends $rights px)"
        }
    }

    private companion object {
        /** How far a channel must differ from the ground to be a mark; antialiased edges below it are ground. */
        const val MARK = 96

        /** The runs of indices below [size] where [on] holds, joined across fewer than [gap] indices where it does not. */
        fun runs(size: Int, gap: Int, on: (Int) -> Boolean): List<IntRange> {
            val runs = mutableListOf<IntRange>()
            var start = -1
            var end = -1
            for (i in 0 until size) {
                if (!on(i)) continue
                if (start >= 0 && i - end - 1 < gap) {
                    end = i
                } else {
                    if (start >= 0) runs += start..end
                    start = i
                    end = i
                }
            }
            if (start >= 0) runs += start..end
            return runs
        }
    }
}

/** The marks inside [bounds] (px, in the root) of what the root draws now. */
internal fun ComposeContentTestRule.marks(bounds: Rect): TextMarks =
    TextMarks(onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false), bounds)
