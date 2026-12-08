package app.brokoli5191.umweg.core.data.net

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ThrottleTest {
    @Test
    fun callsRunOneAtATimeAndAtLeastTheIntervalApart() = runTest {
        // The throttle's clock is the test's virtual clock, in nanoseconds.
        val throttle = Throttle(1.seconds) { testScheduler.currentTime * 1_000_000 }
        val started = mutableListOf<Long>()
        List(3) {
            async { throttle.run { started += currentTime } }
        }.awaitAll()
        assertEquals(listOf(0L, 1_000L, 2_000L), started)
    }

    @Test
    fun theIntervalCountsFromTheEndOfTheCallBefore() = runTest {
        // A call that took a while has not used the interval up: counted from its start, the next
        // request could reach the server less than a second after it, if it got there late.
        val throttle = Throttle(1.seconds) { testScheduler.currentTime * 1_000_000 }
        val started = mutableListOf<Long>()
        List(3) {
            async {
                throttle.run {
                    started += currentTime
                    delay(400)
                }
            }
        }.awaitAll()
        assertEquals(listOf(0L, 1_400L, 2_800L), started)
        // A call that fails is followed by the interval too.
        runCatching { throttle.run { error("timeout") } }
        val failedAt = currentTime
        throttle.run { assertEquals(failedAt + 1_000L, currentTime) }
    }

    @Test
    fun aCallAfterAPauseDoesNotWait() = runTest {
        val throttle = Throttle(1.seconds) { testScheduler.currentTime * 1_000_000 }
        throttle.run { }
        delay(5_000)
        val before = currentTime
        throttle.run { }
        assertEquals(before, currentTime)
    }
}
