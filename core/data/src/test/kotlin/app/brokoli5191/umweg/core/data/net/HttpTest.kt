package app.brokoli5191.umweg.core.data.net

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Dispatcher
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext

class HttpTest {
    private class Body(private val onClose: () -> Unit) : ResponseBody() {
        private val buffer = Buffer().writeUtf8("hello")
        override fun contentType(): MediaType? = null
        override fun contentLength(): Long = buffer.size
        override fun source(): BufferedSource = buffer
        override fun close() {
            onClose()
            super.close()
        }
    }

    /** A dispatcher that runs what it was given only when told to, on the thread that tells it. */
    private class Manual : CoroutineDispatcher() {
        private val queue = ArrayDeque<Runnable>()
        var running = false
            private set

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            synchronized(queue) { queue.addLast(block) }
        }

        fun runAll() {
            running = true
            while (true) (synchronized(queue) { queue.removeFirstOrNull() } ?: break).run()
            running = false
        }
    }

    /** OkHttp's calls, run only when told to. */
    private class ManualExecutor : AbstractExecutorService() {
        private val queue = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) {
            synchronized(queue) { queue.addLast(command) }
        }

        fun runAll() {
            while (true) (synchronized(queue) { queue.removeFirstOrNull() } ?: break).run()
        }

        override fun shutdown() = Unit
        override fun shutdownNow(): MutableList<Runnable> = mutableListOf()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }

    /** A client whose every call answers 200 "hello" with a body that reports its closing. */
    private fun client(onClose: () -> Unit, calls: ManualExecutor? = null) = OkHttpClient.Builder()
        .apply { if (calls != null) dispatcher(Dispatcher(calls)) }
        .addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(Body(onClose))
                .build()
        }
        .build()

    private val request = Request.Builder().url("http://localhost/").build()

    @Test
    fun readsTheBodyAndClosesTheResponse() = runTest {
        var closed = 0
        val result = client(onClose = { closed++ }).fetch(request)
        assertEquals(200, result.code)
        assertEquals("hello", result.body)
        assertEquals(1, closed)
    }

    @Test
    fun theTimeFromTheRequestToItsAnswersHeadersIsNoted() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(200).body("slow").headersDelay(300, TimeUnit.MILLISECONDS).build())
            val result = OkHttpClient().fetch(Request.Builder().url(server.url("/")).build())
            assertEquals("slow", result.body)
            assertTrue("${result.servedMillis} ms", result.servedMillis in 300L..5_000L)
            // An answer that came from no network took no server's time.
            assertEquals(0L, client(onClose = {}).fetch(request).servedMillis)
        } finally {
            server.close()
        }
    }

    @Test
    fun aResponseThatArrivesAsTheCallerIsCancelledIsClosedOnTheIoDispatcher() = runTest {
        val io = Manual()
        val calls = ManualExecutor()
        var closedOnIo: Boolean? = null
        val client = client(onClose = { closedOnIo = io.running }, calls = calls)
        val job = launch { client.fetch(request, io) }
        runCurrent() // the caller hands the exchange over to io
        io.runAll() // the call is enqueued
        calls.runAll() // the server answers; the answer waits for io
        job.cancel() // the caller goes away before io takes the answer
        io.runAll()
        runCurrent()
        assertTrue(job.isCancelled)
        // On the caller's thread (the main thread in the app) closing an unread body reads the socket.
        assertEquals("closed on io", true, closedOnIo)
    }
}
