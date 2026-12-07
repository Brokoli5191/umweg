package app.brokoli5191.umweg.core.design.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleDefaults
import androidx.compose.material3.RippleThemeConfiguration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The ripple takes its pressed color from the content color, which nothing sets outside a Surface,
 * and its focus ring from the color scheme.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ContentColorTest {
    @get:Rule
    val compose = createComposeRule()

    private class Seen(
        val content: Color,
        val ink: Color,
        val paper: Color,
        val outer: Color,
        val inner: Color,
        val config: RippleThemeConfiguration,
    )

    /** All three palettes in one composition (a rule sets its content once). */
    private fun seeAll(): Map<Palette, Seen> {
        val seen = mutableMapOf<Palette, Seen>()
        compose.setContent {
            Column {
                for (palette in Palette.entries) {
                    UmwegTheme(palette) {
                        seen[palette] = Seen(
                            content = LocalContentColor.current,
                            ink = UmwegTheme.colors.ink,
                            paper = UmwegTheme.colors.paper,
                            outer = MaterialTheme.colorScheme.secondary,
                            inner = MaterialTheme.colorScheme.onSecondary,
                            config = LocalRippleThemeConfiguration.current,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        return seen
    }

    @Test
    fun theContentColorIsInkInEveryPalette() {
        val seen = seeAll()
        assertEquals(Palette.entries.size, seen.size)
        for ((palette, s) in seen) assertEquals("$palette", s.ink, s.content)
    }

    @Test
    fun focusDrawsARingThatContrastsWithThePaperInEveryPalette() {
        for ((palette, s) in seeAll()) {
            assertEquals("$palette", RippleDefaults.InsetFocusRingThemeConfiguration, s.config)
            assertTrue("$palette ring against paper", contrast(s.outer, s.paper) >= 3.0)
            assertTrue("$palette ring against its inner line", contrast(s.outer, s.inner) >= 3.0)
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun luminance(c: Color): Double {
        fun lin(v: Float): Double = v.toDouble().let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
        return 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    }
}
