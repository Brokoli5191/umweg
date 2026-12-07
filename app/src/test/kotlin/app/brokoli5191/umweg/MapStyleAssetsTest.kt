package app.brokoli5191.umweg

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the shipped basemap styles against docs/SPEC.md, section 3. */
class MapStyleAssetsTest {
    private val styles = listOf("paper", "night", "grey").associateWith {
        Json.parseToJsonElement(repoRoot.resolve("app/src/main/assets/styles/$it.json").readText()).jsonObject
    }

    @Test
    fun `styles are MapLibre v8 styles on the basemap source only`() {
        styles.forEach { (name, style) ->
            assertEquals(name, 8, style.getValue("version").jsonPrimitive.content.toInt())
            assertEquals(name, setOf("openmaptiles"), style.getValue("sources").jsonObject.keys)
        }
    }

    @Test
    fun `no POI icons, sprites or default camera`() {
        styles.forEach { (name, style) ->
            assertFalse("$name has a sprite", "sprite" in style)
            listOf("center", "zoom", "bearing", "pitch").forEach { assertFalse("$name sets $it", it in style) }
            layers(style).forEach { layer ->
                val layout = layer["layout"]?.jsonObject.orEmpty()
                assertFalse("$name/${layer.id} has an icon", "icon-image" in layout)
            }
        }
    }

    @Test
    fun `every label uses the app language with the local name as fallback`() {
        val expected = Json.parseToJsonElement("""["coalesce", ["get", "name:en"], ["get", "name"]]""")
        styles.forEach { (name, style) ->
            val symbols = layers(style).filter { it.type == "symbol" }
            assertTrue("$name has no labels", symbols.isNotEmpty())
            symbols.forEach { assertEquals("$name/${it.id}", expected, it.getValue("layout").jsonObject["text-field"]) }
        }
    }

    @Test
    fun `attribution and tile origin are recorded`() {
        styles.forEach { (name, style) ->
            val metadata = style.getValue("metadata").jsonObject
            assertEquals(
                name,
                "© OpenMapTiles © OpenStreetMap contributors",
                metadata.getValue("umweg:attribution").jsonPrimitive.content,
            )
            val origin = metadata.getValue("umweg:tilesBaseUrl").jsonPrimitive.content
            assertTrue(name, allStrings(style).filter { it.startsWith("http") }.all { it.startsWith(origin) })
        }
    }

    @Test
    fun `backgrounds use the specified paper, night and black colors`() {
        assertEquals("#F3EFE2", backgroundColor("paper"))
        assertEquals("#15161B", backgroundColor("night"))
        assertEquals("#000000", backgroundColor("grey"))
    }

    @Test
    fun `the grey map paints in greys only`() {
        val strings = layers(styles.getValue("grey")).flatMap { layer ->
            layer["paint"]?.jsonObject.orEmpty().filterKeys { it.endsWith("-color") }.values.flatMap(::allStrings)
        }
        assertTrue("colors other than #rrggbb", strings.none { it.startsWith("hsl") || it.startsWith("rgb") })
        val painted = strings.filter { it.startsWith("#") }
        assertTrue(painted.isNotEmpty())
        for (color in painted) {
            val (r, g, b) = color.drop(1).chunked(2)
            assertTrue("$color is not a grey", r == g && g == b)
        }
    }

    @Test
    fun `the grey map keeps the colors of its palette, not a faded copy`() {
        // A layer positron fades with opacity would be painted lighter or darker than its grey.
        val faded = listOf(
            "landuse_residential" to "fill-opacity",
            "landcover_wood" to "fill-opacity",
            "highway_path" to "line-opacity",
            "highway_minor" to "line-opacity",
        )
        val byId = layers(styles.getValue("grey")).associateBy { it.id }
        for ((id, property) in faded) {
            assertEquals(id, "1", byId.getValue(id).getValue("paint").jsonObject.getValue(property).jsonPrimitive.content)
        }
    }

    @Test
    fun `in grey the water is drawn over the blocks, parks and wood, so that none hides it`() {
        val ids = layers(styles.getValue("grey")).map { it.id }
        val water = ids.indexOf("water")
        for (area in listOf("landuse_residential", "park", "landcover_wood")) {
            assertTrue("$area is drawn after the water", ids.indexOf(area) in 0 until water)
        }
    }

    @Test
    fun `the grey map has no color the white route would not stand out on`() {
        // 7:1 against white. The route, the glyphs and the position marker are white.
        val painted = layers(styles.getValue("grey")).filter { it.type != "symbol" }.flatMap { layer ->
            layer["paint"]?.jsonObject.orEmpty().filterKeys { it.endsWith("-color") }.values.flatMap(::allStrings)
        }.filter { it.startsWith("#") }.toSet()
        for (color in painted) {
            val c = color.substring(1, 3).toInt(16) / 255.0
            val y = if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
            assertTrue("$color: white on it is %.2f:1".format(1.05 / (y + 0.05)), 1.05 / (y + 0.05) >= 7.0)
        }
    }

    private fun backgroundColor(name: String): String =
        layers(styles.getValue(name)).single { it.type == "background" }
            .getValue("paint").jsonObject.getValue("background-color").jsonPrimitive.content

    private fun layers(style: JsonObject) = style.getValue("layers").jsonArray.map { it.jsonObject }

    private val JsonObject.id get() = getValue("id").jsonPrimitive.content
    private val JsonObject.type get() = getValue("type").jsonPrimitive.content

    private fun allStrings(element: JsonElement): List<String> = when (element) {
        is JsonObject -> element.values.flatMap(::allStrings)
        is JsonArray -> element.flatMap(::allStrings)
        is JsonPrimitive -> if (element.isString) listOf(element.content) else emptyList()
    }
}
