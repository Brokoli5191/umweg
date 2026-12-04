package app.brokoli5191.umweg.core.data.poi

import app.brokoli5191.umweg.core.data.fixture
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Article
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WikipediaTest {
    private val server = MockWebServer()
    private val client = OkHttpClient()
    private val box = BoundingBox(south = 48.2075, west = 16.37, north = 48.2095, east = 16.374)

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    /** Every wiki is served by the mock server; the path keeps the language. */
    private fun api() = server.url("/%s/w/api.php").toString().replace("%25s", "%s")

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).build()

    @Test
    fun searchesTheBoxAndReadsArticlesWithTheirItemsAndPictures() = runTest {
        server.enqueue(ok(fixture("wikipedia/geosearch_stephansplatz_de.json")))
        val batch = WikipediaPoiSource(client, api()).fetch(box, listOf("de"))
        val places = batch.places

        val url = server.takeRequest().url
        assertEquals("/de/w/api.php", url.encodedPath)
        assertEquals("geosearch", url.queryParameter("generator"))
        assertEquals("48.209500|16.370000|48.207500|16.374000", url.queryParameter("ggsbbox"))
        assertEquals("500", url.queryParameter("ggslimit"))
        assertEquals("coordinates|pageprops", url.queryParameter("prop"))
        assertEquals("type|dim", url.queryParameter("coprop"))
        assertEquals("wikibase_item|page_image_free", url.queryParameter("ppprop"))

        // 49 articles: "Wien" marks a city, and "Sektion Donauland" (a club) sits on the city's
        // coordinate. Every other article's coordinate is typed as a landmark or a building.
        assertEquals(47, places.size)
        assertTrue(places.none { it.wikidata == "Q1741" || it.wikidata == "Q2267251" })
        assertTrue(places.none { it.enrichOnly })
        assertEquals(false, batch.truncated)

        val chapel = places.single { it.wikidata == "Q1516408" }
        assertEquals("Virgilkapelle", chapel.name)
        assertEquals(Category.Notable, chapel.category)
        assertEquals(Article("de", "Virgilkapelle"), chapel.article)
        assertEquals(LatLon(48.20833333, 16.37222222), chapel.position)
        assertEquals("Virgilkapelle_bwmarchitekten_05.jpg", chapel.image?.file)
        assertEquals("CC BY-SA 4.0", chapel.attribution.license)
        assertEquals("https://de.wikipedia.org/wiki/Virgilkapelle", chapel.attribution.link)
        // The parentheses only tell articles apart.
        val church = places.single { it.wikidata == "Q693884" }
        assertEquals("Peterskirche", church.name)
        assertEquals(Article("de", "Peterskirche (Wien)"), church.article)
        // No picture, and a logo is no picture of a place.
        assertEquals(null, places.single { it.name == "Philipp Haas & Söhne" }.image)
        assertEquals(null, places.single { it.name == "Do & Co" }.image)
    }

    @Test
    fun aFullAnswerIsMarkedCutOff() = runTest {
        server.enqueue(ok(fixture("wikipedia/geosearch_stephansplatz_de.json")))
        assertTrue(WikipediaPoiSource(client, api(), limit = 49).fetch(box, listOf("de")).truncated)
    }

    @Test
    fun theFirstWikiNamesAPlaceAndALaterOneMayTellWhatItIs() = runTest {
        server.enqueue(ok(fixture("wikipedia/geosearch_stephansplatz_en.json")))
        server.enqueue(ok(fixture("wikipedia/geosearch_stephansplatz_de.json")))
        val places = WikipediaPoiSource(client, api()).fetch(box, listOf("en", "de")).places
        assertEquals("/en/w/api.php", server.takeRequest().url.encodedPath)
        assertEquals("/de/w/api.php", server.takeRequest().url.encodedPath)

        // The 47 German places, four only English has, each item once.
        assertEquals(51, places.size)
        assertEquals(places.size, places.map { it.wikidata }.distinct().size)
        // The English article leaves open what its coordinate marks; the German one says.
        val chapel = places.single { it.wikidata == "Q1516408" }
        assertEquals("Vergilius Chapel", chapel.name)
        assertEquals(Article("en", "Vergilius Chapel"), chapel.article)
        assertFalse(chapel.enrichOnly)
        // Neither does for these: they may only enrich a place another source has.
        assertEquals(setOf("Q207576", "Q262623", "Q129612", "Q463452"), places.filter { it.enrichOnly }.map { it.wikidata }.toSet())
        // The city, its timeline, and a siege placed on the timeline's coordinate.
        assertTrue(places.none { it.wikidata in setOf("Q1741", "Q7805982", "Q7510505") })
    }

    @Test
    fun detailsInTheAppLanguageComeFromTheArticleWikidataLinksTheItemTo() = runTest {
        server.enqueue(ok(fixture("wikipedia/sitelinks_haas.json")))
        server.enqueue(ok(fixture("wikipedia/details_haas_en.json")))
        val poi = Poi(
            id = "wikipedia:de:1146225",
            category = Category.Notable,
            position = LatLon(48.208, 16.371),
            attribution = Attribution(SourceKind.Wikipedia, "CC BY-SA 4.0", link = "https://de.wikipedia.org/wiki/Haas-Haus"),
            name = "Haas-Haus",
            wikidata = "Q697572",
            article = Article("de", "Haas-Haus"),
        )
        val wikidata = server.url("/wikidata/w/api.php").toString()
        val complete = WikipediaDetails(client, api(), wikidataUrl = wikidata).complete(poi, listOf("en", "de"))

        val links = server.takeRequest().url
        assertEquals("/wikidata/w/api.php", links.encodedPath)
        assertEquals("wbgetentities", links.queryParameter("action"))
        assertEquals("Q697572", links.queryParameter("ids"))
        assertEquals("sitelinks", links.queryParameter("props"))
        assertEquals("enwiki|dewiki", links.queryParameter("sitefilter"))
        val details = server.takeRequest().url
        assertEquals("/en/w/api.php", details.encodedPath)
        assertEquals("Haas House", details.queryParameter("titles"))

        assertEquals(Article("en", "Haas House"), complete.article)
        val text = complete.text!!
        assertEquals("en", text.language)
        assertTrue(text.value.startsWith("The Haas House is a building in "))
        // The place's own source: no second credit under the text.
        assertEquals(null, text.credit)
        assertEquals("https://en.wikipedia.org/wiki/Haas_House", complete.attribution.link)
    }

    @Test
    fun placeNames() {
        assertEquals("Stock im Eisen", placeName("Stock im Eisen (Wien)"))
        assertEquals("Haas House", placeName("Haas House"))
        assertEquals("(1529)", placeName("(1529)"))
    }

    @Test
    fun aTooLargeBoxIsShrunkAroundItsMiddleAndAnApiErrorIsAnError() = runTest {
        val big = BoundingBox(south = 48.0, west = 16.1, north = 48.4, east = 16.6)
        val clamped = clamp(big)
        assertEquals(48.2, (clamped.south + clamped.north) / 2, 1e-9)
        assertEquals(0.0899, clamped.north - clamped.south, 0.0001) // 10 km
        assertTrue(clamped.east - clamped.west < 0.14)

        server.enqueue(ok(fixture("wikipedia/geosearch_toobig_de.json")))
        val error = runCatching { WikipediaPoiSource(client, api()).fetch(big, listOf("de")) }.exceptionOrNull()
        assertTrue(error.toString(), error is SourceUnavailableException && "toobig" in error.message.orEmpty())
    }

    @Test
    fun detailsBringTheOpeningSentencesAndThePictureLicense() = runTest {
        server.enqueue(ok(fixture("wikipedia/details_virgilkapelle_de.json")))
        val poi = Poi(
            id = "wikipedia:de:44568",
            category = Category.Notable,
            position = LatLon(48.20833333, 16.37222222),
            attribution = Attribution(SourceKind.Wikipedia, "CC BY-SA 4.0", link = "https://de.wikipedia.org/wiki/Virgilkapelle"),
            name = "Virgilkapelle",
            article = Article("de", "Virgilkapelle"),
            image = Image(url = "https://thumb.example/virgil.jpg", file = "Virgilkapelle_bwmarchitekten_05.jpg"),
        )
        val complete = WikipediaDetails(client, api()).complete(poi, listOf("de", "en"))

        val url = server.takeRequest().url
        assertEquals("/de/w/api.php", url.encodedPath)
        assertEquals("Virgilkapelle|File:Virgilkapelle_bwmarchitekten_05.jpg", url.queryParameter("titles"))
        assertEquals("4", url.queryParameter("exsentences"))

        val text = complete.text!!
        assertEquals("de", text.language)
        assertTrue(text.value.startsWith("Die Virgilkapelle, eine unterirdische Gruft neben dem Stephansdom"))
        val image = complete.image!!
        assertEquals("CC BY-SA 4.0", image.license)
        assertEquals("bwmarchitects", image.credit)
        assertEquals("https://commons.wikimedia.org/wiki/File:Virgilkapelle_bwmarchitekten_05.jpg", image.page)
        assertTrue(image.url.contains("960px-Virgilkapelle_bwmarchitekten_05.jpg"))
        assertEquals("https://de.wikipedia.org/wiki/Virgilkapelle", complete.attribution.link)
    }

    @Test
    fun aPlaceWithNothingToLookUpCostsNoRequest() = runTest {
        val poi = Poi(
            id = "osm:node/1",
            category = Category.Art,
            position = LatLon(48.2, 16.37),
            attribution = Attribution(SourceKind.OpenStreetMap, "ODbL"),
            text = Text("A statue."),
        )
        assertEquals(poi, WikipediaDetails(client, api()).complete(poi, listOf("de", "en")))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun htmlInTheMetadataBecomesText() {
        assertEquals("Jane & John Doe", plain("<a href=\"//x\">Jane</a> &amp; <b>John</b>\n Doe"))
    }
}
