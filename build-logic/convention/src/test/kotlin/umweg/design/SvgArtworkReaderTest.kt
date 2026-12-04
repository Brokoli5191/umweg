package umweg.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SvgArtworkReaderTest {
    private fun svg(body: String, viewBox: String = "0 0 24 24") =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="$viewBox" width="24" height="24">$body</svg>"""

    @Test
    fun `reads a single filled path`() {
        val art = SvgArtworkReader.read(svg("""<path fill="#000" d="M1 1 2 2Z"/>"""))
        assertEquals("#000000", art.color)
        assertEquals(listOf(SvgPath("M1 1 2 2Z", evenOdd = false)), art.paths)
        assertEquals(24f, art.width)
    }

    @Test
    fun `unfilled paths default to black and inherit a group fill`() {
        assertEquals("#000000", SvgArtworkReader.read(svg("""<path d="M1 1Z"/>""")).color)
        assertEquals("#2236C4", SvgArtworkReader.read(svg("""<g fill="#2236c4"><path d="M1 1Z"/></g>""")).color)
    }

    @Test
    fun `strokes are rejected`() {
        assertRejected("strokes", svg("""<path stroke="#000" fill="none" d="M1 1 2 2"/>"""))
        assertRejected("strokes", svg("""<path stroke-width="2" d="M1 1 2 2"/>"""))
    }

    @Test
    fun `more than one color is rejected`() {
        assertRejected("2 colors", svg("""<path fill="#000" d="M1 1Z"/><path fill="#f00" d="M2 2Z"/>"""))
    }

    @Test
    fun `gradients, bitmaps, text and transparency are rejected`() {
        assertRejected("plain color", svg("""<path fill="url(#g)" d="M1 1Z"/>"""))
        assertRejected("<image>", svg("""<image href="a.png"/>"""))
        assertRejected("<text>", svg("""<text>a</text>"""))
        assertRejected("opacity", svg("""<path opacity="0.5" d="M1 1Z"/>"""))
        assertRejected("transform", svg("""<g transform="scale(2)"><path d="M1 1Z"/></g>"""))
    }

    @Test
    fun `writer emits a vector drawable that keeps the viewport`() {
        val art = SvgArtworkReader.read(svg("""<path fill="#000" fill-rule="evenodd" d="M1 1Z"/>""", "0 -24 24 24"))
        val xml = VectorDrawableWriter.write(art, "#FF000000", autoMirrored = true, source = "x.svg")
        assertTrue(xml, xml.contains("""android:viewportWidth="24""""))
        assertTrue(xml, xml.contains("""android:autoMirrored="true""""))
        assertTrue(xml, xml.contains("""<group android:translateX="0" android:translateY="24">"""))
        assertTrue(xml, xml.contains("""android:fillType="evenOdd""""))
    }

    private fun assertRejected(reason: String, xml: String) {
        val e = assertThrows(SvgArtworkException::class.java) { SvgArtworkReader.read(xml) }
        assertTrue("expected '$reason' in '${e.message}'", e.message!!.contains(reason))
    }
}
