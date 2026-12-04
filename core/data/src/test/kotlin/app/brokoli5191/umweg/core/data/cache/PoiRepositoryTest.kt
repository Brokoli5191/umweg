package app.brokoli5191.umweg.core.data.cache

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.poi.PoiSource
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import java.io.IOException
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PoiRepositoryTest {
    private lateinit var database: PoiDatabase
    private var now = 1_700_000_000_000L
    private lateinit var repository: PoiRepository

    /** Inside one 0.01° cell (48.20–48.21, 16.37–16.38), around its center. */
    private val box = BoundingBox(south = 48.2035, west = 16.3720, north = 48.2065, east = 16.3780)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PoiDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .build()
        repository = PoiRepository(database.dao(), clock = { now }, maxBlockCells = 2)
    }

    @After
    fun tearDown() = database.close()

    /** Returns a place and a tree at the center of every box it is asked for, and counts the requests. */
    private class FakeSource(override val whole: Boolean = false, val dense: Boolean = false) : PoiSource {
        override val id = "fake"
        val boxes = mutableListOf<BoundingBox>()
        var failing = false

        override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
            if (failing) throw IOException("offline")
            boxes += box
            val center = if (whole) LatLon(48.205, 16.375) else LatLon((box.south + box.north) / 2, (box.west + box.east) / 2)
            val name = "${languages.first()}-${boxes.size}"
            return PoiBatch(
                // A dense source fills its limit for anything larger than one cell.
                truncated = dense && (box.north - box.south > 0.011 || box.east - box.west > 0.011),
                places = listOf(
                    Poi("fake:${center.lat},${center.lon}", Category.Art, center, Attribution(SourceKind.OpenStreetMap), name = name),
                ),
                trees = listOf(TreePoint("fake-tree:${center.lat},${center.lon}", center, "Tilia")),
            )
        }
    }

    @Test
    fun asksOnceAndAnswersFromTheCache() = runTest {
        val source = FakeSource()
        val first = repository.load(source, box, listOf("de"))
        val second = repository.load(source, box, listOf("de"))
        assertEquals(1, source.boxes.size)
        assertFalse(first.failed)
        // The request covers the whole grid cell, not just the box.
        val asked = source.boxes.single()
        assertEquals(48.20, asked.south, 1e-9)
        assertEquals(48.21, asked.north, 1e-9)
        assertEquals(16.37, asked.west, 1e-9)
        assertEquals(16.38, asked.east, 1e-9)
        // The fake's place lies at the cell's center, inside the box.
        assertEquals(first.batch, second.batch)
        assertEquals(listOf("de-1"), second.batch.places.map { it.name })
        assertEquals(listOf("Tilia"), second.batch.trees.map { it.species })
    }

    @Test
    fun anotherLanguageOrderIsCachedApart() = runTest {
        val source = FakeSource()
        repository.load(source, box, listOf("de"))
        val english = repository.load(source, box, listOf("en", "de"))
        assertEquals(2, source.boxes.size)
        assertEquals(listOf("en-2"), english.batch.places.map { it.name })
        assertEquals(listOf("de-1"), repository.load(source, box, listOf("de")).batch.places.map { it.name })
    }

    @Test
    fun staleCellsAreAskedAgain() = runTest {
        val source = FakeSource()
        repository.load(source, box, listOf("de"))
        now += 6.days.inWholeMilliseconds
        repository.load(source, box, listOf("de"))
        assertEquals(1, source.boxes.size)
        now += 2.days.inWholeMilliseconds
        val reloaded = repository.load(source, box, listOf("de"))
        assertEquals(2, source.boxes.size)
        // Replaced, not added.
        assertEquals(listOf("de-2"), reloaded.batch.places.map { it.name })
    }

    @Test
    fun aFailureKeepsWhatTheCacheHas() = runTest {
        val source = FakeSource()
        repository.load(source, box, listOf("de"))
        now += 30.days.inWholeMilliseconds
        source.failing = true
        val loaded = repository.load(source, box, listOf("de"))
        assertTrue(loaded.failed)
        assertEquals(listOf("de-1"), loaded.batch.places.map { it.name })
    }

    @Test
    fun aLargeAreaIsAskedForInBlocksAndOnlyWhereMissing() = runTest {
        val source = FakeSource()
        repository.load(source, box, listOf("de"))
        // 3 × 3 cells with blocks of at most 2 × 2: four requests, one of them covering the
        // cell from before again.
        val large = BoundingBox(south = 48.195, west = 16.365, north = 48.215, east = 16.385)
        repository.load(source, large, listOf("de"))
        assertEquals(5, source.boxes.size)
        source.boxes.drop(1).forEach { b ->
            assertTrue(b.north - b.south <= 0.02 + 1e-9 && b.east - b.west <= 0.02 + 1e-9)
        }
        repository.load(source, large, listOf("de"))
        assertEquals(5, source.boxes.size)
    }

    @Test
    fun aCutOffAnswerIsAskedForAgainInQuarters() = runTest {
        val source = FakeSource(dense = true)
        // 2 × 2 cells, one block: cut off, so each cell is asked for on its own.
        val area = BoundingBox(south = 48.2001, west = 16.3601, north = 48.2199, east = 16.3799)
        val loaded = repository.load(source, area, listOf("de"))
        assertEquals(5, source.boxes.size)
        assertTrue(source.boxes.drop(1).all { it.north - it.south < 0.011 && it.east - it.west < 0.011 })
        // Only the answers for single cells are kept: one place at each cell's center.
        assertEquals(4, loaded.batch.places.size)
        repository.load(source, area, listOf("de"))
        assertEquals(5, source.boxes.size)
    }

    @Test
    fun aStaticFileIsFetchedOnceForEveryBox() = runTest {
        val source = FakeSource(whole = true)
        val inside = repository.load(source, box, listOf("de"))
        val elsewhere = repository.load(source, BoundingBox(47.0, 15.0, 47.1, 15.1), listOf("de"))
        assertEquals(1, source.boxes.size)
        assertEquals(1, inside.batch.places.size)
        assertTrue(elsewhere.batch.places.isEmpty())
    }

    @Test
    fun detailsAreCompletedOnce() = runTest {
        val poi = Poi("osm:node/1", Category.Historic, LatLon(48.2085, 16.3731), Attribution(SourceKind.OpenStreetMap), name = "Stock im Eisen")
        var calls = 0
        val complete: suspend (Poi) -> Poi = { calls++; it.copy(text = Text("Ein Baumstamm voller Nägel.", "de")) }
        val first = repository.details(poi, listOf("de", "en"), complete = complete)
        val second = repository.details(poi, listOf("de", "en"), complete = complete)
        assertEquals(1, calls)
        assertEquals(first, second)
        assertEquals("Ein Baumstamm voller Nägel.", second.text?.value)
        // Another language order is completed on its own.
        repository.details(poi, listOf("en", "de"), complete = complete)
        assertEquals(2, calls)
        now += 8.days.inWholeMilliseconds
        repository.details(poi, listOf("de", "en"), complete = complete)
        assertEquals(3, calls)
    }

    @Test
    fun purgeDropsOldRows() = runTest {
        val source = FakeSource()
        repository.load(source, box, listOf("de"))
        now += 31.days.inWholeMilliseconds
        repository.purge(olderThan = 30.days)
        source.failing = true
        val loaded = repository.load(source, box, listOf("de"))
        assertTrue(loaded.failed)
        assertTrue(loaded.batch.places.isEmpty())
    }
}
