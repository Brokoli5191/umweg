package app.brokoli5191.umweg.core.data.poi

import app.brokoli5191.umweg.core.data.fixture
import app.brokoli5191.umweg.core.data.net.QueryTooBigException
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.Article
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URLDecoder

class OverpassTest {
    private val server = MockWebServer()
    private val client = OkHttpClient()
    private val box = BoundingBox(south = 48.2075, west = 16.37, north = 48.2095, east = 16.374)

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).build()

    @Test
    fun anAnswerAtTheLimitIsMarkedCutOff() = runTest {
        server.enqueue(ok(fixture("overpass/overpass_places_stephansplatz.json")))
        server.enqueue(ok(fixture("overpass/overpass_places_stephansplatz.json")))
        val base = server.url("/").toString()
        assertEquals(false, OverpassPoiSource(client, base).fetch(box, listOf("de")).truncated)
        assertEquals(true, OverpassPoiSource(client, base, limit = 39).fetch(box, listOf("de")).truncated)
    }

    @Test
    fun asksForTheBoxWithATimeoutAndReadsThePlaces() = runTest {
        server.enqueue(ok(fixture("overpass/overpass_places_stephansplatz.json")))
        val places = OverpassPoiSource(client, server.url("/").toString()).fetch(box, listOf("de", "en")).places

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/interpreter", request.url.encodedPath)
        val query = URLDecoder.decode(request.body!!.utf8().removePrefix("data="), "UTF-8")
        assertTrue(query, query.startsWith("[out:json][timeout:25][maxsize:16777216][bbox:48.207500,16.370000,48.209500,16.374000];"))
        assertTrue(query, "nwr[\"tourism\"=\"artwork\"];" in query && "out tags center qt 2000;" in query)

        // 39 elements; the nameless heritage and park filters run on the server, so all are ours.
        assertEquals(39, places.size)
        val dom = places.single { it.id == "osm:way/212496461" }
        assertEquals("Stephansdom", dom.name)
        assertEquals(Category.Historic, dom.category)
        assertEquals("Q5943", dom.wikidata)
        assertEquals(Article("de", "Stephansdom"), dom.article)
        assertEquals(1365, dom.year)
        assertEquals("ODbL", dom.attribution.license)
        assertEquals(SourceKind.OpenStreetMap, dom.attribution.source)
        assertEquals("https://www.openstreetmap.org/way/212496461", dom.attribution.link)
        // A way's position is its center.
        assertTrue(dom.position.distanceTo(LatLon(48.2085, 16.3731)) < 60)
        // A Commons category is not a picture.
        assertNull(dom.image)

        assertEquals(Category.Fountain, places.single { it.name == "Leopoldsbrunnen" }.category)
        val stone = places.single { it.id == "osm:node/8672771733" }
        assertEquals("Erinnerungsstein_für_Dr._Herbert_Hallwig_und_Margarethe_Hallwig.JPG", stone.image?.file)
        assertEquals("https://commons.wikimedia.org/wiki/File:Erinnerungsstein_f%C3%BCr_Dr._Herbert_Hallwig_und_Margarethe_Hallwig.JPG", stone.image?.page)
        assertTrue(stone.image!!.url.startsWith("https://commons.wikimedia.org/wiki/Special:FilePath/"))
        assertNull(stone.image?.license)
    }

    @Test
    fun theCommonsPageEncodesTheFileName() {
        val image = commonsImage("File:What? Where #2 100%.jpg")!!
        assertEquals("What?_Where_#2_100%.jpg", image.file)
        assertEquals("https://commons.wikimedia.org/wiki/File:What%3F_Where_%232_100%25.jpg", image.page)
        // The link reads back as one path segment: nothing leaks into the query or fragment.
        val url = image.page!!.toHttpUrl()
        assertEquals(listOf("wiki", "File:What?_Where_#2_100%.jpg"), url.pathSegments)
        assertNull(url.query)
        assertNull(url.fragment)
    }

    @Test
    fun namesComeInTheAppLanguageWhereTheMapHasThem() = runTest {
        server.enqueue(ok(fixture("overpass/overpass_places_stephansplatz.json")))
        val places = OverpassPoiSource(client, server.url("/").toString()).fetch(box, listOf("en", "de")).places
        assertEquals("Saint Stephen's Cathedral", places.single { it.id == "osm:way/212496461" }.name)
        assertEquals("Peterskirche", places.single { it.id == "osm:way/23329490" }.name)
    }

    @Test
    fun categoriesFollowTheTags() {
        assertEquals(Category.Art, categoryOf(mapOf("tourism" to "artwork")))
        assertEquals(Category.Fountain, categoryOf(mapOf("amenity" to "fountain", "historic" to "yes")))
        assertEquals(Category.Tree, categoryOf(mapOf("natural" to "tree", "denotation" to "natural_monument")))
        assertNull(categoryOf(mapOf("natural" to "tree")))
        assertEquals(Category.Curiosity, categoryOf(mapOf("historic" to "boundary_stone")))
        assertEquals(Category.Historic, categoryOf(mapOf("memorial" to "plaque")))
        assertEquals(Category.Park, categoryOf(mapOf("leisure" to "park", "name" to "x")))
        assertEquals(Category.Historic, categoryOf(mapOf("building" to "yes", "start_date" to "~1885")))
        assertNull(categoryOf(mapOf("building" to "yes", "start_date" to "1905")))
        assertNull(categoryOf(mapOf("historic" to "no")))
    }

    @Test
    fun treesAndTreeRows() = runTest {
        server.enqueue(ok(fixture("overpass/overpass_trees_neubau.json")))
        val batch = OverpassTreeSource(client, server.url("/").toString()).fetch(box, listOf("de"))
        assertTrue(batch.places.isEmpty())
        assertEquals(130, batch.trees.size)
        assertTrue(batch.trees.all { it.id.startsWith("osm-trees:node/") })

        // A tree row of about 100 m becomes a tree every 10 m.
        val start = LatLon(48.0, 16.0)
        val end = LatLon(48.0009, 16.0)
        val row = along(listOf(start, LatLon(48.00045, 16.0), end), 10.0)
        assertEquals(11, row.size)
        assertTrue(row.zipWithNext().all { (a, b) -> kotlin.math.abs(a.distanceTo(b) - 10.0) < 0.01 })
    }

    @Test
    fun aBusyServerIsAnError() = runTest {
        server.enqueue(MockResponse.Builder().code(429).body("rate_limited").build())
        val error = runCatching { OverpassPoiSource(client, server.url("/").toString()).fetch(box, listOf("de")) }.exceptionOrNull()
        assertTrue(error is SourceUnavailableException)
    }

    @Test
    fun aRuntimeErrorRemarkIsNoAnswer() = runTest {
        // Recorded from an Overpass API 0.7.62.4: HTTP 200, no elements, "runtime error: Query ran out of memory".
        val body = fixture("overpass/overpass_runtime_error.json")
        assertThrows(QueryTooBigException::class.java) { parse(body) }

        server.enqueue(ok(body))
        server.enqueue(ok(body))
        val base = server.url("/").toString()
        assertTrue(runCatching { OverpassPoiSource(client, base).fetch(box, listOf("de")) }.exceptionOrNull() is SourceUnavailableException)
        assertTrue(runCatching { OverpassTreeSource(client, base).fetch(box, listOf("de")) }.exceptionOrNull() is SourceUnavailableException)
    }

    @Test
    fun onlyATimeoutOrOutOfMemoryIsTooBig() {
        fun remark(text: String) = "{\"elements\": [], \"remark\": \"$text\"}"
        assertThrows(QueryTooBigException::class.java) { parse(remark("runtime error: Query timed out in \\\"query\\\" at line 3 after 26 seconds.")) }
        assertThrows(QueryTooBigException::class.java) { parse(remark("runtime error: Query ran out of memory in \\\"query\\\" at line 3.")) }
        val busy = assertThrows(SourceUnavailableException::class.java) {
            parse(remark("runtime error: Dispatcher_Client::request_read_and_idx::timeout. The server is probably too busy to handle your request."))
        }
        assertTrue(busy !is QueryTooBigException)
    }

    @Test
    fun anArticleTagLosesItsSection() {
        assertEquals(Article("de", "Stephansdom"), article("de:Stephansdom#Geschichte"))
        assertEquals(Article("de", "Stephansdom"), article("de: Stephansdom #Geschichte"))
        assertEquals(Article("en", "Haas House"), article("en:Haas House"))
        assertNull(article("de:#Geschichte"))
        assertNull(article("de: "))
        assertNull(article("Stephansdom"))
    }

    @Test
    fun anUnreadableBodyIsNoAnswer() {
        val bodies = listOf("<html><body>504 Gateway Time-out</body></html>", "", "[]", "{\"elements\": [", "{}")
        for (body in bodies) {
            assertThrows(body, SourceUnavailableException::class.java) { parse(body) }
        }
    }

    @Test
    fun otherRemarksAndEmptyAnswersAreAnswers() {
        assertTrue(parse("{\"elements\": [], \"remark\": \"runtime remark: something harmless\"}").isEmpty())
        assertTrue(parse("{\"elements\": []}").isEmpty())
        assertEquals(39, parse(fixture("overpass/overpass_places_stephansplatz.json")).size)
        assertTrue(parse(fixture("overpass/overpass_trees_neubau.json")).isNotEmpty())
    }
}
