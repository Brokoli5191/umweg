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
    fun aCallAfterAPauseDoesNotWait() = runTest {
        val throttle = Throttle(1.seconds) { testScheduler.currentTime * 1_000_000 }
        throttle.run { }
        delay(5_000)
        val before = currentTime
        throttle.run { }
        assertEquals(before, currentTime)
    }

    @Test
    fun theIntervalCountsFromTheStartOfTheCallBefore() = runTest {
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
        // A call that took 0.4 s leaves 0.6 s to wait, not a whole second more.
        assertEquals(listOf(0L, 1_000L, 2_000L), started)
    }

    @Test
    fun aCallLongerThanTheIntervalIsFollowedWhenItEndsNeverDuringIt() = runTest {
        val throttle = Throttle(1.seconds) { testScheduler.currentTime * 1_000_000 }
        val started = mutableListOf<Long>()
        List(3) {
            async {
                throttle.run {
                    started += currentTime
                    delay(1_500)
                }
            }
        }.awaitAll()
        assertEquals(listOf(0L, 1_500L, 3_000L), started)
    }
}
