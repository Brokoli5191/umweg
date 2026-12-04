package app.brokoli5191.umweg.core.design.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapStylesTest {
    private val style = """
        {"version": 8,
         "metadata": {"umweg:attribution": "© Tiles © Data", "umweg:tilesBaseUrl": "https://tiles.example.org"},
         "sources": {"openmaptiles": {"type": "vector", "url": "https://tiles.example.org/planet"}},
         "glyphs": "https://tiles.example.org/fonts/{fontstack}/{range}.pbf",
         "layers": []}
    """.trimIndent()

    @Test
    fun `attribution comes from the style metadata`() {
        assertEquals("© Tiles © Data", MapStyles.parse(style, "https://tiles.example.org").attribution)
    }

    @Test
    fun `same origin leaves the style untouched`() {
        assertEquals(style, MapStyles.parse(style, "https://tiles.example.org/").json)
    }

    @Test
    fun `configured origin replaces the recorded one`() {
        val json = MapStyles.parse(style, "https://tiles.self-hosted.test").json
        assertTrue(json.contains("\"https://tiles.self-hosted.test/planet\""))
        assertTrue(json.contains("\"https://tiles.self-hosted.test/fonts/{fontstack}/{range}.pbf\""))
        assertTrue(!json.contains("tiles.example.org/planet"))
    }
}
