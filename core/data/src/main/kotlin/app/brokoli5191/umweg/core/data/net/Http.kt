package app.brokoli5191.umweg.core.data.net

import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response

/** A finished HTTP exchange with its body read. */
internal class HttpResult(val code: Int, val body: String) {
    val isSuccessful: Boolean get() = code in 200..299

    /** The body, or [SourceUnavailableException] if the server did not answer with success. */
    fun successBody(source: String): String =
        if (isSuccessful) body else throw SourceUnavailableException("$source answered HTTP $code")
}

/** A data source could not be reached or did not answer usefully. */
open class SourceUnavailableException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * The server answered, but the query timed out or ran out of memory. Asking for a smaller area
 * may work; other errors of the server's (it is too busy) are a plain [SourceUnavailableException].
 */
class QueryTooBigException(message: String) : SourceUnavailableException(message)

/** Runs [request] without blocking the caller; cancelling the coroutine cancels the call. */
internal suspend fun Call.Factory.fetch(request: Request): HttpResult {
    val response = newCall(request).await()
    return withContext(Dispatchers.IO) { response.use { HttpResult(it.code, it.body.string()) } }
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
