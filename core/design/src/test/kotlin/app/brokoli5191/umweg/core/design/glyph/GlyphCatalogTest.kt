package app.brokoli5191.umweg.core.design.glyph

import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.repoRoot
import org.junit.Assert.assertEquals
import org.junit.Test

/** [Glyph] matches the delivered files in design/glyphs/ (docs/ASSETS.md). */
class GlyphCatalogTest {
    private val svgs = repoRoot.resolve("design/glyphs").listFiles { f -> f.extension == "svg" }!!
        .associate { it.nameWithoutExtension to it.readText() }

    private val drawableNames: Map<Int, String> = R.drawable::class.java.fields.associate { it.getInt(null) to it.name }

    private fun svgName(glyph: Glyph): String = drawableNames.getValue(glyph.drawable).let {
        // importGlyphs adds the prefix unless the file already has it (glyph_notification).
        if (it in svgs) it else it.removePrefix("glyph_")
    }

    @Test
    fun everyDeliveredGlyphHasAnEntry() {
        assertEquals(svgs.keys, Glyph.entries.map(::svgName).toSet())
    }

    @Test
    fun sizesMatchTheArtwork() {
        for (glyph in Glyph.entries) {
            val viewBox = VIEW_BOX.find(svgs.getValue(svgName(glyph)))!!.groupValues[1].trim().split(Regex("[\\s,]+"))
            assertEquals(glyph.name, viewBox[2].toFloat(), glyph.size.value)
            assertEquals(glyph.name, viewBox[3].toFloat(), glyph.size.value)
        }
    }

    private companion object {
        val VIEW_BOX = Regex("""viewBox="([^"]+)"""")
    }
}
