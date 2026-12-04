package app.brokoli5191.umweg.core.design.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.brokoli5191.umweg.core.design.repoRoot
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

/** The XML colors for the window and platform dialogs must match the Kotlin tokens. */
class ColorTokensTest {
    @Test
    fun `light xml colors match LightUmwegColors`() {
        assertSynced("values", LightUmwegColors)
    }

    @Test
    fun `night xml colors match DarkUmwegColors`() {
        assertSynced("values-night", DarkUmwegColors)
    }

    private fun assertSynced(folder: String, colors: UmwegColors) {
        val xml = readColors(folder)
        val expected = mapOf(
            "umweg_paper" to colors.paper,
            "umweg_paper_raised" to colors.paperRaised,
            "umweg_ink" to colors.ink,
            "umweg_ink_muted" to colors.inkMuted,
            "umweg_pen" to colors.pen,
        )
        assertEquals("color names in $folder", expected.keys, xml.keys)
        expected.forEach { (name, color) -> assertEquals("$folder/$name", hex(color), xml.getValue(name)) }
    }

    private fun readColors(folder: String): Map<String, String> {
        val file = repoRoot.resolve("core/design/src/main/res/$folder/umweg_colors.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("color")
        return (0 until nodes.length).associate {
            val element = nodes.item(it) as Element
            element.getAttribute("name") to element.textContent.trim().uppercase()
        }
    }

    private fun hex(color: Color) = "#%06X".format(color.toArgb() and 0xFFFFFF)
}
