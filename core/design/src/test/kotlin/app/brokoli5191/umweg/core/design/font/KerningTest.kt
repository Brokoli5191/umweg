package app.brokoli5191.umweg.core.design.font

import android.content.Context
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.design.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The hand font kerns pairs of letters and punctuation next to letters (GPOS kern, docs/SPEC.md,
 * section Font), so "zu Fuß" no longer reads "zu F uß"; digits are not kerned. Measured with
 * Android's own text shaping (native graphics) and the font as the app packages it, as in
 * [TabularFiguresTest]: the platform applies kern by default, "'kern' 0" turns it off.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class KerningTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val hand: Typeface by lazy { context.resources.getFont(R.font.hand_regular) }

    /** 1000 px per em, so lengths are in font units. */
    private fun paint(features: String? = null) = Paint().apply {
        typeface = hand
        textSize = 1000f
        fontFeatureSettings = features
    }

    private fun width(text: String, features: String? = null): Float = paint(features).measureText(text)

    @Test
    fun `Fo Fu and To are kerned`() {
        // with "Fü" and "rj" from "zu Fuß", "Fountain" and "Fünfzigerjahren" on the stop sheet
        for (pair in listOf("Fo", "Fu", "To", "Fü", "rj")) {
            val kerned = width(pair)
            val plain = width(pair, NO_KERN)
            assertTrue("$pair: $kerned with kerning, $plain without", kerned < plain - 50f)
        }
    }

    @Test
    fun `digits are not kerned`() {
        for (a in '0'..'9') {
            for (b in '0'..'9') {
                assertEquals("$a$b", width("$a$b", NO_KERN), width("$a$b"), TOLERANCE)
                assertEquals("$a$b tabular", width("$a$b", "$TABULAR, $NO_KERN"), width("$a$b", TABULAR), TOLERANCE)
            }
        }
        // nor next to the letters and marks that are kerned
        for (text in listOf("T1", "V4", "Y7", "F1", "1T", "7.", "4,", "(1)", "„1“", "-7", "r1")) {
            assertEquals(text, width(text, NO_KERN), width(text), TOLERANCE)
        }
    }

    @Test
    fun `kerned pairs keep their ink apart`() {
        val p = paint()
        // the first glyph's ink grown by MIN_DISTANCE: a stroke twice as wide, round, over the fill
        val grow = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 2 * MIN_DISTANCE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }

        fun overlap(first: String, second: String, x: Float): Boolean {
            val a = outline(p, first, 0f)
            val b = outline(p, second, x)
            assertFalse("no outline for $first$second", a.isEmpty || b.isEmpty)
            val near = Path()
            grow.getFillPath(a, near)
            near.op(a, Path.Op.UNION)
            near.op(b, Path.Op.INTERSECT)
            return !near.isEmpty
        }

        for (pair in RISKY) {
            val first = pair.substring(0, 1)
            val second = pair.substring(1)
            val x = p.measureText(pair) - p.measureText(second) // first advance plus the kern
            assertTrue("$pair is kerned", abs(width(pair) - width(pair, NO_KERN)) > TOLERANCE)
            assertFalse("$pair: ink closer than $MIN_DISTANCE units", overlap(first, second, x))
        }
        // the check itself sees ink that comes too close
        assertTrue(overlap("T", "o", p.measureText("T") - 400f))
    }

    private fun outline(p: Paint, text: String, x: Float): Path =
        Path().also { p.getTextPath(text, 0, text.length, x, 0f, it) }

    private companion object {
        const val NO_KERN = "'kern' 0"
        const val TABULAR = "tnum"
        const val TOLERANCE = 0.5f

        /** refine.py keeps kerned ink this far apart (KERN_MIN_DIST). */
        const val MIN_DISTANCE = 50f

        /**
         * Pairs where kerning could make ink meet: F P T V W Y L r f t E K N S before letters,
         * accented ones, j and periods; quotes and dashes; the letters the kerning opens because
         * their marks overhang (był, Řím, Rīga, ŝipo, früher).
         */
        val RISKY = (
            "Fa Fe Fo Fu Fä Fö Fü Fj Fr Fy F. F, Pj P. P, Ta Tä Te To Tö Tu Tü Tr Ty Tj T. T, T- -T Ťo " +
                "Va Vä Ve Vo Vö Vu Vü Vj V. V, Wa Wä We Wo Wö Wu Wü Wj W. W, Ya Yä Ye Yo Yö Yu Yü Yj Y. Y, " +
                "LT LV LW LY L’ L' r. r, rj fj tj Ej Kt Lt St et at ht „T „V „W „Y ‚T -D E- Ea Ee Eo Nä Nü " +
                "ył Ří Rī ŝi üh"
            ).split(" ")
    }
}
