package app.brokoli5191.umweg.core.design.theme

import app.brokoli5191.umweg.core.design.repoRoot
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** MapLibre's attribution list is written in `maplibre_blue`: the app's pen, readable in every look. */
class MapLibreColorsTest {
    private fun maplibreBlue(folder: String): String {
        val file = repoRoot.resolve("core/design/src/main/res/$folder/maplibre_colors.xml")
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("color")
        return (0 until nodes.length).map { nodes.item(it) as Element }.single { it.getAttribute("name") == "maplibre_blue" }.textContent.trim()
    }

    @Test
    fun theListIsInThePenOfTheLookAndReadableOnItsDialog() {
        // Light and dark each use their own folder's pen; grey runs in night mode and takes the dark one.
        assertEquals("@color/umweg_pen", maplibreBlue("values"))
        assertEquals("@color/umweg_pen", maplibreBlue("values-night"))
        val lists = mapOf(
            "light" to (LightUmwegColors.pen to LightUmwegColors.paperRaised),
            "dark" to (DarkUmwegColors.pen to DarkUmwegColors.paperRaised),
            "grey" to (DarkUmwegColors.pen to GreyUmwegColors.paperRaised),
        )
        for ((look, colors) in lists) {
            val ratio = ContrastTest.contrast(colors.first, colors.second)
            assertTrue("the attribution list in $look: %.2f:1".format(ratio), ratio >= 4.5)
        }
    }
}
