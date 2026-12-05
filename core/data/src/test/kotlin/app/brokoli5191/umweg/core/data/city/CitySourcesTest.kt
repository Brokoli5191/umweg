package app.brokoli5191.umweg.core.data.city

import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.fixture
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** The generic adapters, and the `wien` pack's mapping against recorded answers of its WFS. */
class CitySourcesTest {
    private val server = MockWebServer()
    private val client = OkHttpClient()
    private val box = BoundingBox(south = 48.2075, west = 16.37, north = 48.2095, east = 16.374)

    private val pack: CityPack = CityPacks.parsePack(
        File(checkNotNull(System.getProperty("umweg.rootDir"))).resolve("app/src/main/assets/cities/wien/city.json").readText(),
    )

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    /** The pack's source, pointed at the mock server instead of the city's WFS. */
    private fun packSource(id: String) = pack.sources.single { it.id == id }.let { spec ->
        citySource(pack, spec.copy(url = server.url("/daten/geo").toString()), client)
    }

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).build()

    @Test
    fun anAnswerAtTheLimitIsMarkedCutOff() = runTest {
        val art = fixture("wien/wfs_kunstwerke_stephansplatz.json")
        server.enqueue(ok(art))
        assertEquals(false, packSource("kunstwerke").fetch(box, listOf("de")).truncated)
        val root = kotlinx.serialization.json.Json.parseToJsonElement(art)
        assertTrue(cutOff(root, limit = 11))
        assertEquals(false, cutOff(root, limit = 12))
        // ArcGIS says so itself.
        val arcgis = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"type": "FeatureCollection", "features": [], "properties": {"exceededTransferLimit": true}}""",
        )
        assertTrue(cutOff(arcgis, limit = 1000))
    }

    @Test
    fun treesOfTheTreeInventory() = runTest {
        server.enqueue(ok(fixture("wien/wfs_baumkataster_stephansplatz.json")))
        val source = packSource("baumkataster")
        val batch = source.fetch(box, listOf("de", "en"))

        val url = server.takeRequest().url
        assertEquals("WFS", url.queryParameter("service"))
        assertEquals("GetFeature", url.queryParameter("request"))
        assertEquals("ogdwien:BAUMKATOGD", url.queryParameter("typeName"))
        assertEquals("json", url.queryParameter("outputFormat"))
        assertEquals("16.370000,48.207500,16.374000,48.209500,EPSG:4326", url.queryParameter("bbox"))
        assertEquals("BAUM_ID,GATTUNG_ART,PFLANZJAHR,SHAPE", url.queryParameter("propertyName"))

        assertEquals("wien/baumkataster", source.id)
        assertTrue(batch.places.isEmpty())
        // Ten records, one of them a tree yet to be planted.
        assertEquals(9, batch.trees.size)
        val tree = batch.trees.single { it.id == "wien/baumkataster:372881" }
        assertEquals("Acer campestre 'Elsrijk' (Feldahorn)", tree.species)
        assertEquals(LatLon(48.20930481, 16.37025638), tree.position)
        assertTrue(batch.trees.none { it.id == "wien/baumkataster:405985" })
    }

    @Test
    fun publicArtWithCategoriesFromTheType() = runTest {
        server.enqueue(ok(fixture("wien/wfs_kunstwerke_stephansplatz.json")))
        val places = packSource("kunstwerke").fetch(box, listOf("en", "de")).places

        assertEquals(11, places.size)
        val fountain = places.single { it.name == "Leopoldsbrunnen" }
        assertEquals(Category.Fountain, fountain.category)
        val stock = places.single { it.name == "Stock im Eisen" }
        assertEquals(Category.Historic, stock.category)
        assertEquals("de", stock.text?.language)
        assertEquals(SourceKind.CityData, stock.attribution.source)
        assertEquals("CC BY 4.0", stock.attribution.license)
        assertEquals("Datenquelle: Stadt Wien – data.wien.gv.at", stock.attribution.notice)
        // The data set's name in the app language.
        assertEquals("Public art", stock.attribution.name)
        assertTrue(places.all { it.id.startsWith("wien/kunstwerke:") })
        assertTrue(places.count { it.category == Category.Historic } >= 8)
    }

    @Test
    fun yearsAreTheFirstOneWritten() {
        val mapper = RecordMapper(pack, pack.sources.single { it.id == "kunstwerke" }, "wien/kunstwerke")
        val record = Record(
            id = null,
            fields = mapOf("ID" to "1", "OBJEKTTITEL" to "X", "TYP" to "Unbekannt", "ENTSTEHUNG" to "1913 / 1958 (Kopie)"),
            position = LatLon(48.2, 16.37),
        )
        val poi = mapper.map(listOf(record), listOf("de")).places.single()
        assertEquals(1913, poi.year)
        // A type the map does not know takes the default.
        assertEquals(Category.Art, poi.category)
    }

    @Test
    fun requestsOfTheOtherAdapters() {
        val pack = CityPacks.parsePack(
            """
            {"id": "x", "names": {"en": "X"}, "languages": ["en"], "timezone": "Etc/UTC",
             "area": {"type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 0]]]},
             "sources": [
               {"id": "arc", "type": "arcgis-featureserver", "names": {"en": "A"}, "license": "CC0",
                "url": "https://gis.example.org/arcgis/rest/services/Art/FeatureServer/0", "fields": {"category": {"value": "art"}}},
               {"id": "soda", "type": "socrata", "names": {"en": "S"}, "license": "CC0", "geometryField": "location",
                "url": "https://data.example.org/resource/abcd-1234.geojson", "limit": 100, "fields": {"category": {"value": "tree"}}}
             ]}
            """,
        )
        val arc = requestUrl(pack.sources[0], box)
        assertEquals("/arcgis/rest/services/Art/FeatureServer/0/query", arc.encodedPath)
        assertEquals("16.370000,48.207500,16.374000,48.209500", arc.queryParameter("geometry"))
        assertEquals("esriGeometryEnvelope", arc.queryParameter("geometryType"))
        assertEquals("4326", arc.queryParameter("inSR"))
        assertEquals("geojson", arc.queryParameter("f"))

        val soda = requestUrl(pack.sources[1], box)
        assertEquals("within_box(location, 48.209500, 16.370000, 48.207500, 16.374000)", soda.queryParameter("\$where"))
        assertEquals("100", soda.queryParameter("\$limit"))
    }

    @Test
    fun aCsvFileWithCoordinateColumns() = runTest {
        val pack = CityPacks.parsePack(
            """
            {"id": "x", "names": {"en": "X"}, "languages": ["en"], "timezone": "Etc/UTC",
             "area": {"type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 0]]]},
             "sources": [{"id": "plaques", "type": "csv-url", "names": {"en": "Plaques"}, "license": "OGL", "delimiter": ";",
               "url": "https://data.example.org/plaques.csv",
               "fields": {"id": "ref", "lat": "y", "lon": "x", "name": {"field": "title"}, "category": {"value": "historic"}}}]}
            """,
        )
        server.enqueue(ok("﻿ref;title;y;x\r\n1;\"Here lived \"\"Ada\"\"; a poet\";51,5;-0,12\r\n2;Nowhere;;\r\n"))
        val source = citySource(pack, pack.sources.single().copy(url = server.url("/plaques.csv").toString()), client)
        assertTrue(source.whole)
        val places = source.fetch(box, listOf("en")).places
        val ada = places.single()
        assertEquals("x/plaques:1", ada.id)
        assertEquals("Here lived \"Ada\"; a poet", ada.name)
        assertEquals(LatLon(51.5, -0.12), ada.position)
        assertNull(ada.image)
    }

    @Test
    fun geometriesOtherThanPointsBecomeOnePoint() {
        val records = geoJsonRecords(
            kotlinx.serialization.json.Json.parseToJsonElement(
                """
                {"type": "FeatureCollection", "features": [
                  {"type": "Feature", "id": 7, "properties": {"n": 1}, "geometry": {"type": "Polygon",
                    "coordinates": [[[0, 0], [2, 0], [2, 2], [0, 2], [0, 0]]]}},
                  {"type": "Feature", "properties": {}, "geometry": null}
                ]}
                """,
            ),
        )
        assertEquals(LatLon(1.0, 1.0), records[0].position)
        assertEquals("7", records[0].id)
        assertEquals("1", records[0]["n"])
        assertNull(records[1].position)
    }

    @Test
    fun aCutOffAnswerSaysHowManyFeaturesTheAreaHolds() = runTest {
        val features = (1..3).joinToString(",") { """{"type":"Feature","id":"T.$it","geometry":{"type":"Point","coordinates":[16.37,48.2]},"properties":{"BAUM_ID":$it,"GATTUNG_ART":"Tilia"}}""" }
        fun answer(total: String) = ok("""{"type":"FeatureCollection","features":[$features],"totalFeatures":$total,"numberMatched":$total}""")
        val source = pack.sources.single { it.id == "baumkataster" }.let { spec ->
            citySource(pack, spec.copy(url = server.url("/daten/geo").toString(), limit = 3), client)
        }
        server.enqueue(answer("40"))
        server.enqueue(answer("\"unknown\""))
        val cutOff = source.fetchCounted(box, listOf("de"))
        assertTrue(cutOff.batch.truncated)
        assertEquals(40, cutOff.matched)
        // A server that does not say how many match leaves the count open.
        assertEquals(null, source.fetchCounted(box, listOf("de")).matched)
    }

    @Test
    fun theMatchedCountIsReadFromWfsAnswers() {
        fun count(json: String) = matchedCount(kotlinx.serialization.json.Json.parseToJsonElement(json))
        assertEquals(1799, count("""{"features":[],"totalFeatures":1799,"numberMatched":1799}"""))
        assertEquals(12, count("""{"features":[],"numberMatched":12}"""))
        assertEquals(null, count("""{"features":[],"numberMatched":"unknown"}"""))
        assertEquals(null, count("""{"features":[]}"""))
        assertEquals(null, count("""{"features":[],"numberMatched":-1}"""))
    }

    @Test
    fun theTreeInventoryAsksForUpToTwelveThousandAtOnce() {
        val spec = pack.sources.single { it.id == "baumkataster" }
        assertEquals("12000", requestUrl(spec, box).queryParameter("maxFeatures"))
    }
}
