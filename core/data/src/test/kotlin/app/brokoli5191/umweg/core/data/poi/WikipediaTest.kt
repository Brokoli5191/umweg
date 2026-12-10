package app.brokoli5191.umweg.core.data.poi

import app.brokoli5191.umweg.core.data.fixture
import app.brokoli5191.umweg.core.data.net.HttpResult
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Article
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Member
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
        val batch = WikipediaPoiSource(client, api(), pacer = WikimediaPacer()).fetch(box, listOf("de"))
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
        assertTrue(WikipediaPoiSource(client, api(), limit = 49, pacer = WikimediaPacer()).fetch(box, listOf("de")).truncated)
    }

    @Test
    fun theFirstWikiNamesAPlaceAndALaterOneMayTellWhatItIs() = runTest {
        server.enqueue(ok(fixture("wikipedia/geosearch_stephansplatz_en.json")))
        server.enqueue(ok(fixture("wikipedia/geosearch_stephansplatz_de.json")))
        val places = WikipediaPoiSource(client, api(), pacer = WikimediaPacer()).fetch(box, listOf("en", "de")).places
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

    /** A place of the German wiki whose Wikidata item links an English article too. */
    private val haasHaus = Poi(
        id = "wikipedia:de:1146225",
        category = Category.Notable,
        position = LatLon(48.208, 16.371),
        attribution = Attribution(SourceKind.Wikipedia, "CC BY-SA 4.0", link = "https://de.wikipedia.org/wiki/Haas-Haus"),
        name = "Haas-Haus",
        wikidata = "Q697572",
        article = Article("de", "Haas-Haus"),
    )

    @Test
    fun detailsInTheAppLanguageComeFromTheArticleWikidataLinksTheItemTo() = runTest {
        server.enqueue(ok(fixture("wikipedia/sitelinks_haas.json")))
        server.enqueue(ok(fixture("wikipedia/details_haas_en.json")))
        val wikidata = server.url("/wikidata/w/api.php").toString()
        val complete = WikipediaDetails(client, api(), wikidataUrl = wikidata, pacer = WikimediaPacer()).complete(haasHaus, listOf("en", "de")).poi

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
        val error = runCatching { WikipediaPoiSource(client, api(), pacer = WikimediaPacer()).fetch(big, listOf("de")) }.exceptionOrNull()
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
        val complete = WikipediaDetails(client, api(), pacer = WikimediaPacer()).complete(poi, listOf("de", "en")).poi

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
    fun aBundleAsksOnlyForItsPicturesCredits() = runTest {
        val commons = server.url("/commons/w/api.php").toString()
        val wikidata = server.url("/wikidata/w/api.php").toString()
        val bundle = Poi(
            id = "osm:node/9",
            category = Category.Historic,
            position = LatLon(48.2, 16.37),
            attribution = Attribution(SourceKind.OpenStreetMap, "ODbL"),
            image = Image(url = "https://thumb.example/s.jpg", file = "Stones.jpg"),
            members = listOf(Member("osm:node/9", "Anna Roth"), Member("osm:node/10", "Karl Roth")),
            group = "stolperstein|a|1",
        )
        server.enqueue(
            ok(
                """{"query":{"pages":[{"ns":6,"title":"File:Stones.jpg","imageinfo":[{"thumburl":"https://thumb.example/960.jpg",""" +
                    """"descriptionurl":"https://commons.example/File:Stones.jpg","extmetadata":{"LicenseShortName":{"value":"CC BY 4.0"},""" +
                    """"Artist":{"value":"Wren"}}}]}]}}""",
            ),
        )
        val details = WikipediaDetails(client, api(), wikidataUrl = wikidata, commonsUrl = commons, pacer = WikimediaPacer()).complete(bundle, listOf("de", "en"))

        // One request, to Commons, for the picture: no article, no Wikidata item per member.
        assertEquals(1, server.requestCount)
        assertEquals("/commons/w/api.php", server.takeRequest().url.encodedPath)
        assertTrue(details.final)
        assertEquals("CC BY 4.0", details.poi.image?.license)
        assertEquals("Wren", details.poi.image?.credit)
        assertEquals(bundle.members, details.poi.members)
        assertNull(details.poi.text)

        // Without a picture there is nothing to ask.
        val bare = bundle.copy(image = null)
        assertEquals(Details(bare), WikipediaDetails(client, api(), wikidataUrl = wikidata, commonsUrl = commons, pacer = WikimediaPacer()).complete(bare, listOf("de")))
        assertEquals(1, server.requestCount)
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
        assertEquals(Details(poi), WikipediaDetails(client, api(), pacer = WikimediaPacer()).complete(poi, listOf("de", "en")))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun htmlInTheMetadataBecomesText() {
        assertEquals("Jane & John Doe", plain("<a href=\"//x\">Jane</a> &amp; <b>John</b>\n Doe"))
    }

    private val virgilkapelle = Poi(
        id = "wikipedia:de:44568",
        category = Category.Notable,
        position = LatLon(48.20833333, 16.37222222),
        attribution = Attribution(SourceKind.Wikipedia, "CC BY-SA 4.0", link = "https://de.wikipedia.org/wiki/Virgilkapelle"),
        name = "Virgilkapelle",
        article = Article("de", "Virgilkapelle"),
    )

    @Test
    fun anApiErrorOnTheDetailsPathIsAnError() = runTest {
        // A real MediaWiki error answer (HTTP 200, `error` object); any query can get one.
        server.enqueue(ok(fixture("wikipedia/geosearch_toobig_de.json")))
        val error = runCatching { WikipediaDetails(client, api(), pacer = WikimediaPacer()).complete(virgilkapelle, listOf("de", "en")) }.exceptionOrNull()
        assertTrue(error.toString(), error is SourceUnavailableException && "toobig" in error.message.orEmpty())
    }

    @Test
    fun anApiErrorForAnImageWithoutAnArticleIsAnError() = runTest {
        server.enqueue(ok(fixture("wikipedia/geosearch_toobig_de.json")))
        val photo = virgilkapelle.copy(article = null, image = Image(url = "https://thumb.example/v.jpg", file = "Virgilkapelle_bwmarchitekten_05.jpg"))
        val commons = server.url("/commons/w/api.php").toString()
        val error = runCatching { WikipediaDetails(client, api(), commonsUrl = commons, pacer = WikimediaPacer()).complete(photo, listOf("de")) }.exceptionOrNull()
        assertTrue(error.toString(), error is SourceUnavailableException)
        assertEquals("/commons/w/api.php", server.takeRequest().url.encodedPath)
    }

    @Test
    fun anUnreadableBodyIsAnErrorOnBothPaths() = runTest {
        val html = "<html><body>Service Unavailable</body></html>"
        server.enqueue(ok(html))
        assertThrows(SourceUnavailableException::class.java) {
            kotlinx.coroutines.runBlocking { WikipediaPoiSource(client, api(), pacer = WikimediaPacer()).fetch(box, listOf("de")) }
        }
        server.enqueue(ok(html))
        assertThrows(SourceUnavailableException::class.java) {
            kotlinx.coroutines.runBlocking { WikipediaDetails(client, api(), pacer = WikimediaPacer()).complete(virgilkapelle, listOf("de", "en")) }
        }
    }

    @Test
    fun withoutAnswerFromWikidataThePlacesOwnArticleIsUsed() = runTest {
        // Wikidata answers with an error object (the real shape of a MediaWiki error answer).
        server.enqueue(ok(fixture("wikipedia/geosearch_toobig_de.json")))
        server.enqueue(ok(fixture("wikipedia/details_virgilkapelle_de.json")))
        val poi = virgilkapelle.copy(wikidata = "Q1516408")
        val wikidata = server.url("/wikidata/w/api.php").toString()
        val details = WikipediaDetails(client, api(), wikidataUrl = wikidata, pacer = WikimediaPacer()).complete(poi, listOf("en", "de"))
        assertEquals("/wikidata/w/api.php", server.takeRequest().url.encodedPath)
        assertEquals("/de/w/api.php", server.takeRequest().url.encodedPath)
        // Shown, but not an answer worth keeping.
        assertFalse(details.final)
        assertEquals(Article("de", "Virgilkapelle"), details.poi.article)
    }

    @Test
    fun anItemWithoutAnArticleInTheWantedLanguageKeepsTheOwnOneAsAFinalAnswer() = runTest {
        server.enqueue(ok("""{"entities":{"Q1516408":{"type":"item","id":"Q1516408"}}}"""))
        server.enqueue(ok(fixture("wikipedia/details_virgilkapelle_de.json")))
        val wikidata = server.url("/wikidata/w/api.php").toString()
        val details = WikipediaDetails(client, api(), wikidataUrl = wikidata, pacer = WikimediaPacer()).complete(virgilkapelle.copy(wikidata = "Q1516408"), listOf("en", "de"))
        assertTrue(details.final)
        assertEquals("de", details.poi.text?.language)
    }

    @Test
    fun detailsWithoutAQueryObjectAreNoAnswerButNoGeosearchResultsAre() = runTest {
        // A captive portal or proxy may answer 200 with `{}`; a titles query always has `query.pages`.
        server.enqueue(ok("{}"))
        assertThrows(SourceUnavailableException::class.java) {
            kotlinx.coroutines.runBlocking { WikipediaDetails(client, api(), pacer = WikimediaPacer()).complete(virgilkapelle, listOf("de", "en")) }
        }
        // GeoSearch leaves `query` out when nothing is there.
        server.enqueue(ok("{}"))
        assertTrue(WikipediaPoiSource(client, api(), pacer = WikimediaPacer()).fetch(box, listOf("de")).places.isEmpty())
    }

    @Test
    fun noSitelinkIsAFinalAnswerWhetherWikidataSaysItAsAnObjectOrAnArray() = runTest {
        val wikidata = server.url("/wikidata/w/api.php").toString()
        for (empty in listOf("{}", "[]")) {
            server.enqueue(ok("""{"entities":{"Q1516408":{"type":"item","id":"Q1516408","sitelinks":$empty}}}"""))
            server.enqueue(ok(fixture("wikipedia/details_virgilkapelle_de.json")))
            val details = WikipediaDetails(client, api(), wikidataUrl = wikidata, pacer = WikimediaPacer()).complete(virgilkapelle.copy(wikidata = "Q1516408"), listOf("en", "de"))
            assertTrue(empty, details.final)
            assertEquals(empty, "de", details.poi.text?.language)
        }
    }

    @Test
    fun aTitleThatNamesARedirectGetsTheTargetsText() = runTest {
        // Not recorded (Wikipedia answered 429 from the sandbox): the fixture follows the documented
        // format, mediawiki.org/wiki/API:Query, "Resolving redirects". The redirect's own page is not in it.
        server.enqueue(ok(fixture("wikipedia/details_stephansdom_redirect_de.json")))
        val poi = Poi(
            id = "osm:way/212496461",
            category = Category.Historic,
            position = LatLon(48.2086, 16.3731),
            attribution = Attribution(SourceKind.OpenStreetMap, "ODbL"),
            name = "Stephansdom",
            article = Article("de", "Wiener Stephansdom"),
        )
        val complete = WikipediaDetails(client, api(), pacer = WikimediaPacer()).complete(poi, listOf("de", "en")).poi

        val url = server.takeRequest().url
        assertEquals("1", url.queryParameter("redirects"))
        assertEquals("Wiener Stephansdom", url.queryParameter("titles"))
        assertTrue(complete.text!!.value.startsWith("Der Stephansdom ist die Domkirche"))
        assertEquals("https://de.wikipedia.org/wiki/Stephansdom", complete.text?.credit?.link)
        assertEquals(Article("de", "Wiener Stephansdom"), complete.article)
    }

    private fun article(title: String) = Poi(
        id = "osm:way/1",
        category = Category.Historic,
        position = LatLon(48.2117, 16.3647),
        attribution = Attribution(SourceKind.OpenStreetMap, "ODbL"),
        name = "Bastei",
        article = Article("de", title),
    )

    // The answers below are not recorded: they follow the documented format,
    // mediawiki.org/wiki/API:Query, "Normalizing titles" and "Resolving redirects".
    @Test
    fun aDecomposedTitleIsSentComposedAndFindsItsPage() = runTest {
        val nfd = "Mo\u0308lker Bastei"
        val nfc = "M\u00f6lker Bastei"
        // What a wiki answers to the decomposed title: two normalization steps, one after the other.
        server.enqueue(ok("""{"batchcomplete":true,"query":{"normalized":[
            {"fromencoded":true,"from":"Mo%CC%88lker_Bastei","to":"M\u00f6lker_Bastei"},
            {"from":"M\u00f6lker_Bastei","to":"$nfc"}],
            "pages":[{"pageid":1,"ns":0,"title":"$nfc","extract":"Die Bastei.","fullurl":"https://de.wikipedia.org/wiki/M%C3%B6lker_Bastei"}]}}"""))
        val complete = WikipediaDetails(client, api(), pacer = WikimediaPacer()).complete(article(nfd), listOf("de")).poi
        assertEquals(nfc, server.takeRequest().url.queryParameter("titles"))
        assertEquals("Die Bastei.", complete.text?.value)
    }

    @Test
    fun theOnlyArticlePageIsTheOneAskedForWhateverTheTitleChanges() = runTest {
        server.enqueue(ok("""{"query":{"normalized":[{"from":"x","to":"y"}],"pages":[{"pageid":1,"ns":0,"title":"Elsewhere","extract":"Text."}]}}"""))
        assertEquals("Text.", WikipediaDetails(client, api(), pacer = WikimediaPacer()).complete(article("Bastei"), listOf("de")).poi.text?.value)
    }

    @Test
    fun normalizationAndARedirectInOneAnswerResolveToTheTarget() = runTest {
        server.enqueue(ok("""{"batchcomplete":true,"query":{
            "normalized":[{"from":"Wiener_Stephansdom","to":"Wiener Stephansdom"}],
            "redirects":[{"from":"Wiener Stephansdom","to":"Stephansdom"}],
            "pages":[{"pageid":2,"ns":0,"title":"Stephansdom","extract":"Der Dom."},
                     {"pageid":3,"ns":0,"title":"Other","extract":"Not this."}]}}"""))
        assertEquals("Der Dom.", WikipediaDetails(client, api(), pacer = WikimediaPacer()).complete(article("Wiener_Stephansdom"), listOf("de")).poi.text?.value)
    }

    @Test
    fun wikidataWithoutEntitiesIsNoAnswer() = runTest {
        // wbgetentities echoes every id asked for, a missing one as {"id":..,"missing":""}; `{}` is a portal.
        val wikidata = server.url("/wikidata/w/api.php").toString()
        for (body in listOf("{}", """{"entities":{}}""")) {
            server.enqueue(ok(body))
            server.enqueue(ok(fixture("wikipedia/details_virgilkapelle_de.json")))
            val details = WikipediaDetails(client, api(), wikidataUrl = wikidata, pacer = WikimediaPacer()).complete(virgilkapelle.copy(wikidata = "Q1516408"), listOf("en", "de"))
            assertFalse(body, details.final)
            assertEquals(body, "de", details.poi.text?.language)
        }
        // A missing item is an answer.
        server.enqueue(ok("""{"entities":{"Q1516408":{"id":"Q1516408","missing":""}}}"""))
        server.enqueue(ok(fixture("wikipedia/details_virgilkapelle_de.json")))
        assertTrue(WikipediaDetails(client, api(), wikidataUrl = wikidata, pacer = WikimediaPacer()).complete(virgilkapelle.copy(wikidata = "Q1516408"), listOf("en", "de")).final)
    }

    @Test
    fun theArticleLinkEncodesTheTitle() {
        assertEquals("https://de.wikipedia.org/wiki/Stock_im_Eisen", articleLink("de", "Stock im Eisen"))
        assertEquals("https://de.wikipedia.org/wiki/Peterskirche_(Wien)", articleLink("de", "Peterskirche (Wien)"))
        assertEquals("https://en.wikipedia.org/wiki/Rock_'n'_Roll_Circus", articleLink("en", "Rock 'n' Roll Circus"))
        assertEquals("https://de.wikipedia.org/wiki/Wer_war_Karl_Lueger%3F", articleLink("de", "Wer war Karl Lueger?"))
        assertEquals("https://en.wikipedia.org/wiki/AC%2FDC", articleLink("en", "AC/DC"))
        assertEquals("https://en.wikipedia.org/wiki/100%25_%23_1", articleLink("en", "100% # 1"))
        // The link reads back as the one segment it is: nothing leaks into the query or fragment.
        val url = articleLink("en", "What? Where/When #2").toHttpUrl()
        assertEquals(listOf("wiki", "What?_Where/When_#2"), url.pathSegments)
        assertEquals(null, url.query)
        assertEquals(null, url.fragment)
    }

    /**
     * Answers each wiki, by the language in the path, with its body after [millis], or with the
     * status [codes] has for it; notes the wikis in the order they were asked and how many
     * requests ran at once.
     */
    private class WikiDispatcher(
        private val bodies: Map<String, String>,
        private val millis: Long,
        private val codes: Map<String, Int>,
    ) : mockwebserver3.Dispatcher() {
        private val running = java.util.concurrent.atomic.AtomicInteger()
        val most = java.util.concurrent.atomic.AtomicInteger()
        val asked: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())

        override fun dispatch(request: mockwebserver3.RecordedRequest): MockResponse {
            most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
            try {
                val language = request.url.pathSegments.first()
                asked += language
                Thread.sleep(millis)
                codes[language]?.let { return MockResponse.Builder().code(it).build() }
                return MockResponse.Builder().code(200).body(bodies.getValue(language)).build()
            } finally {
                running.decrementAndGet()
            }
        }
    }

    private fun byWiki(vararg bodies: Pair<String, String>, millis: Long = 0, codes: Map<String, Int> = emptyMap()) =
        WikiDispatcher(bodies.toMap(), millis, codes)

    private val empty = """{"batchcomplete":true,"query":{"pages":[]}}"""

    @Test
    fun theWikisAreAskedOneAtATimeInTheirOrder() = runTest {
        val dispatcher = byWiki("de" to fixture("wikipedia/geosearch_stephansplatz_de.json"), "en" to empty, "fr" to empty, millis = 100)
        server.dispatcher = dispatcher
        val places = WikipediaPoiSource(client, api(), pacer = WikimediaPacer()).fetch(box, listOf("de", "fr", "en")).places
        // Wikimedia's robot policy: one action API request at a time for a client that does not log in.
        assertEquals(listOf("de", "fr", "en"), dispatcher.asked)
        assertEquals(1, dispatcher.most.get())
        assertEquals(47, places.size)
    }

    @Test
    fun thePlaceSearchAndTheDetailSheetTakeTurns() = runBlocking {
        val dispatcher = byWiki("de" to empty, "en" to empty, millis = 150)
        server.dispatcher = dispatcher
        val pacer = WikimediaPacer()
        val search = WikipediaPoiSource(client, api(), pacer = pacer)
        val details = WikipediaDetails(client, api(), pacer = pacer)
        val poi = article("Stephansdom")
        listOf(
            async(Dispatchers.Default) { search.fetch(box, listOf("de", "en")) },
            async(Dispatchers.Default) { details.complete(poi, listOf("de")) },
        ).awaitAll()
        assertEquals(3, server.requestCount)
        assertEquals(1, dispatcher.most.get())
    }

    @Test
    fun theWikidataLookupWaitsForItsTurn() = runBlocking {
        server.enqueue(ok(fixture("wikipedia/sitelinks_haas.json")))
        server.enqueue(ok(fixture("wikipedia/details_haas_en.json")))
        val pacer = WikimediaPacer()
        val details = WikipediaDetails(client, api(), wikidataUrl = server.url("/wikidata/w/api.php").toString(), pacer = pacer)
        // Another request of the app holds the turn for half a second and notes what reaches the server meanwhile.
        val holding = CompletableDeferred<Unit>()
        val held = async(Dispatchers.Default) {
            pacer.run {
                holding.complete(Unit)
                HttpResult(200, server.takeRequest(500, TimeUnit.MILLISECONDS)?.url?.encodedPath.orEmpty())
            }
        }
        holding.await()
        val complete = async(Dispatchers.Default) { details.complete(haasHaus, listOf("en", "de")) }
        assertEquals("asked while another request had the turn", "", held.await().body)
        assertEquals(Article("en", "Haas House"), complete.await().poi.article)
        assertEquals("/wikidata/w/api.php", server.takeRequest().url.encodedPath)
        assertEquals("/en/w/api.php", server.takeRequest().url.encodedPath)
    }

    @Test
    fun aBusyWikiMakesTheSearchFailAsBusy() = runTest {
        server.dispatcher = byWiki("de" to empty, "en" to empty, codes = mapOf("en" to 429))
        val failure = runCatching { WikipediaPoiSource(client, api(), pacer = WikimediaPacer()).fetch(box, listOf("de", "en")) }.exceptionOrNull()
        // A later wiki that is busy says so: the cache's back-off starts.
        assertTrue("$failure", failure is SourceUnavailableException && failure.serverBusy)
    }
}
