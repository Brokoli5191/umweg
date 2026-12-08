package app.brokoli5191.umweg.core.data.net

import java.io.IOException
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.EventListener
import okhttp3.Request
import okhttp3.Response

/**
 * A finished HTTP exchange with its body read. [servedMillis] is the time from sending the
 * request to its answer's headers, as the HTTP client noted them; 0 for an answer that came
 * from no network.
 */
internal class HttpResult(val code: Int, val body: String, val servedMillis: Long = 0) {
    val isSuccessful: Boolean get() = code in 200..299

    /** The body, or [SourceUnavailableException] if the server did not answer with success. */
    fun successBody(source: String): String =
        if (isSuccessful) body else throw SourceUnavailableException("$source answered HTTP $code", httpCode = code)
}

/**
 * A data source could not be reached or did not answer usefully. [httpCode] is the status the
 * server answered with, if it did.
 */
open class SourceUnavailableException(message: String, cause: Throwable? = null, val httpCode: Int? = null) : IOException(message, cause) {
    /** The server said it is busy or overloaded (429, 503, 504): asking again at once only adds load. */
    val serverBusy: Boolean get() = httpCode == 429 || httpCode == 503 || httpCode == 504
}

/**
 * The server answered, but the query timed out or ran out of memory. Asking for a smaller area
 * may work; other errors of the server's (it is too busy) are a plain [SourceUnavailableException].
 */
class QueryTooBigException(message: String) : SourceUnavailableException(message)

/**
 * Runs [request] without blocking the caller; cancelling the coroutine cancels the call.
 * Everything that touches the response happens on [io], closing it included: closing a body that
 * was not read to the end reads the rest from the socket, which the main thread must not do. So
 * the call is awaited on [io] too, and a response that arrives as the caller is cancelled is
 * closed there, not on the caller's thread. A [CallTimes] in the caller's context is told when
 * the call left the client's queue and when it ended.
 */
internal suspend fun Call.Factory.fetch(request: Request, io: CoroutineDispatcher = Dispatchers.IO): HttpResult =
    withContext(io) {
        val call = newCall(request)
        coroutineContext[CallTimes]?.let { call.addEventListener(it.listener) }
        // No suspension between the call's answer and the read: the response is always closed.
        call.await().use { response ->
            HttpResult(response.code, response.body.string(), response.receivedResponseAtMillis - response.sentRequestAtMillis)
        }
    }

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response) { _, value, _ -> value.close() }
            }
        },
    )
}

/**
 * How long the HTTP calls made in a coroutine with this in its context took on their own: from
 * the start of a call, or from when it left the client's queue if it had to wait there behind
 * other calls to the same host, to its end. By [ticker], milliseconds on a monotonic clock.
 */
internal class CallTimes(private val ticker: () -> Long) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<CallTimes>

    @Volatile
    private var started: Long? = null

    @Volatile
    private var ended: Long? = null

    /** The time of the last call that ended since [clear]; null if none did. */
    fun millis(): Long? {
        val start = started ?: return null
        val end = ended ?: return null
        return end - start
    }

    fun clear() {
        started = null
        ended = null
    }

    val listener: EventListener = object : EventListener() {
        override fun callStart(call: Call) {
            started = ticker()
            ended = null
        }

        // Only a call that waited in the queue gets this, as it leaves it.
        override fun dispatcherQueueEnd(call: Call, dispatcher: Dispatcher) {
            started = ticker()
        }

        override fun callEnd(call: Call) {
            ended = ticker()
        }

        override fun callFailed(call: Call, ioe: IOException) {
            ended = ticker()
        }
    }
}
