package app.brokoli5191.umweg.core.data.net

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Honors `Retry-After` on 429 and 503 answers, as the Wikimedia and FOSSGIS policies ask: until
 * the time a host named, requests to it fail at once with [SourceUnavailableException] instead
 * of adding load. The wait is kept in memory and capped at [MAX_WAIT_MILLIS].
 */
class RetryAfterInterceptor(private val clock: () -> Long = System::currentTimeMillis) : Interceptor {
    private val blockedUntil = ConcurrentHashMap<String, Long>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val host = chain.request().url.host
        val until = blockedUntil[host]
        if (until != null) {
            val left = until - clock()
            if (left > 0) throw SourceUnavailableException("$host asked to wait ${(left + 999) / 1000} s more")
            blockedUntil.remove(host, until)
        }
        val response = chain.proceed(chain.request())
        if (response.code == 429 || response.code == 503) {
            val wait = waitMillis(response.header("Retry-After"), clock())
            if (wait != null && wait > 0) blockedUntil[host] = clock() + wait.coerceAtMost(MAX_WAIT_MILLIS)
        }
        return response
    }

    companion object {
        const val MAX_WAIT_MILLIS = 60 * 60 * 1000L
    }
}

/** `Retry-After` as seconds or as an HTTP date, in milliseconds from [now]; null if unreadable. */
internal fun waitMillis(header: String?, now: Long): Long? {
    val value = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    value.toLongOrNull()?.let { return it.coerceAtLeast(0) * 1000 }
    return runCatching {
        ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() - now
    }.getOrNull()
}
