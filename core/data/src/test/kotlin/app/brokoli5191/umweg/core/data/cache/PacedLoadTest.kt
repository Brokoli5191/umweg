package app.brokoli5191.umweg.core.data.cache

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.net.HttpResult
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.data.poi.PoiSource
import app.brokoli5191.umweg.core.data.poi.WikimediaPacer
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A load of a wiki, whose requests wait for a turn twice: at the load's gate and at the
 * Wikimedia pacer. On [Dispatchers.Default], as the plan screen loads, so that a request that
 * waits and the one that fails run on different threads.
 */
@RunWith(RobolectricTestRunner::class)
class PacedLoadTest {
    private lateinit var database: PoiDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PoiDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    /**
     * Asks through [pacer] as the place search does. The first request fails after 0.4 s, with
     * an exception or ([status]) with an answer that is no success, which it turns into an
     * exception as `successBody` does. The failure goes on to the load only once another request
     * has had its turn at the pacer, sent or refused: as late as a busy thread could bring it.
     */
    private class PacedSource(private val pacer: WikimediaPacer, private val status: Boolean) : PoiSource {
        override val id = if (status) "paced-status" else "paced-exception"
        private val turns = AtomicInteger()
        private val nextTurn = CountDownLatch(1)

        /** Requests sent after the one that failed. */
        val sentAfter = AtomicInteger()

        /** Whether another request had its turn before the failure went on. */
        val raced = AtomicBoolean()

        override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
            val result = try {
                pacer.run {
                    if (turns.incrementAndGet() == 1) {
                        delay(400)
                        if (!status) throw IOException("connection reset")
                        HttpResult(503, "")
                    } else {
                        sentAfter.incrementAndGet()
                        nextTurn.countDown()
                        HttpResult(200, "")
                    }
                }
            } catch (e: IOException) {
                holdBack()
                throw e
            } catch (e: CancellationException) {
                nextTurn.countDown()
                throw e
            }
            if (!result.isSuccessful) {
                holdBack()
                throw SourceUnavailableException("paced answered HTTP ${result.code}", httpCode = result.code)
            }
            return PoiBatch()
        }

        /** Blocks the thread, not the coroutine, as a busy thread would: nothing can cancel it here. */
        private fun holdBack() {
            if (nextTurn.await(5, TimeUnit.SECONDS)) raced.set(true)
        }
    }

    @Test
    fun noRequestOfALoadIsSentAfterOneOfItFailed() = runBlocking {
        // Six cells, each a block of its own, two of them let through the gate at once.
        val sixCells = BoundingBox(south = 48.2001, west = 16.3601, north = 48.2099, east = 16.4199)
        for (status in listOf(false, true)) {
            val how = if (status) "an answer that is no success" else "an exception"
            val repository = PoiRepository(database.dao(), maxBlockCells = 1, parallelRequests = 2)
            val source = PacedSource(WikimediaPacer(), status)
            val loaded = withContext(Dispatchers.Default) { repository.load(source, sixCells, listOf("de")) }
            assertTrue("the load failed, with $how", loaded.failed)
            assertTrue("another request had its turn before the failure, with $how, went on", source.raced.get())
            assertEquals("requests sent after the one that failed with $how", 0, source.sentAfter.get())
        }
    }
}
