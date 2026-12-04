package app.brokoli5191.umweg.core.data.net

import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Lets calls through one at a time and at least [interval] apart. FOSSGIS allows routing
 * requests at most once per second (docs/DATA_SOURCES.md).
 */
internal class Throttle(
    private val interval: Duration,
    private val clock: () -> Long = System::nanoTime,
) {
    private val mutex = Mutex()
    private var last: Long? = null

    suspend fun <T> run(block: suspend () -> T): T = mutex.withLock {
        last?.let { previous ->
            val wait = previous + interval.inWholeNanoseconds - clock()
            if (wait > 0) delay(wait.nanoseconds)
        }
        try {
            block()
        } finally {
            last = clock()
        }
    }
}
