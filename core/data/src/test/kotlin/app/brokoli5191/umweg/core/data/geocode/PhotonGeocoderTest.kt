package app.brokoli5191.umweg.core.data.geocode

import app.brokoli5191.umweg.core.data.fixture
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PhotonGeocoderTest {
    private val server = MockWebServer()
    private lateinit var geocoder: PhotonGeocoder

    @Before
    fun setUp() {
        server.start()
        geocoder = PhotonGeocoder(OkHttpClient(), server.url("/").toString())
    }

    @After
    fun tearDown() = server.close()

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).build()

    @Test
    fun searchesNearThePositionInTheAppLanguage() = runTest {
        server.enqueue(ok(fixture("photon/photon_stephansdom_de.json")))

        val places = geocoder.search("  Stephansdom ", near = LatLon(48.1966, 16.3381), language = "de")

        val url = server.takeRequest().url
        assertEquals("/api", url.encodedPath)
        assertEquals("Stephansdom", url.queryParameter("q"))
        assertEquals("de", url.queryParameter("lang"))
        assertEquals("48.197", url.queryParameter("lat"))
        assertEquals("16.338", url.queryParameter("lon"))
        assertEquals("8", url.queryParameter("limit"))

        val first = places.first()
        assertEquals("Stephansdom", first.name)
        assertEquals(listOf("Stephansplatz 3", "Wien"), first.address)
        assertEquals(48.2084923, first.position.lat, 1e-7)
        assertEquals(16.3731269, first.position.lon, 1e-7)
        assertTrue(first.id.startsWith("osm:"))
        assertEquals(places.size, places.map { it.id }.toSet().size)
    }

    @Test
    fun addressesNameTheNearestAreaThatIsNotThePlaceItself() = runTest {
        server.enqueue(ok(fixture("photon/photon_stephansdom_de.json")))
        val addresses = geocoder.search("Stephansdom", near = null, language = "de").map { it.name to it.address }
        assertEquals(
            listOf(
                "Stephansdom" to listOf("Stephansplatz 3", "Wien"),
                "Stephansdom" to listOf("Goldschmiedestraße", "Metz"),
                "Stephansdom" to listOf("Dómské náměstí", "Leitmeritz"),
                "Stephansdom Krypta" to listOf("Stephansplatz", "Wien"),
                // A municipality and its village: the town's own name is skipped for the district.
                "Stephansdorf" to listOf("Bezirk Eperies"),
                "Stephansdorf" to listOf("Bezirk Eperies"),
            ),
            addresses,
        )
    }

    @Test
    fun fallsBackToLocalNamesForALanguageTheInstanceLacks() = runTest {
        server.enqueue(MockResponse.Builder().code(400).body(fixture("photon/photon_lang_unsupported.json")).build())
        server.enqueue(ok(fixture("photon/photon_stephansdom_de.json")))
        server.enqueue(ok(fixture("photon/photon_stephansdom_de.json")))

        assertTrue(geocoder.search("Stephansdom", near = null, language = "it").isNotEmpty())
        assertEquals("it", server.takeRequest().url.queryParameter("lang"))
        assertEquals("default", server.takeRequest().url.queryParameter("lang"))

        // Remembered: the next search goes straight to local names.
        geocoder.search("Graben", near = null, language = "it")
        assertEquals("default", server.takeRequest().url.queryParameter("lang"))
        assertEquals(3, server.requestCount)
    }

    @Test
    fun blankQueriesAskNothing() = runTest {
        assertEquals(emptyList<Place>(), geocoder.search("   ", near = null, language = "de"))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun serverErrorsAreUnavailable() = runTest {
        server.enqueue(MockResponse.Builder().code(503).build())
        assertThrows(SourceUnavailableException::class.java) {
            kotlinx.coroutines.runBlocking { geocoder.search("Graben", near = null, language = "de") }
        }
    }

    @Test
    fun anAnswerThatIsNoJsonIsUnavailable() = runTest {
        server.enqueue(ok("<html><body>Bad Gateway</body></html>"))
        assertThrows(SourceUnavailableException::class.java) {
            kotlinx.coroutines.runBlocking { geocoder.search("Graben", near = null, language = "de") }
        }
    }

    @Test
    fun theBiasIsRoundedToAboutOneHundredMeters() = runTest {
        server.enqueue(ok(fixture("photon/photon_stephansdom_de.json")))

        geocoder.search("Stephansdom", near = LatLon(48.196612345, 16.338149999), language = "de")

        val url = server.takeRequest().url
        assertEquals("48.197", url.queryParameter("lat"))
        assertEquals("16.338", url.queryParameter("lon"))
        // Southern and western positions keep their sign.
        server.enqueue(ok(fixture("photon/photon_stephansdom_de.json")))
        geocoder.search("Stephansdom", near = LatLon(-33.8688197, -0.0004), language = "de")
        val west = server.takeRequest().url
        assertEquals("-33.869", west.queryParameter("lat"))
        assertEquals("-0.000", west.queryParameter("lon"))
    }
}
