package app.brokoli5191.umweg.core.design.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG 2 contrast of the palette (docs/SPEC.md, section 2). AA asks for 4.5:1 for body
 * text. If a check fails, adjust the token's hex value, not the threshold.
 */
class ContrastTest {
    @Test
    fun `pen on paper passes AA in both themes`() {
        forBothThemes { assertContrast("pen on paper", pen, paper) }
    }

    @Test
    fun `pen on raised paper passes AA in both themes`() {
        forBothThemes { assertContrast("pen on paperRaised", pen, paperRaised) }
    }

    @Test
    fun `ink and muted ink pass AA on paper and raised paper`() {
        forBothThemes {
            assertContrast("ink on paper", ink, paper)
            assertContrast("ink on paperRaised", ink, paperRaised)
            assertContrast("inkMuted on paper", inkMuted, paper)
            assertContrast("inkMuted on paperRaised", inkMuted, paperRaised)
        }
    }

    @Test
    fun `error ink passes AA on paper`() {
        forBothThemes { assertContrast("error on paper", error, paper) }
    }

    @Test
    fun `contrast math matches the WCAG reference values`() {
        assertTrue(contrast(Color.Black, Color.White) in 20.99..21.01)
        assertTrue(contrast(Color.White, Color.White) in 0.99..1.01)
        // #767676 on white is the classic 4.54:1 boundary case.
        assertTrue(contrast(Color(0xFF767676), Color.White) in 4.53..4.55)
    }

    private fun forBothThemes(block: UmwegColors.() -> Unit) {
        LightUmwegColors.block()
        DarkUmwegColors.block()
    }

    private fun UmwegColors.assertContrast(what: String, foreground: Color, background: Color) {
        val ratio = contrast(foreground, background)
        val theme = if (isDark) "dark" else "light"
        assertTrue("$what ($theme): %.2f:1 is below 4.5:1".format(ratio), ratio >= AA_BODY_TEXT)
    }

    companion object {
        private const val AA_BODY_TEXT = 4.5

        fun contrast(a: Color, b: Color): Double {
            val la = relativeLuminance(a)
            val lb = relativeLuminance(b)
            return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
        }

        private fun relativeLuminance(color: Color): Double {
            fun channel(c: Float): Double {
                val v = c.toDouble()
                return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
        }
    }
}
