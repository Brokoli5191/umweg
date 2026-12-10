package app.brokoli5191.umweg.core.data.poi

import app.brokoli5191.umweg.core.data.net.HttpResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Lets requests to Wikimedia's action API through as its robot policy and rate limits ask of a
 * client that does not log in (docs/DATA_SOURCES.md): one at a time, below five a second and at
 * most 200 a minute, and none for five seconds after a request that took the server more than a
 * second. The limits count for all of Wikimedia's sites together, so every client of the action
 * API in the app (the place search, the detail sheet's article, Wikidata and Commons lookups) is
 * given the same pacer.
 *
 * @param clock nanoseconds on a monotonic clock.
 */
class WikimediaPacer internal constructor(private val clock: () -> Long) {
    constructor() : this(System::nanoTime)

    private val mutex = Mutex()

    /** When the next request may start, by [clock]; null before the first. */
    private var next: Long? = null

    /**
     * Runs [request] when its turn has come, the requests before it done. A request of a load
     * (a [LoadFailure] in the caller's context) is not sent but cancelled if another request of
     * the load failed while it waited; one that fails, with an exception or an answer that is no
     * success, marks its load failed before the next request gets the turn.
     */
    internal suspend fun run(request: suspend () -> HttpResult): HttpResult = mutex.withLock {
        next?.let { at ->
            val wait = at - clock()
            if (wait > 0) delay(wait.nanoseconds)
        }
        val load = currentCoroutineContext()[LoadFailure]
        if (load?.failed == true) throw CancellationException("Another request of the load failed")
        val start = clock()
        next = start + MIN_INTERVAL.inWholeNanoseconds
        try {
            request().also { result ->
                if (!result.isSuccessful) load?.failed = true
                if (result.servedMillis > SLOW.inWholeMilliseconds) pause()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            load?.failed = true
            // A request that failed only after a while (a timeout) may have been a hard one too.
            if (clock() - start > SLOW.inWholeNanoseconds) pause()
            throw e
        }
    }

    private fun pause() {
        next = clock() + PAUSE.inWholeNanoseconds
    }

    companion object {
        /** From the start of one request to the start of the next: 200 a minute at most. */
        val MIN_INTERVAL: Duration = 300.milliseconds

        /** A request the server took longer than this to answer ... */
        val SLOW: Duration = 1.seconds

        /** ... is followed by this long without a request. */
        val PAUSE: Duration = 5.seconds
    }
}
