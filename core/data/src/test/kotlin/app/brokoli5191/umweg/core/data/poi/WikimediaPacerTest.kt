package app.brokoli5191.umweg.core.data.poi

import app.brokoli5191.umweg.core.data.net.HttpResult
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WikimediaPacerTest {
    private fun TestScope.pacer() = WikimediaPacer { testScheduler.currentTime * 1_000_000 }

    @Test
    fun oneRequestAtATimeAndAtMost200AMinute() = runTest {
        val pacer = pacer()
        val started = mutableListOf<Long>()
        var running = 0
        var most = 0
        List(5) {
            async {
                pacer.run {
                    started += currentTime
                    most = maxOf(most, ++running)
                    delay(100)
                    running--
                    HttpResult(200, "", servedMillis = 100)
                }
            }
        }.awaitAll()
        assertEquals(1, most)
        // Quick answers: 0.3 s from the start of one request to the next.
        assertEquals(listOf(0L, 300L, 600L, 900L, 1_200L), started)
    }

    @Test
    fun aSlowAnswerIsFollowedByFiveSecondsWithoutARequest() = runTest {
        val pacer = pacer()
        val started = mutableListOf<Long>()
        pacer.run {
            started += currentTime
            delay(1_200)
            HttpResult(200, "", servedMillis = 1_200)
        }
        pacer.run {
            started += currentTime
            HttpResult(200, "", servedMillis = 1_000)
        }
        pacer.run {
            started += currentTime
            HttpResult(200, "")
        }
        // A second exactly is not more than a second.
        assertEquals(listOf(0L, 6_200L, 6_500L), started)
    }

    @Test
    fun aRequestThatFailsAfterAWhileIsFollowedByThePauseAQuickFailureIsNot() = runTest {
        val pacer = pacer()
        val started = mutableListOf<Long>()
        runCatching {
            pacer.run {
                started += currentTime
                delay(1_500)
                throw IOException("timeout")
            }
        }
        runCatching {
            pacer.run {
                started += currentTime
                throw IOException("no network")
            }
        }
        pacer.run {
            started += currentTime
            HttpResult(200, "")
        }
        assertEquals(listOf(0L, 6_500L, 6_800L), started)
    }

    @Test
    fun aRequestOfALoadThatFailedIsNotSentWhenItsTurnComes() = runTest {
        // The load's first request fails after 0.4 s, when the next one's interval is over: the
        // next gets the turn the moment the first lets go of it, before the failure can have
        // cancelled the load. It fails with an exception, or with an answer that is no success,
        // which the caller turns into one only after the pacer has let go.
        val failures = listOf<suspend () -> HttpResult>(
            { throw IOException("connection reset") },
            { HttpResult(503, "") },
        )
        for (failure in failures) {
            val pacer = pacer()
            val load = LoadFailure()
            val sent = mutableListOf<String>()
            val first = async(load) { runCatching { pacer.run { sent += "first"; delay(400); failure() } } }
            val second = async(load) { runCatching { pacer.run { sent += "second"; HttpResult(200, "") } } }
            val otherLoad = async(LoadFailure()) { pacer.run { sent += "another load's"; HttpResult(200, "") } }
            val detailSheet = async { pacer.run { sent += "the detail sheet's"; HttpResult(200, "") } }
            awaitAll(first, second, otherLoad, detailSheet)
            assertEquals(listOf("first", "another load's", "the detail sheet's"), sent)
            assertTrue(load.failed)
            assertTrue(second.await().exceptionOrNull() is CancellationException)
        }
    }
}
