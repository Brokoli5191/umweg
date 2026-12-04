package app.brokoli5191.umweg.core.city

import io.github.optimumcode.json.schema.ErrorCollector
import io.github.optimumcode.json.schema.JsonSchema
import io.github.optimumcode.json.schema.ValidationError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every shipped city pack and curated list must match its schema and the Kotlin model. */
class CitySchemaTest {
    private val root = File(checkNotNull(System.getProperty("umweg.rootDir")) { "system property umweg.rootDir is not set" })
    private val assets = root.resolve("app/src/main/assets")
    private val citySchema = JsonSchema.fromDefinition(root.resolve("docs/city.schema.json").readText())
    private val curatedSchema = JsonSchema.fromDefinition(root.resolve("docs/curated.schema.json").readText())

    /** Strict, unlike the app's loader: a key the model does not know is a mistake here. */
    private val strict = Json { ignoreUnknownKeys = false }

    private val packDirs: List<File> = assets.resolve("cities").listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }

    @Test
    fun thereIsAtLeastOnePack() {
        assertTrue("no city packs under ${assets.resolve("cities")}", packDirs.isNotEmpty())
    }

    @Test
    fun everyPackMatchesTheSchemaAndTheModel() {
        val problems = packDirs.flatMap { dir ->
            val file = dir.resolve("city.json")
            if (!file.isFile) return@flatMap listOf("${dir.name}: city.json is missing")
            val json = Json.parseToJsonElement(file.readText())
            val errors = validate(citySchema, json).map { "${dir.name}/city.json: $it" }
            if (errors.isNotEmpty()) return@flatMap errors
            val pack = strict.decodeFromJsonElement(CityPack.serializer(), withoutSchemaKey(json))
            buildList {
                if (pack.id != dir.name) add("${dir.name}/city.json: id ${pack.id} differs from the folder name")
                pack.sources.groupBy { it.id }.filterValues { it.size > 1 }.keys.forEach { add("${dir.name}: source id $it is used twice") }
                pack.attribution.ifEmpty { add("${dir.name}: no attribution") }
            }
        }
        assertEquals(emptyList<String>(), problems)
    }

    @Test
    fun everyCuratedListMatchesTheSchemaAndTheModel() {
        val files = packDirs.map { it.resolve("curated.json") }.filter { it.isFile } + assets.resolve("curated/global.json")
        val problems = files.flatMap { file ->
            val name = file.relativeTo(assets).path
            val json = Json.parseToJsonElement(file.readText())
            val errors = validate(curatedSchema, json).map { "$name: $it" }
            if (errors.isNotEmpty()) return@flatMap errors
            val places = strict.decodeFromJsonElement(CuratedFile.serializer(), withoutSchemaKey(json)).places
            places.groupBy { it.id }.filterValues { it.size > 1 }.keys.map { "$name: place id $it is used twice" }
        }
        assertEquals(emptyList<String>(), problems)
    }

    @Test
    fun curatedPlacesLieInTheirCity() {
        val outside = packDirs.filter { it.resolve("curated.json").isFile }.flatMap { dir ->
            val pack = CityPacks.parsePack(dir.resolve("city.json").readText())
            CityPacks.parseCurated(dir.resolve("curated.json").readText()).places
                .filter { app.brokoli5191.umweg.core.wander.geo.LatLon(it.lat, it.lon) !in pack.area }
                .map { "${dir.name}: ${it.id}" }
        }
        assertEquals(emptyList<String>(), outside)
    }

    @Test
    fun theSchemaRejectsABrokenPack() {
        val broken = Json.parseToJsonElement(
            """
            {"id": "Not An Id", "names": {"en": "X"}, "languages": [], "timezone": "Europe/Vienna",
             "area": {"type": "Point", "coordinates": [0, 0]},
             "sources": [{"id": "s", "type": "wfs-geojson", "names": {"en": "S"}, "url": "http://insecure.example",
                          "license": "CC0", "fields": {"category": {"value": "tree", "field": "kind"}}}]}
            """,
        )
        val errors = validate(citySchema, broken)
        assertFalse(errors.isEmpty())
        val paths = errors.joinToString("\n")
        for (expected in listOf("/id", "/languages", "/area", "/sources/0/url", "/sources/0/fields/category")) {
            assertTrue("no error at $expected in:\n$paths", errors.any { it.startsWith(expected) })
        }
    }

    private fun validate(schema: JsonSchema, json: JsonElement): List<String> {
        val errors = mutableListOf<String>()
        schema.validate(
            json,
            object : ErrorCollector {
                override fun onError(error: ValidationError) {
                    errors += "${error.objectPath}: ${error.message}"
                }
            },
        )
        return errors
    }

    private fun withoutSchemaKey(json: JsonElement): JsonObject = JsonObject(json.jsonObject - "\$schema")
}
