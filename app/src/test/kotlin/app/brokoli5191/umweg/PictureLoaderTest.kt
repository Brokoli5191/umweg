package app.brokoli5191.umweg

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import coil3.request.ImageRequest
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The pictures' loader, as [UmwegApplication] makes it, without the app itself (MapLibre's native code). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PictureLoaderTest {
    private val server = MockWebServer()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    @Test
    fun atMostTwoPicturesAreAskedForAtATime() = runBlocking {
        val running = AtomicInteger()
        val most = AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                try {
                    Thread.sleep(300)
                } finally {
                    running.decrementAndGet()
                }
                return MockResponse.Builder().code(404).build()
            }
        }
        val context = ApplicationProvider.getApplicationContext<Application>()
        val loader = pictureLoader(context, OkHttpClient())
        // Five pictures asked for at once.
        List(5) { i ->
            async(Dispatchers.Default) { loader.execute(ImageRequest.Builder(context).data(server.url("/picture$i.jpg").toString()).build()) }
        }.awaitAll()
        assertEquals(5, server.requestCount)
        // Wikimedia's robot policy: at most two media requests at a time, for the whole app.
        assertEquals(2, most.get())
    }
}
