package app.brokoli5191.umweg.core.design.font

import android.content.Context
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.design.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The hand font's digits are proportional, so "11" and "1887" set like words; the OpenType feature
 * tnum swaps in tabular forms of one width for numbers that change in place (docs/SPEC.md, section
 * Font). Measured with Android's own text shaping (native graphics) and the font as the app packages
 * it, so this fails if the platform stops applying the feature, not only if the font loses it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TabularFiguresTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Width in font units: 1000 px per em. */
    private fun width(text: String, features: String? = null): Float = Paint().run {
        typeface = context.resources.getFont(R.font.hand_regular)
        textSize = 1000f
        fontFeatureSettings = features
        measureText(text)
    }

    @Test
    fun `with tnum 1111 and 8888 are equally wide`() {
        assertEquals(width("8888", TABULAR), width("1111", TABULAR), TOLERANCE)
        // Digits alone are shaped as script Common (GSUB script DFLT); after letters in one word, as
        // Latin (latn).
        assertEquals(width("km8888", TABULAR), width("km1111", TABULAR), TOLERANCE)
        val digits = ('0'..'9').associateWith { width("$it", TABULAR) }
        assertTrue("one width for every digit: $digits", digits.values.max() - digits.values.min() < TOLERANCE)
    }

    @Test
    fun `without tnum 1111 is narrower and the digits are proportional`() {
        // The 1 is drawn with a long flag, so in this font it is no narrower than the 8: proportional
        // here means the room tnum puts around it is gone.
        assertTrue(width("1111") < width("1111", TABULAR) - 100f)
        assertTrue(abs(width("1111") - width("8888")) > 50f)
        val digits = ('0'..'9').associateWith { width("$it") }
        assertTrue("the digits differ in width: $digits", digits.values.max() - digits.values.min() > 50f)
    }

    @Test
    fun `tnum changes the digits only`() {
        val text = "km · min, +:–"
        assertEquals(width(text), width(text, TABULAR), TOLERANCE)
    }

    private companion object {
        /** As the walk banner asks for it (feature/navigate). */
        const val TABULAR = "tnum"
        const val TOLERANCE = 0.5f
    }
}
