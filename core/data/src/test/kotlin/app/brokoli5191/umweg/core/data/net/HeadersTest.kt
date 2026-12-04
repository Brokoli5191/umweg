package app.brokoli5191.umweg.core.data.net

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class HeadersTest {
    private val server = MockWebServer()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    @Test
    fun everyRequestNamesTheAppAndItsPage() {
        val client = OkHttpClient.Builder()
            .addInterceptor(UserAgentInterceptor("Umweg/0.1.0 (github.com/owner/repo)"))
            .addInterceptor(RefererInterceptor("https://github.com/owner/repo"))
            .build()
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        client.newCall(Request.Builder().url(server.url("/route")).build()).execute().close()
        val request = server.takeRequest()
        assertEquals("Umweg/0.1.0 (github.com/owner/repo)", request.headers["User-Agent"])
        assertEquals("https://github.com/owner/repo", request.headers["Referer"])
    }
}
