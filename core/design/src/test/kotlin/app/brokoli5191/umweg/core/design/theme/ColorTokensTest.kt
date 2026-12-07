package app.brokoli5191.umweg.core.design.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.brokoli5191.umweg.core.design.repoRoot
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

/** The XML colors for the window, the splash screen and platform dialogs must match the Kotlin tokens. */
class ColorTokensTest {
    private val values = readColors("values")
    private val night = readColors("values-night")

    @Test
    fun `every palette's xml colors match its tokens`() {
        for (palette in Palette.entries) {
            val prefix = "umweg_${palette.name.lowercase()}_"
            val expected = tokens(palette.colors)
            for ((name, color) in expected) assertEquals("values/$prefix$name", argb(color), values[prefix + name])
            val xml = values.keys.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }.toSet()
            val extra = if (palette == Palette.Grey) setOf("hairline") else emptySet()
            assertEquals("colors of the $palette palette", expected.keys + extra, xml)
        }
        // The grey sheets, the platform's included, are set apart by the hairline alone.
        assertEquals(argb(GreyUmwegColors.hairline), values["umweg_grey_hairline"])
    }

    @Test
    fun `Theme Umweg's colors are the light palette, and the dark one in night mode`() {
        for (name in tokens(LightUmwegColors).keys) {
            assertEquals("values/umweg_$name", "@color/umweg_light_$name", values["umweg_$name"])
            assertEquals("values-night/umweg_$name", "@color/umweg_dark_$name", night["umweg_$name"])
        }
        // Nothing else depends on the night mode: the grey palette and the splash screens must not.
        assertEquals(tokens(DarkUmwegColors).keys.map { "umweg_$it" }.toSet(), night.keys)
    }

    private fun tokens(colors: UmwegColors) = linkedMapOf(
        "paper" to colors.paper,
        "paper_raised" to colors.paperRaised,
        "ink" to colors.ink,
        "ink_muted" to colors.inkMuted,
        "pen" to colors.pen,
    )

    private fun readColors(folder: String): Map<String, String> {
        val file = repoRoot.resolve("core/design/src/main/res/$folder/umweg_colors.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("color")
        return (0 until nodes.length).associate {
            val element = nodes.item(it) as Element
            element.getAttribute("name") to element.textContent.trim().let { value -> if (value.startsWith("#")) value.uppercase() else value }
        }
    }

    /** `#RRGGBB`, or `#AARRGGBB` when not opaque, as the XML writes it. */
    private fun argb(color: Color): String {
        val value = color.toArgb()
        val alpha = value ushr 24
        return if (alpha == 0xFF) "#%06X".format(value and 0xFFFFFF) else "#%08X".format(value)
    }
}
