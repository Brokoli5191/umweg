package app.brokoli5191.umweg.core.design.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import app.brokoli5191.umweg.core.design.map.MapAttributionColors
import app.brokoli5191.umweg.core.design.repoRoot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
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
    fun `error ink passes AA on paper and raised paper`() {
        forBothThemes {
            assertContrast("error on paper", error, paper)
            // Error text also shows on sheets and cards.
            assertContrast("error on paperRaised", error, paperRaised)
        }
    }

    @Test
    fun `the dim pen of the direct route reaches 3 to 1 on paper`() {
        // WCAG 2.1 SC 1.4.11: graphics needed to understand the content.
        forBothThemes { assertContrast("penDim on paper", penDim, paper, AA_GRAPHICS) }
    }

    @Test
    fun `the map attribution passes AA over every color of its map style`() {
        for ((colors, file) in listOf(LightUmwegColors to "paper", DarkUmwegColors to "night")) {
            val tiles = styleColors(file)
            assertTrue("no colors found in $file.json", tiles.size > 5)
            for (tile in tiles) {
                // The tiles are opaque, the backdrop lets a little of them through.
                val behind = MapAttributionColors.backdrop(colors).compositeOver(tile)
                colors.assertContrast("attribution over #%06X".format(tile.toArgb() and 0xFFFFFF), MapAttributionColors.text(colors), behind)
            }
        }
    }

    @Test
    fun `contrast math matches the WCAG reference values`() {
        assertTrue(contrast(Color.Black, Color.White) in 20.99..21.01)
        assertTrue(contrast(Color.White, Color.White) in 0.99..1.01)
        // #767676 on white is the classic 4.54:1 boundary case.
        assertTrue(contrast(Color(0xFF767676), Color.White) in 4.53..4.55)
    }

    /** Every plain `#rrggbb` color a map style paints with: the colors the attribution can sit on. */
    private fun styleColors(name: String): Set<Color> {
        val style = Json.parseToJsonElement(repoRoot.resolve("app/src/main/assets/styles/$name.json").readText()).jsonObject
        val colors = mutableSetOf<Color>()
        fun collect(element: JsonElement) {
            when (element) {
                is JsonPrimitive -> if (element.isString && HEX.matches(element.content)) colors += Color(0xFF000000L or element.content.drop(1).toLong(16))
                is JsonArray -> element.forEach(::collect)
                is JsonObject -> element.values.forEach(::collect)
            }
        }
        for (layer in style.getValue("layers").jsonArray) {
            val paint = layer.jsonObject["paint"]?.jsonObject ?: continue
            for (property in PAINTED_COLORS) paint[property]?.let(::collect)
        }
        return colors
    }

    private fun forBothThemes(block: UmwegColors.() -> Unit) {
        LightUmwegColors.block()
        DarkUmwegColors.block()
    }

    private fun UmwegColors.assertContrast(what: String, foreground: Color, background: Color, minimum: Double = AA_BODY_TEXT) {
        val ratio = contrast(foreground, background)
        val theme = if (isDark) "dark" else "light"
        assertTrue("$what ($theme): %.2f:1 is below %.1f:1".format(ratio, minimum), ratio >= minimum)
    }

    companion object {
        private const val AA_BODY_TEXT = 4.5
        private const val AA_GRAPHICS = 3.0
        private val HEX = Regex("#[0-9a-fA-F]{6}")
        private val PAINTED_COLORS = listOf("background-color", "fill-color", "line-color")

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
