package app.brokoli5191.umweg.core.data.net

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class RetryAfterTest {
    private val server = MockWebServer()
    private var now = 1_000_000L
    private val client = OkHttpClient.Builder().addInterceptor(RetryAfterInterceptor { now }).build()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private suspend fun get(): Int = client.fetch(Request.Builder().url(server.url("/")).build()).code

    @Test
    fun waitsAsLongAsTheServerAsks() = runTest {
        server.enqueue(MockResponse.Builder().code(429).addHeader("Retry-After", "30").build())
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        assertEquals(429, get())
        now += 29_000
        try {
            get()
            fail("expected the host to be blocked")
        } catch (e: SourceUnavailableException) {
            // Nothing was sent.
            assertEquals(1, server.requestCount)
        }
        now += 1_000
        assertEquals(200, get())
        assertEquals(2, server.requestCount)
    }

    @Test
    fun withoutTheHeaderNothingIsBlocked() = runTest {
        server.enqueue(MockResponse.Builder().code(503).build())
        server.enqueue(MockResponse.Builder().code(200).build())
        assertEquals(503, get())
        assertEquals(200, get())
    }

    @Test
    fun readsSecondsAndDates() {
        assertEquals(120_000L, waitMillis("120", 0))
        val now = java.time.ZonedDateTime.parse("Fri, 04 Dec 2026 13:00:00 GMT", java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
            .toInstant().toEpochMilli()
        assertEquals(90_000L, waitMillis("Fri, 04 Dec 2026 13:01:30 GMT", now))
        assertNull(waitMillis("soon", now))
        assertNull(waitMillis(null, now))
    }
}
