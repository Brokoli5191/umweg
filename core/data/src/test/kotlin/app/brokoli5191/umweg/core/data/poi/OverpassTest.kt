package app.brokoli5191.umweg.core.data.poi

import app.brokoli5191.umweg.core.data.fixture
import app.brokoli5191.umweg.core.data.net.QueryTooBigException
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.Article
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import app.brokoli5191.umweg.core.wander.poi.flowed
import app.brokoli5191.umweg.core.wander.poi.bundle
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

    private fun node(id: Long, lat: Double, lon: Double, vararg tags: Pair<String, String>) =
        Element(type = "node", id = id, lat = lat, lon = lon, tags = mapOf(*tags))

    @Test
    fun aBlankLocalizedNameFallsBackToTheName() {
        val tags = arrayOf("tourism" to "artwork", "name" to "Brunnen", "description" to "Ein Brunnen.")
        assertEquals("Brunnen", node(1, 48.2, 16.37, *tags, "name:de" to "").toPoi("de")?.name)
        assertEquals("Brunnen", node(1, 48.2, 16.37, *tags, "name:de" to "  ").toPoi("de")?.name)
        assertEquals("Fountain", node(1, 48.2, 16.37, *tags, "name:de" to "Fountain").toPoi("de")?.name)
        // The same for the description, and a blank name stays no name.
        val described = node(1, 48.2, 16.37, *tags, "description:de" to " ").toPoi("de")
        assertEquals(Text("Ein Brunnen."), described?.text)
        assertNull(node(1, 48.2, 16.37, "tourism" to "artwork", "name" to " ", "name:de" to "").toPoi("de")?.name)
    }

    @Test
    fun severalCommonsFilesTakeTheFirst() {
        assertEquals("A.jpg", commonsImage("File:A.jpg;File:B.jpg")?.file)
        assertEquals("A_b.jpg", commonsImage("File:A b.jpg; File:B.jpg")?.file)
        assertEquals("B.jpg", commonsImage("Category:Stuff;File:B.jpg")?.file)
        assertNull(commonsImage("Category:Stuff"))
        assertNull(commonsImage("File:;"))
        assertEquals(Article("de", "Stephansdom"), article("de:Stephansdom;en:St. Stephen's"))
    }

    @Test
    fun treesOfARowAlsoMappedAsNodesAreNotCountedTwice() {
        // A 100 m row going north from 48.0, and the trees at its 0, 20, 40, ... m mapped as nodes too.
        val line = listOf(Point(48.0, 16.0), Point(48.0009, 16.0))
        val row = Element(type = "way", id = 7, geometry = line, tags = mapOf("natural" to "tree_row"))
        val mapped = (0..5).map { i -> node(100L + i, 48.0 + i * 0.00018, 16.0, "natural" to "tree") }
        val trees = treesOf(listOf(row) + mapped)
        // The six nodes, and of the row's ten points the ones not within 5 m of a node.
        val rowTrees = trees.filter { it.id.startsWith("osm-trees:way/") }
        assertEquals(6, trees.count { it.id.startsWith("osm-trees:node/") })
        assertTrue(rowTrees.isNotEmpty() && rowTrees.size < 11)
        assertTrue(trees.all { a -> trees.none { b -> a !== b && a.position.distanceTo(b.position) < OverpassTreeSource.ROW_SPACING_METERS / 2 - 0.01 } })
        // A row without nodes keeps all its trees.
        assertEquals(11, treesOf(listOf(row)).size)
    }

    private fun stone(vararg tags: Pair<String, String>) =
        node(7, 48.2, 16.37, "historic" to "memorial", "memorial" to "stolperstein", *tags).toPoi("de")!!

    @Test
    fun aStumblingStoneIsGroupedByItsAddress() {
        assertEquals("stolperstein|spiegelgasse|3", stone("object:street" to "Spiegelgasse", "object:housenumber" to "3").group)
        assertEquals("stolperstein|spiegelgasse|3", stone("addr:street" to "Spiegelgasse", "addr:housenumber" to "3").group)
        assertEquals("stolperstein|spiegelgasse|3", stone("memorial:addr:street" to "Spiegelgasse", "memorial:addr:housenumber" to "3").group)
        // The object's address comes first, then addr:*, then memorial:addr:*.
        assertEquals(
            "stolperstein|a|1",
            stone(
                "memorial:addr:street" to "C", "memorial:addr:housenumber" to "3",
                "addr:street" to "B", "addr:housenumber" to "2",
                "object:street" to "A", "object:housenumber" to "1",
            ).group,
        )
        // A family needs both parts; otherwise the next one is looked at.
        assertEquals("stolperstein|b|2", stone("object:street" to "A", "addr:street" to "B", "addr:housenumber" to "2").group)
        assertEquals("stolperstein|b|2", stone("object:street" to " ", "object:housenumber" to "1", "addr:street" to "B", "addr:housenumber" to "2").group)
    }

    @Test
    fun theWholeAddressOfMemorialAddMeetsTheStreetAndNumberPairs() {
        val pairs = stone("object:street" to "Grindelallee", "object:housenumber" to "132").group
        assertEquals("stolperstein|grindelallee|132", pairs)
        assertEquals(pairs, stone("memorial:addr" to "Grindelallee 132").group)
        assertEquals(pairs, stone("memorial:addr" to "  Grindelallee   132 ").group)
        assertEquals("stolperstein|marktstrasse|44a", stone("memorial:addr" to "Marktstrasse 44a").group)
        assertEquals("stolperstein|x|3-5", stone("memorial:addr" to "X 3-5").group)
        assertEquals("stolperstein|x|12/3", stone("memorial:addr" to "X 12/3").group)
        assertEquals("stolperstein|straße des 17. juni|5", stone("memorial:addr" to "Straße des 17. Juni 5").group)
        // The street and number tags come first; memorial:addr is the last resort.
        assertEquals(pairs, stone("memorial:addr" to "Other 1", "object:street" to "Grindelallee", "object:housenumber" to "132").group)
        assertEquals("stolperstein|b|2", stone("memorial:addr" to "Other 1", "addr:street" to "B", "addr:housenumber" to "2").group)
        // A street without a usable number in the pairs falls through to it.
        assertEquals(pairs, stone("object:street" to "Zeile", "memorial:addr" to "Grindelallee 132").group)
    }

    @Test
    fun theWritingOfMemorialAddrDoesNotSplitOneHouse() {
        // A comma after the street, as written in many countries.
        assertEquals("stolperstein|via roma|12", stone("memorial:addr" to "Via Roma, 12").group)
        assertEquals(stone("addr:street" to "Via Roma", "addr:housenumber" to "12").group, stone("memorial:addr" to "Via Roma, 12").group)
        assertEquals("stolperstein|via roma|12", stone("memorial:addr" to "Via Roma , 12").group)
        // A number range with spaces around the dash is the range without them.
        val range = stone("addr:street" to "Hauptstraße", "addr:housenumber" to "3-5").group
        assertEquals("stolperstein|hauptstraße|3-5", range)
        assertEquals(range, stone("memorial:addr" to "Hauptstraße 3 - 5").group)
        assertEquals(range, stone("memorial:addr" to "Hauptstraße 3-5").group)
        assertEquals(range, stone("memorial:addr" to "Hauptstraße 3 \u2013 5").group)
        assertEquals(range, stone("memorial:addr" to "Hauptstraße, 3 - 5").group)
        // A street with a number in its name keeps it.
        assertEquals("stolperstein|straße des 17. juni|5-7", stone("memorial:addr" to "Straße des 17. Juni 5 - 7").group)
    }

    @Test
    fun moreWaysOfWritingMemorialAddrMeetTheStreetAndNumberPair() {
        val roma = stone("addr:street" to "Via Roma", "addr:housenumber" to "12").group
        assertEquals(roma, stone("memorial:addr" to "Via Roma,12").group)
        val range = stone("addr:street" to "Hauptstraße", "addr:housenumber" to "12-14").group
        assertEquals(range, stone("memorial:addr" to "Hauptstraße 12 -14").group)
        assertEquals(range, stone("memorial:addr" to "Hauptstraße 12- 14").group)
        assertEquals(range, stone("memorial:addr" to "Hauptstraße 12 - 14").group)
        val letter = stone("addr:street" to "Hauptstraße", "addr:housenumber" to "5a").group
        assertEquals(letter, stone("memorial:addr" to "Hauptstraße 5 a").group)
        assertEquals(letter, stone("memorial:addr" to "Hauptstraße 5a").group)
        val five = stone("addr:street" to "Hauptstraße", "addr:housenumber" to "5").group
        assertEquals(five, stone("memorial:addr" to "Hauptstraße 5, Wien").group)
        assertEquals(letter, stone("memorial:addr" to "Hauptstraße 5 a, Wien").group)
        assertEquals("stolperstein|straße des 17. juni|5", stone("memorial:addr" to "Straße des 17. Juni 5, Wien").group)
    }

    @Test
    fun aLongMemorialAddrIsReadInLinearTime() {
        // 20,000 spaces took quadratic time with the regex this replaces.
        val value = "A" + " ".repeat(20_000) + "x"
        val start = System.nanoTime()
        stone("memorial:addr" to value)
        stone("memorial:addr" to "A " + "1 ".repeat(10_000) + "x")
        assertTrue("took ${(System.nanoTime() - start) / 1_000_000} ms", System.nanoTime() - start < 2_000_000_000L)
    }

    @Test
    fun aMemorialAddrWithoutANumberGroupsAsAWhole() {
        assertEquals("stolperstein|dorfplatz", stone("memorial:addr" to " Dorfplatz ").group)
        assertEquals(stone("memorial:addr" to "Dorfplatz").group, stone("memorial:addr" to "dorfplatz").group)
        assertEquals("stolperstein|straße des 17. juni", stone("memorial:addr" to "Straße des 17. Juni").group)
        assertEquals("stolperstein", stone("memorial:addr" to "  ").group)
    }

    @Test
    fun theAddressKeyIgnoresCaseAndSpacing() {
        val spaced = stone("object:street" to "  Kleine   Stadtgutgasse ", "object:housenumber" to " 12 A ")
        val plain = stone("object:street" to "kleine stadtgutgasse", "object:housenumber" to "12a")
        assertEquals("stolperstein|kleine stadtgutgasse|12a", spaced.group)
        assertEquals(plain.group, spaced.group)
        // Not locale dependent: in Turkish an "I" would become a dotless "ı".
        val default = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr"))
        try {
            assertEquals("stolperstein|iii|1", stone("object:street" to "III", "object:housenumber" to "1").group)
        } finally {
            java.util.Locale.setDefault(default)
        }
    }

    @Test
    fun aStoneWithoutStreetAndNumberHasTheBareGroup() {
        assertEquals("stolperstein", stone().group)
        assertEquals("stolperstein", stone("object:street" to "Spiegelgasse").group)
        assertEquals("stolperstein", stone("object:housenumber" to "3", "object:postcode" to "1010").group)
        assertEquals("stolperstein", stone("object:street" to "Spiegelgasse", "object:housenumber" to "  ").group)
    }

    @Test
    fun otherMemorialsAreNoStones() {
        val plaque = node(1, 48.2, 16.37, "historic" to "memorial", "memorial" to "plaque", "object:street" to "A", "object:housenumber" to "1")
        assertNull(plaque.toPoi("de")?.group)
        assertNull(node(1, 48.2, 16.37, "tourism" to "artwork").toPoi("de")?.group)
    }

    @Test
    fun aMemorialsInscriptionIsItsTextUnlessItHasADescription() {
        val inscription = arrayOf("inscription" to "Hier wohnte\nAnna", "inscription:en" to "Here lived\nAnna")
        assertEquals(Text("Hier wohnte\nAnna", inscription = true), node(1, 48.2, 16.37, "memorial" to "plaque", *inscription).toPoi("de")?.text)
        assertEquals(Text("Here lived\nAnna", "en", inscription = true), node(1, 48.2, 16.37, "historic" to "memorial", *inscription).toPoi("en")?.text)
        // A language the map lacks falls back to the plain tag, as with the description.
        assertEquals(Text("Hier wohnte\nAnna", inscription = true), node(1, 48.2, 16.37, "memorial" to "plaque", *inscription).toPoi("fr")?.text)
        assertEquals(Text("Anna Roth lived here."), node(1, 48.2, 16.37, "memorial" to "plaque", *inscription, "description" to "Anna Roth lived here.").toPoi("de")?.text)
        assertEquals(Text("Desc.", "en"), node(1, 48.2, 16.37, "memorial" to "plaque", *inscription, "description:en" to "Desc.").toPoi("en")?.text)
        // A blank one is none.
        assertNull(node(1, 48.2, 16.37, "memorial" to "plaque", "inscription" to " ").toPoi("de")?.text)
        // Only memorials: the inscription of a church bell is not an extract.
        assertNull(node(1, 48.2, 16.37, "historic" to "yes", *inscription).toPoi("de")?.text)
    }

    @Test
    fun aPlaquesRowsAreKeptAsTheTagHasThemAndFlowWhenTheSheetShowsThem() {
        // Node 9233234967 as Overpass returned it: the plaque's rows as newlines, most with a space before.
        val tag = "כאן עמד בית כנסת שנבנה בשנת 1900 נהרס כליל הבדולה, מיז בחשון תרצ\"ט.\nHier stand eine um 1900 nach Plänen des \n" +
            "Architekten Jakob Gartner \nerbaute Synagoge, \nzerstört in der \"Reichskristallnacht\" \nam 10.November 1938."
        val text = node(1, 48.2, 16.37, "historic" to "memorial", "memorial" to "plaque", "inscription" to tag).toPoi("de")?.text
        // Stored as it is, so that places in the cache (written the same way) and new ones are one: the sheet flows it.
        assertEquals(Text(tag, inscription = true), text)
        assertEquals(
            "כאן עמד בית כנסת שנבנה בשנת 1900 נהרס כליל הבדולה, מיז בחשון תרצ\"ט.\nHier stand eine um 1900 nach Plänen des " +
                "Architekten Jakob Gartner erbaute Synagoge, zerstört in der \"Reichskristallnacht\" am 10.November 1938.",
            text?.flowed()?.value,
        )
    }

    @Test
    fun anInscriptionsPipesAreLineBreaks() {
        fun text(inscription: String) = node(1, 48.2, 16.37, "memorial" to "plaque", "inscription" to inscription).toPoi("de")?.text
        assertEquals(Text("Hier wohnte\nMeta Wagner\nJg. 1897\nermordet", inscription = true), text("Hier wohnte|Meta Wagner|Jg. 1897|ermordet"))
        // `||` is a paragraph break; spaces around a break and breaks at the ends go.
        assertEquals(Text("Hier wohnte\nAnna\n\nErmordet", inscription = true), text("|Hier wohnte | Anna || Ermordet|"))
        assertNull(text("|| | |"))
        // The language version too; the description is left as written.
        assertEquals(Text("Here lived\nAnna", "en", inscription = true), node(1, 48.2, 16.37, "memorial" to "plaque", "inscription:en" to "Here lived|Anna").toPoi("en")?.text)
        assertEquals(Text("A|B"), node(1, 48.2, 16.37, "memorial" to "plaque", "description" to "A|B", "inscription" to "x|y").toPoi("de")?.text)
    }

    @Test
    fun theStumblingStonesOfTheFixtureAreOneAddress() = runTest {
        server.enqueue(ok(fixture("overpass/overpass_places_stephansplatz.json")))
        val places = OverpassPoiSource(client, server.url("/").toString()).fetch(box, listOf("de", "en")).places
        val stones = places.filter { it.group != null }
        assertEquals(6, stones.size)
        assertEquals(setOf("stolperstein|spiegelgasse|3"), stones.map { it.group }.toSet())
        // The inscription is the text of a stone.
        assertTrue(stones.single { it.id == "osm:node/8672771733" }.text!!.value.startsWith("In diesem Hause lebten"))
        val bundled = bundle(places)
        assertEquals(places.size - 5, bundled.size)
        val one = bundled.single { it.isBundle }
        assertEquals("osm:node/8672771729", one.id)
        assertEquals(6, one.members.size)
        assertEquals(listOf("Dr. Edith Ball", "Dr. Egon Ball", "Dr. Herbert Hallwig", "Johann (Hans) Ball", "Margarethe Hallwig", null), one.members.map { it.name })
    }

    /** Recorded from an Overpass mirror (maps.mail.ru) on 2026-12-08 with this query: the Volksgarten and the Rathauspark. */
    @Test
    fun parksComeWithTheirGroundAndOpeningHoursOnce() = runTest {
        server.enqueue(ok(fixture("overpass/overpass_places_parks_volksgarten.json")))
        val places = OverpassPoiSource(client, server.url("/").toString()).fetch(BoundingBox(48.207, 16.357, 48.212, 16.364), listOf("de")).places

        val query = URLDecoder.decode(server.takeRequest().body!!.utf8().removePrefix("data="), "UTF-8")
        assertTrue(query, "node[\"leisure\"=\"park\"][\"name\"];" in query && "nwr[\"leisure\"" !in query)
        assertTrue(query, query.endsWith("out tags center qt 2000;\nway[\"leisure\"=\"park\"][\"name\"];\nout tags geom qt 2000;\nrel[\"leisure\"=\"park\"][\"name\"];\nout geom qt 2000;"))

        // 91 elements: the Volksgarten, a monument, comes with its middle and again with its ground, and is one place.
        assertEquals(90, places.size)
        assertEquals(90, places.map { it.id }.toSet().size)
        val volksgarten = places.single { it.id == "osm:way/8063768" }
        assertEquals(Category.Historic, volksgarten.category)
        assertEquals("Mar: 07:00-19:00; Apr-Oct 06:00-22:00; Nov-Feb 07:00-17:30", volksgarten.park?.openingHours)
        // Its place is the middle of its bounds, as `out center` gives it.
        assertEquals(48.20805035, volksgarten.position.lat, 1e-7)
        assertEquals(16.3617276, volksgarten.position.lon, 1e-7)
        val ring = checkNotNull(volksgarten.park).rings.single()
        assertEquals(ring.first(), ring.last())
        // 46 points as mapped; within a meter of them, fewer.
        assertTrue("${ring.size}", ring.size in 4 until 46)

        // A multipolygon of two pieces, without opening hours.
        val rathauspark = places.single { it.id == "osm:relation/7735480" }
        assertEquals(Category.Park, rathauspark.category)
        assertEquals(2, checkNotNull(rathauspark.park).rings.size)
        assertNull(rathauspark.park?.openingHours)
        assertEquals(setOf("osm:way/8083418", "osm:way/8063768", "osm:way/178648707", "osm:relation/7735480"), places.filter { it.park != null }.map { it.id }.toSet())
    }

    private val square = """[{"lat":48.2,"lon":16.37},{"lat":48.2,"lon":16.371},{"lat":48.201,"lon":16.371},{"lat":48.201,"lon":16.37},{"lat":48.2,"lon":16.37}]"""
    private val bounds = """{"minlat":48.2,"minlon":16.37,"maxlat":48.201,"maxlon":16.371}"""

    /** Each output of the query has its own limit: one at it is cut off, whatever the others hold. */
    @Test
    fun anAnswerWithAParkOutputAtTheLimitIsCutOff() = runTest {
        val body = """{"elements":[
            {"type":"node","id":1,"lat":48.2005,"lon":16.3705,"tags":{"tourism":"artwork"}},
            {"type":"way","id":2,"bounds":$bounds,"geometry":$square,"tags":{"leisure":"park","name":"A"}},
            {"type":"way","id":3,"bounds":$bounds,"geometry":$square,"tags":{"leisure":"park","name":"B"}}
        ]}"""
        server.enqueue(ok(body))
        server.enqueue(ok(body))
        val base = server.url("/").toString()
        assertEquals(true, OverpassPoiSource(client, base, limit = 2).fetch(box, listOf("de")).truncated)
        assertEquals(false, OverpassPoiSource(client, base, limit = 3).fetch(box, listOf("de")).truncated)
    }

    @Test
    fun aParkWithAPointMissingOrMappedAsAPointHasNoGround() {
        val body = """{"elements":[
            {"type":"way","id":2,"bounds":$bounds,"geometry":[{"lat":48.2,"lon":16.37},null,{"lat":48.201,"lon":16.371},{"lat":48.2,"lon":16.37}],"tags":{"leisure":"park","name":"A"}},
            {"type":"relation","id":3,"bounds":$bounds,"members":[{"type":"way","ref":5,"role":"outer","geometry":$square},{"type":"node","ref":6,"role":"label","lat":48.2005,"lon":16.3705}],"tags":{"leisure":"park","name":"B"}}
        ]}"""
        val (gap, relation) = parse(body)
        assertNull(gap.toPoi("de")?.park)
        assertEquals(1, relation.toPoi("de")?.park?.rings?.size)
        assertNull(node(4, 48.2, 16.37, "leisure" to "park", "name" to "C").toPoi("de")?.park)
        // An artwork's ground is none of ours.
        assertNull(Element(type = "way", id = 7, bounds = parse(body).first().bounds, tags = mapOf("tourism" to "artwork")).ground())
    }

    /**
     * A multipolygon whose outer ways leave a gap, or whose outer way lacks a point, has no
     * ground, also where an inner way (a pond) closes: the pond alone would be taken for the
     * park. Where the outer ways close, an inner way that closes nothing is left out.
     */
    @Test
    fun aParkWhoseOuterRingDoesNotCloseHasNoGround() {
        fun g(lat: Double, lon: Double) = """{"lat":$lat,"lon":$lon}"""
        val east = """[${g(48.2, 16.37)},${g(48.2, 16.374)},${g(48.203, 16.374)}]"""
        val pond = """{"type":"way","ref":13,"role":"inner","geometry":[${g(48.201, 16.371)},${g(48.201, 16.372)},${g(48.202, 16.372)},${g(48.202, 16.371)},${g(48.201, 16.371)}]}"""
        val bay = """{"type":"way","ref":14,"role":"inner","geometry":[${g(48.201, 16.371)},${g(48.201, 16.372)}]}"""
        fun park(west: String, vararg inner: String) = """{"type":"relation","id":1,"bounds":{"minlat":48.2,"minlon":16.37,"maxlat":48.203,"maxlon":16.374},"members":[
            {"type":"way","ref":11,"role":"outer","geometry":$east},
            {"type":"way","ref":12,"geometry":$west}${inner.joinToString("") { ",$it" }}
            ],"tags":{"leisure":"park","name":"A","opening_hours":"Mo-Su 06:00-21:00"}}"""
        fun ground(body: String) = parse("""{"elements":[$body]}""").single().toPoi("de")?.park
        val gap = """[${g(48.2031, 16.374)},${g(48.203, 16.37)},${g(48.2, 16.37)}]"""
        val missing = """[${g(48.203, 16.374)},null,${g(48.2, 16.37)}]"""
        val west = """[${g(48.203, 16.374)},${g(48.203, 16.37)},${g(48.2, 16.37)}]"""
        assertNull(ground(park(gap, pond)))
        assertNull(ground(park(missing, pond)))
        assertEquals(listOf(5, 5), ground(park(west, pond))?.rings?.map { it.size })
        assertEquals(listOf(5), ground(park(west, bay))?.rings?.map { it.size })
    }

    @Test
    fun aRingDrawnInSeveralWaysIsJoinedAndALineThatClosesNoneLeftOut() {
        val a = LatLon(48.2, 16.37)
        val b = LatLon(48.2, 16.371)
        val c = LatLon(48.201, 16.371)
        val d = LatLon(48.201, 16.37)
        // a to b, then b to c drawn the other way, then c over d back to a; and a line that closes nothing.
        assertEquals(listOf(listOf(a, b, c, d, a)), rings(listOf(listOf(a, b), listOf(c, b), listOf(LatLon(48.205, 16.375), LatLon(48.206, 16.376)), listOf(c, d, a))))
        // A closed way is a ring as it is.
        assertEquals(listOf(listOf(a, b, c, a)), rings(listOf(listOf(a, b, c, a))))
    }

    @Test
    fun aSimplifiedOutlineKeepsWhatLiesMoreThanTheToleranceOff() {
        val frame = LocalFrame(LatLon(48.2, 16.37))
        // A square 100 m wide, with a point every meter along its south side, and two bumps there: 0.5 m at 30 m, 3 m at 60 m.
        val south = (0..100).map { x -> Vec(x.toDouble(), if (x == 30) 0.5 else if (x == 60) 3.0 else 0.0) }
        val square = (south + listOf(Vec(100.0, 100.0), Vec(0.0, 100.0), Vec(0.0, 0.0))).map(frame::latLon)
        val simple = simplified(square, GROUND_TOLERANCE_METERS).map(frame::point)
        // The corners and the 3 m bump stay, with the points beside it that shape it.
        val expected = listOf(0.0 to 0.0, 59.0 to 0.0, 60.0 to 3.0, 61.0 to 0.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 100.0, 0.0 to 0.0)
        assertEquals(expected.size, simple.size)
        for ((p, xy) in simple.zip(expected)) {
            assertEquals(xy.first, p.x, 1e-6)
            assertEquals(xy.second, p.y, 1e-6)
        }
    }
}
