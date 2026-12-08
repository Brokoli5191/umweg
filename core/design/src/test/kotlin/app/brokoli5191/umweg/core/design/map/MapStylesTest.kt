package app.brokoli5191.umweg.core.design.map

import app.brokoli5191.umweg.core.design.repoRoot
import app.brokoli5191.umweg.core.design.theme.Palette
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.pow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
    fun `every palette has a map style of its own`() {
        val paths = Palette.entries.map(MapStyles::path)
        assertEquals(paths.size, paths.toSet().size)
        for (path in paths) assertTrue(path, repoRoot.resolve("app/src/main/assets/$path").isFile)
    }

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

    @Test
    fun `the grey map tells its classes apart by lightness`() {
        val grey = greyClasses()
        val areas = listOf("ground", "blocks", "wood", "park", "building", "water")
        // Areas that meet on a city map: at least 5.5 L* (CIE lightness) between any two.
        for ((i, a) in areas.withIndex()) {
            for (b in areas.drop(i + 1)) assertAtLeast(5.5, grey, a, b)
        }
        // Streets on top of them: more, so that they read as a network over every area.
        for (area in areas) assertAtLeast(6.5, grey, "street", area)
        // Paths are a notch below the streets, and told apart from every area but water.
        // On bridges over water they have a casing (the next test).
        for (area in areas.filter { it != "water" }) assertAtLeast(6.0, grey, "path", area)
        assertAtLeast(3.0, grey, "street", "path")
        assertAtLeast(3.0, grey, "path", "water")
        assertAtLeast(3.5, grey, "waterway", "water")
        assertAtLeast(6.0, grey, "building_outline", "building")
        // Water reads at a glance: the lightest area.
        assertTrue(areas.filter { it != "water" }.all { lightness(grey.getValue(it)) < lightness(grey.getValue("water")) })
    }

    @Test
    fun `grey rail is a dashed line as light as the streets, black-cased on bridges, and has no tunnels`() {
        val layers = greyLayers()
        val rail = layers.keys.filter { it.startsWith("railway") }
        val dashes = listOf("railway_dashline", "railway_service_dashline", "railway_transit_dashline")
        val casings = listOf("railway_bridge_casing", "railway_service_bridge_casing", "railway_transit_bridge_casing")
        // Only the dashes and the casings: no solid base line, which would cut a black band into
        // every street with a tram and notch every road or path bridge over a track.
        assertEquals((dashes + casings).toSet(), rail.toSet())
        val grey = greyClasses() + ("rail casing" to color(layers, "railway_bridge_casing"))
        for (id in dashes) {
            assertTrue("$id lost its dash pattern", layers.getValue(id).getValue("paint").jsonObject.containsKey("line-dasharray"))
            // As light as a street: a tram in a street does not show as a band of its own, and a
            // railway is told from a street and a path by its dashes.
            assertEquals(id, grey.getValue("street"), color(layers, id))
        }
        for (id in casings) assertEquals(id, "#000000", color(layers, id))
        assertAtLeast(6.5, grey, "street", "water")
        // The casings are black, 20 L* from water, wider than their dashes, and all under all dashes.
        assertAtLeast(20.0, grey, "rail casing", "water")
        assertTrue(casings.all { c -> dashes.all { d -> layers.keys.indexOf(c) < layers.keys.indexOf(d) } })
        for ((casing, dash) in casings.zip(dashes)) {
            assertTrue("$casing is not wider than $dash", widths(layers, casing).zip(widths(layers, dash)).all { (c, d) -> c >= d + 1 })
        }

        // What the filters let through, evaluated for features of each class on land, on a bridge
        // and in a tunnel. Dashes: never a tunnel. Casings: bridges only, and no trams.
        val classes = mapOf(
            "rail" to Triple(mapOf("class" to "rail", "subclass" to "rail"), "railway_dashline", "railway_bridge_casing"),
            "service" to Triple(mapOf("class" to "rail", "subclass" to "rail", "service" to "yard"), "railway_service_dashline", "railway_service_bridge_casing"),
            "subway" to Triple(mapOf("class" to "transit", "subclass" to "subway"), "railway_transit_dashline", "railway_transit_bridge_casing"),
            "light rail" to Triple(mapOf("class" to "transit", "subclass" to "light_rail"), "railway_transit_dashline", "railway_transit_bridge_casing"),
            "tram" to Triple(mapOf("class" to "transit", "subclass" to "tram"), "railway_transit_dashline", "railway_transit_bridge_casing"),
        )
        for ((what, spec) in classes) {
            val (properties, dash, casing) = spec
            for (brunnel in listOf(null, "bridge", "tunnel")) {
                val feature = if (brunnel == null) properties else properties + ("brunnel" to brunnel)
                val label = "$what, brunnel=$brunnel"
                assertEquals("$dash draws $label", brunnel != "tunnel", matches(layers.getValue(dash), feature))
                assertEquals("$casing draws $label", brunnel == "bridge" && what != "tram", matches(layers.getValue(casing), feature))
            }
        }
    }

    private fun widths(layers: Map<String, JsonObject>, id: String): List<Double> {
        val width = layers.getValue(id).getValue("paint").jsonObject.getValue("line-width")
        return if (width is JsonArray) width.drop(4).filterIndexed { i, _ -> i % 2 == 0 }.map { it.jsonPrimitive.content.toDouble() }
        else listOf(width.jsonPrimitive.content.toDouble())
    }

    private fun matches(layer: JsonObject, feature: Map<String, String>): Boolean =
        evaluate(layer.getValue("filter"), feature) == true

    /** A small evaluator for the filter expressions of the style: all, ==, !=, !, has, get, match, geometry-type. */
    private fun evaluate(e: JsonElement, feature: Map<String, String>): Any? {
        if (e is JsonPrimitive) return if (e.isString) e.content else e.content.toBooleanStrictOrNull() ?: e.content.toDouble()
        val parts = (e as JsonArray)
        return when (val op = parts[0].jsonPrimitive.content) {
            "all" -> parts.drop(1).all { evaluate(it, feature) == true }
            "get" -> feature[parts[1].jsonPrimitive.content]
            "has" -> parts[1].jsonPrimitive.content in feature
            "!" -> evaluate(parts[1], feature) != true
            "==" -> evaluate(parts[1], feature) == evaluate(parts[2], feature)
            "!=" -> evaluate(parts[1], feature) != evaluate(parts[2], feature)
            "geometry-type" -> "LineString"
            "match" -> {
                val input = evaluate(parts[1], feature)
                val cases = parts.drop(2).dropLast(1).chunked(2)
                val hit = cases.firstOrNull { (labels, _) ->
                    if (labels is JsonArray) labels.any { evaluate(it, feature) == input } else evaluate(labels, feature) == input
                }
                evaluate(hit?.get(1) ?: parts.last(), feature)
            }
            else -> error("filter operator $op is not handled by the test")
        }
    }

    @Test
    fun `grey paths on bridges have a black casing`() {
        val layers = greyLayers()
        val grey = greyClasses() + ("path casing" to color(layers, "highway_path_bridge_casing"))
        assertAtLeast(20.0, grey, "path casing", "water")
        assertTrue(layers.keys.indexOf("highway_path_bridge_casing") in 0 until layers.keys.indexOf("highway_path"))
        val casing = layers.getValue("highway_path_bridge_casing")
        assertTrue(allStrings(casing.getValue("filter")).contains("bridge"))
        assertTrue(widths(layers, "highway_path_bridge_casing").zip(widths(layers, "highway_path")).all { (c, p) -> c >= p + 2 })
    }

    private fun color(layers: Map<String, JsonObject>, id: String): String =
        layers.getValue(id).getValue("paint").jsonObject.getValue("line-color").jsonPrimitive.content

    private fun allStrings(element: JsonElement): List<String> = when (element) {
        is JsonObject -> element.values.flatMap(::allStrings)
        is JsonArray -> element.flatMap(::allStrings)
        is JsonPrimitive -> if (element.isString) listOf(element.content) else emptyList()
    }

    private fun assertAtLeast(minimum: Double, classes: Map<String, String>, a: String, b: String) {
        val distance = abs(lightness(classes.getValue(a)) - lightness(classes.getValue(b)))
        assertTrue("${classes[a]} ($a) and ${classes[b]} ($b) are %.1f L* apart, below %.1f".format(distance, minimum), distance >= minimum)
    }

    /** The layers of the grey style by id, in drawing order. */
    private fun greyLayers(): Map<String, JsonObject> {
        val style = Json.parseToJsonElement(repoRoot.resolve("app/src/main/assets/${MapStyles.path(Palette.Grey)}").readText()).jsonObject
        return style.getValue("layers").jsonArray.map { it.jsonObject }.associateBy { it.getValue("id").jsonPrimitive.content }
    }

    /** The color each class of the grey style is drawn with, found by the layer that paints it. */
    private fun greyClasses(): Map<String, String> {
        val layers = greyLayers()
        fun color(layerId: String, property: String): String =
            layers.getValue(layerId).getValue("paint").jsonObject.getValue(property).jsonPrimitive.content
        return mapOf(
            "ground" to color("background", "background-color"),
            "blocks" to color("landuse_residential", "fill-color"),
            "wood" to color("landcover_wood", "fill-color"),
            "park" to color("park", "fill-color"),
            "building" to color("building", "fill-color"),
            "building_outline" to color("building", "fill-outline-color"),
            "water" to color("water", "fill-color"),
            "waterway" to color("waterway", "line-color"),
            "street" to color("highway_major_inner", "line-color"),
            "path" to color("highway_path", "line-color"),
        )
    }

    /** CIE L* of a grey `#rrggbb`, 0 for black to 100 for white. */
    private fun lightness(hex: String): Double {
        val c = hex.substring(1, 3).toInt(16) / 255.0
        val y = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return if (y > 216.0 / 24389) 116 * cbrt(y) - 16 else 24389.0 / 27 * y
    }
}
