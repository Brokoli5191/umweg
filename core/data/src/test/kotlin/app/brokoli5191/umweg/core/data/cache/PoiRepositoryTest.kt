package app.brokoli5191.umweg.core.data.cache

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.fixture
import app.brokoli5191.umweg.core.data.net.QueryTooBigException
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.data.net.fetch
import app.brokoli5191.umweg.core.data.poi.OverpassPoiSource
import app.brokoli5191.umweg.core.data.poi.Counted
import app.brokoli5191.umweg.core.data.poi.PoiSource
import app.brokoli5191.umweg.core.data.poi.Details
import app.brokoli5191.umweg.core.data.poi.WikipediaDetails
import app.brokoli5191.umweg.core.data.poi.WikimediaPacer
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.poi.Article
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Member
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
    private var extraDatabase: PoiDatabase? = null

    /** Inside one 0.01° cell (48.20–48.21, 16.37–16.38), around its center. */
    private val box = BoundingBox(south = 48.2035, west = 16.3720, north = 48.2065, east = 16.3780)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PoiDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .build()
        repository = PoiRepository(database.dao(), clock = { now }, ticker = { now }, maxBlockCells = 2)
    }

    @After
    fun tearDown() {
        database.close()
        extraDatabase?.close()
    }

    /** Returns a place and a tree at the center of every box it is asked for, and counts the requests. */
    private class FakeSource(override val whole: Boolean = false, val dense: Boolean = false) : PoiSource {
        override val id = "fake"
        val boxes = mutableListOf<BoundingBox>()

        /** Every request, including those that failed. */
        val attempts = mutableListOf<BoundingBox>()
        var failing = false

        /** The server finds a query for a box too big when this says so. */
        var tooBig: (BoundingBox) -> Boolean = { false }

        /** Thrown instead of an answer, if set. */
        var error: Exception? = null

        /** Runs just before a request fails, e.g. to let the fake clock pass as a timeout does. */
        var beforeFailure: () -> Unit = {}

        /** Runs at the start of every request, given the number of requests so far; may throw. */
        var beforeFetch: (Int) -> Unit = {}

        override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
            attempts += box
            beforeFetch(attempts.size)
            if (failing) {
                beforeFailure()
                throw IOException("offline")
            }
            if (tooBig(box)) throw QueryTooBigException("runtime error: Query ran out of memory")
            error?.let {
                beforeFailure()
                throw it
            }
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

    /**
     * A source with [perCell] trees in every cell that returns at most [limit] and says how many
     * the box holds in all, as a WFS does.
     */
    private class CountingSource(val perCell: Int, val limit: Int, val reportsCount: Boolean = true) : PoiSource {
        override val id = "counting"
        val attempts = mutableListOf<BoundingBox>()

        override suspend fun fetch(box: BoundingBox, languages: List<String>) = fetchCounted(box, languages).batch

        override suspend fun fetchCounted(box: BoundingBox, languages: List<String>): Counted {
            attempts += box
            val cells = Math.round((box.north - box.south) / 0.01).toInt() * Math.round((box.east - box.west) / 0.01).toInt()
            val matched = cells * perCell
            val position = LatLon((box.south + box.north) / 2, (box.west + box.east) / 2)
            val trees = List(minOf(matched, limit)) { TreePoint("counting:${box.south}:${box.west}:$it", position) }
            return Counted(PoiBatch(trees = trees, truncated = matched >= limit), matched.takeIf { reportsCount })
        }
    }

    @Test
    fun aCutOffBlockWithAKnownCountIsAskedInEnoughPartsAtOnce() = runTest {
        val repository = PoiRepository(database.dao(), clock = { now }, maxBlockCells = 6)
        // 6 × 6 cells with 100 trees each; one request returns 500 of the 3600.
        val source = CountingSource(perCell = 100, limit = 500)
        val area = BoundingBox(south = 48.1801, west = 16.3401, north = 48.2399, east = 16.3999)
        val loaded = repository.load(source, area, listOf("de"))
        assertFalse(loaded.failed)
        // The block, then 3 × 3 parts of 2 × 2 cells (400 trees each) that fit: ten requests,
        // not the 21 of quartering again and again.
        assertEquals(10, source.attempts.size)
        assertEquals(3600, loaded.batch.trees.size)
        repository.load(source, area, listOf("de"))
        assertEquals(10, source.attempts.size)
    }

    @Test
    fun aCutOffBlockWithoutACountIsAskedInQuarters() = runTest {
        val repository = PoiRepository(database.dao(), clock = { now }, maxBlockCells = 6)
        val source = CountingSource(perCell = 100, limit = 500, reportsCount = false)
        val area = BoundingBox(south = 48.1801, west = 16.3401, north = 48.2399, east = 16.3999)
        repository.load(source, area, listOf("de"))
        // 1 block, 4 quarters (900 trees: cut off), each in 4 parts of 2 × 2 and 2 × 1 cells (400 at most).
        assertEquals(1 + 4 + 16, source.attempts.size)
    }

    /** 6 × 6 cells, and the 4 × 4 in their middle. */
    private val outer = BoundingBox(south = 48.1801, west = 16.3401, north = 48.2399, east = 16.3999)
    private val inner = BoundingBox(south = 48.1901, west = 16.3501, north = 48.2299, east = 16.3899)

    @Test
    fun aSquareTheSourceCutsOffIsAskedForWithoutTheCellsTheCacheHas() = runTest {
        val repository = PoiRepository(database.dao(), clock = { now }, maxBlockCells = 6)
        val source = CountingSource(perCell = 100, limit = 500)
        // The middle: 1,600 trees, cut off at 500, then in 4 parts of 400.
        repository.load(source, inner, listOf("de"))
        assertEquals(5, source.attempts.size)
        // Around it, the cache holds 1,600 trees in the square, more than a cut-off answer brought:
        // the ring is asked for as rectangles, and the rows of 600 trees in two parts each.
        val loaded = repository.load(source, outer, listOf("de"))
        assertFalse(loaded.failed)
        assertEquals(3600, loaded.batch.trees.size)
        val ring = source.attempts.drop(5)
        assertEquals(4 + 2 + 2, ring.size)
        assertTrue(ring.none { it.south < inner.north && it.north > inner.south && it.west < inner.east && it.east > inner.west })
    }

    @Test
    fun aSquareWithFewPlacesInTheCacheIsAskedForWholeEvenAfterACutOff() = runTest {
        val repository = PoiRepository(database.dao(), clock = { now }, maxBlockCells = 6)
        val source = CountingSource(perCell = 100, limit = 500)
        repository.load(source, inner, listOf("de"))
        // 4 cells in the middle of the square to the east: 400 trees, fewer than a cut-off answer.
        val east = BoundingBox(outer.south, outer.west + 0.06, outer.north, outer.east + 0.06)
        repository.load(source, BoundingBox(east.south + 0.02, east.west + 0.02, east.south + 0.0398, east.west + 0.0398), listOf("de"))
        assertEquals(5 + 1, source.attempts.size)
        // As whole squares are always asked for: the square, cut off, then 3 × 3 parts of 400.
        repository.load(source, east, listOf("de"))
        assertEquals(5 + 1 + 1 + 9, source.attempts.size)
        assertEquals(0.06, source.attempts[6].north - source.attempts[6].south, 1e-9)
    }

    @Test
    fun cellsTheCallerSkipsAreNotAskedFor() = runTest {
        val source = FakeSource()
        val area = BoundingBox(south = 48.2001, west = 16.3601, north = 48.2199, east = 16.3799)
        // The cell 48.20–48.21, 16.36–16.37 is skipped; a block with others to ask for still covers it.
        val loaded = repository.load(source, area, listOf("de")) { cell -> cell.south < 48.205 && cell.west < 16.365 }
        assertFalse(loaded.failed)
        assertEquals(1, source.boxes.size)
        assertEquals(0.02, source.boxes.single().north - source.boxes.single().south, 1e-9)
        val none = FakeSource()
        repository.load(none, area, listOf("de")) { true }
        assertEquals(0, none.attempts.size)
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
    fun aPlaceStoredBeforeBundlesStillDecodesAndABundleRoundTrips() = runTest {
        // A row as the app wrote it before `group` and `members` existed.
        val old = """{"id":"osm:node/5","category":"historic","position":{"lat":48.205,"lon":16.375},""" +
            """"attribution":{"source":"OpenStreetMap","license":"ODbL"},"name":"Anna Roth"}"""
        val bundle = Poi(
            "osm:node/9", Category.Historic, LatLon(48.2051, 16.3751), Attribution(SourceKind.OpenStreetMap, "ODbL"),
            members = listOf(Member("osm:node/9", "Berta Roth"), Member("osm:node/10", null)), group = "stolperstein|a|1",
        )
        val source = object : PoiSource {
            override val id = "bundles"
            override suspend fun fetch(box: BoundingBox, languages: List<String>) = PoiBatch(places = listOf(bundle))
        }
        repository.load(source, box, listOf("de"))
        assertEquals(listOf(bundle), repository.load(source, box, listOf("de")).batch.places)

        // The old row is read although the source is not asked (it fails).
        database.dao().replace("fake|de", 48.20, 16.37, 48.21, 16.38, listOf(PlaceRow("fake|de", "osm:node/5", 48.205, 16.375, old, now)), emptyList(), emptyList())
        val failing = FakeSource().apply { failing = true }
        val decoded = repository.load(failing, box, listOf("de")).batch.places.single()
        assertEquals("Anna Roth", decoded.name)
        assertNull(decoded.group)
        assertEquals(emptyList<Member>(), decoded.members)
        assertNull(decoded.park)
    }

    @Test
    fun aParkKeepsItsGroundInTheCache() = runTest {
        val park = Poi(
            "osm:way/9", Category.Park, LatLon(48.2051, 16.3751), Attribution(SourceKind.OpenStreetMap, "ODbL"), name = "Garden",
            park = ParkArea(listOf("_c`|@_c`|@_ibE?", "_ibE?"), "Mo-Su 06:00-21:00"),
        )
        val source = object : PoiSource {
            override val id = "parks"
            override suspend fun fetch(box: BoundingBox, languages: List<String>) = PoiBatch(places = listOf(park))
        }
        repository.load(source, box, listOf("de"))
        assertEquals(listOf(park), repository.load(source, box, listOf("de")).batch.places)
    }

    /**
     * A park is read for every box its ground reaches into: a park 1.2 km wide, its middle 410 m
     * east of the box asked for, and a statue on its ground inside the box. A walk in the box
     * keeps out of the park when it closes, and so out of the statue.
     */
    @Test
    fun aParkIsReadWhereverItsGroundReaches() = runTest {
        val ground = listOf(LatLon(48.200, 16.370), LatLon(48.200, 16.386), LatLon(48.210, 16.386), LatLon(48.210, 16.370), LatLon(48.200, 16.370))
        val park = Poi(
            "osm:way/1", Category.Park, LatLon(48.205, 16.378), Attribution(SourceKind.OpenStreetMap, "ODbL"), name = "Big park",
            park = ParkArea(listOf(Polyline.encode(ground)), "Mo-Su 06:00-21:00"),
        )
        val statue = Poi("osm:node/2", Category.Art, LatLon(48.2052, 16.3715), Attribution(SourceKind.OpenStreetMap, "ODbL"), name = "Statue")
        val source = object : PoiSource {
            override val id = "osm"
            override suspend fun fetch(box: BoundingBox, languages: List<String>) = PoiBatch(places = listOf(park, statue))
        }
        val read = repository.load(source, BoundingBox(48.2045, 16.3705, 48.2060, 16.3725), listOf("de")).batch.places
        assertEquals(listOf("osm:node/2", "osm:way/1"), read.map { it.id }.sorted())
        assertEquals(park, read.single { it.id == "osm:way/1" })
        // Once, where its middle lies in the box too.
        assertEquals(1, repository.load(source, BoundingBox(48.2045, 16.3705, 48.2060, 16.3790), listOf("de")).batch.places.count { it.id == "osm:way/1" })
        // Not beside its ground.
        assertTrue(repository.load(source, BoundingBox(48.2105, 16.3705, 48.2115, 16.3725), listOf("de")).batch.places.none { it.id == "osm:way/1" })
    }

    /**
     * The cache of the app before 1.2.0 (version 2, parks without their ground) starts empty: a
     * park in it could not be found closed nor kept as a stop for up to seven days.
     */
    @Test
    fun theCacheFromBeforeParksHadTheirGroundStartsEmpty() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("places.db")
        file.parentFile?.mkdirs()
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            for (sql in VERSION_2) old.execSQL(sql)
            old.execSQL("INSERT INTO places VALUES ('osm|de', 'osm:way/1', 48.205, 16.375, '{}', $now)")
            old.execSQL("INSERT INTO coverage VALUES ('osm|de', 1, $now)")
            old.version = 2
        }
        val db = PoiDatabase.open(context)
        extraDatabase = db
        assertEquals(emptyList<String>(), db.dao().places("osm|de", 48.0, 16.0, 49.0, 17.0))
        assertEquals(emptyList<Long>(), db.dao().freshCells("osm|de", listOf(1L), 0L))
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
        // cell from before again (no answer of the source was cut off, so its whole square).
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
    fun aQueryTheServerFindsTooBigIsAskedForOnceInQuarters() = runTest {
        val source = FakeSource()
        source.tooBig = { it.north - it.south > 0.011 || it.east - it.west > 0.011 }
        val area = BoundingBox(south = 48.2001, west = 16.3601, north = 48.2199, east = 16.3799)
        val loaded = repository.load(source, area, listOf("de"))
        assertFalse(loaded.failed)
        assertEquals(5, source.attempts.size)
        assertEquals(4, loaded.batch.places.size)
    }

    @Test
    fun aQuarterThatIsTooBigAgainStopsTheLoad() = runTest {
        val source = FakeSource()
        // Every box with the cell at 48.205, 16.375 is too big, the whole block and its quarter.
        source.tooBig = { it.south <= 48.2051 && it.north >= 48.2051 && it.west <= 16.3751 && it.east >= 16.3751 }
        val area = BoundingBox(south = 48.2001, west = 16.3701, north = 48.2199, east = 16.3899)
        val loaded = repository.load(source, area, listOf("de"))
        assertTrue(loaded.failed)
        // The block, then its quarters up to the failing one (which fails again); none after it.
        val last = source.attempts.last()
        assertTrue(source.tooBig(last))
        assertTrue(source.attempts.size <= 5)
        assertEquals(source.attempts.size - 2, source.boxes.size)
    }

    private fun BoundingBox.span() = maxOf(north - south, east - west)

    @Test
    fun onlyTheFirstTooBigBlockIsAskedWhole() = runTest {
        val source = FakeSource()
        var tooBigAnswers = 0
        source.tooBig = { (it.span() > 0.011).also { big -> if (big) tooBigAnswers++ } }
        // 2 × 4 cells: two blocks of 2 × 2.
        val area = BoundingBox(south = 48.2001, west = 16.3601, north = 48.2199, east = 16.3999)
        val loaded = repository.load(source, area, listOf("de"))
        assertFalse(loaded.failed)
        assertEquals(1, tooBigAnswers)
        // The first block whole, then its four cells; the second block only in cells.
        assertEquals(1 + 4 + 4, source.attempts.size)
        assertEquals(1, source.attempts.count { it.span() > 0.011 })
        assertEquals(8, source.boxes.size)
        assertEquals(8, loaded.batch.places.size)
    }

    @Test
    fun aTruncatedBlocksQuartersAfterATooBigOneAreAskedInPartsAtOnce() = runTest {
        val dense = PoiRepository(database.dao(), clock = { now }, maxBlockCells = 4)
        val source = FakeSource(dense = true)
        var tooBigAnswers = 0
        // The first quarter (2 × 2 cells at the south west) is too big.
        source.tooBig = { b ->
            (b.span() > 0.011 && b.span() < 0.031 && b.south < 48.205 && b.west < 16.365).also { if (it) tooBigAnswers++ }
        }
        val area = BoundingBox(south = 48.2001, west = 16.3601, north = 48.2399, east = 16.3999)
        val loaded = dense.load(source, area, listOf("de"))
        assertFalse(loaded.failed)
        assertEquals(1, tooBigAnswers)
        // The whole block (cut off), the first quarter (too big), then only single cells.
        assertEquals(1 + 1 + 16, source.attempts.size)
        assertEquals(16, loaded.batch.places.size)
        assertEquals(1, source.attempts.count { it.span() > 0.011 && it.span() < 0.031 })
        // A second too-big answer, for a single cell of another quarter, fails the load.
        val failing = FakeSource(dense = true)
        var answers = 0
        failing.tooBig = { b ->
            val first = b.span() > 0.011 && b.span() < 0.031 && b.south < 48.205 && b.west < 16.365
            val cell = b.span() < 0.011 && b.south > 48.229 && b.west > 16.389
            (first || cell).also { if (it) answers++ }
        }
        assertTrue(dense.load(failing, area, listOf("en")).failed)
        assertEquals(2, answers)
    }

    /**
     * A source whose requests take [millis] of virtual time and that notes how many run at once.
     * [failOn] makes that request (counted from 1) fail with what [failure] gives.
     */
    private class SlowSource(val millis: Long = 100) : PoiSource {
        override val id = "slow"
        val attempts = CopyOnWriteArrayList<BoundingBox>()
        val done = CopyOnWriteArrayList<BoundingBox>()
        private val running = java.util.concurrent.atomic.AtomicInteger()
        val most = java.util.concurrent.atomic.AtomicInteger()
        var failOn: Int? = null
        var failure: () -> Exception = { IOException("refused") }

        override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
            attempts += box
            val n = attempts.size
            most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
            try {
                kotlinx.coroutines.delay(millis)
                if (n == failOn) throw failure()
                done += box
                val center = LatLon((box.south + box.north) / 2, (box.west + box.east) / 2)
                return PoiBatch(places = listOf(Poi("slow:${center.lat},${center.lon}", Category.Art, center, Attribution(SourceKind.OpenStreetMap))))
            } finally {
                running.decrementAndGet()
            }
        }
    }

    /** Six cells in a row: six blocks with blocks of a single cell. */
    private val sixCells = BoundingBox(south = 48.2001, west = 16.3601, north = 48.2099, east = 16.4199)

    @Test
    fun theBlocksOfALoadAreAskedTwoAtATime() = runTest {
        val single = PoiRepository(database.dao(), clock = { now }, maxBlockCells = 1)
        val source = SlowSource()
        val loaded = single.load(source, sixCells, listOf("de"))
        assertFalse(loaded.failed)
        assertEquals(6, source.attempts.size)
        assertEquals(PoiRepository.PARALLEL_REQUESTS, source.most.get())
        assertEquals(6, loaded.batch.places.size)
    }

    @Test
    fun aFailureStartsNoFurtherRequestOfTheLoad() = runTest {
        val single = PoiRepository(database.dao(), clock = { now }, maxBlockCells = 1)
        val source = SlowSource()
        source.failOn = 1
        assertTrue(single.load(source, sixCells, listOf("de")).failed)
        // The first failed; only the one on its way with it was asked too.
        assertEquals(2, source.attempts.size)
        assertTrue(source.done.size <= 1)
    }

    /** Fails its first request after 20 ms; the others take 300 ms. Real time, for real threads. */
    private class FirstFailsSource : PoiSource {
        override val id = "first-fails"
        val started = java.util.concurrent.atomic.AtomicInteger()

        override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
            if (started.incrementAndGet() == 1) {
                kotlinx.coroutines.delay(20)
                throw IOException("refused")
            }
            kotlinx.coroutines.delay(300)
            return PoiBatch.Empty
        }
    }

    @Test
    fun noRequestStartsAfterAFailureOnTheAppsThreads() = runBlocking {
        // The plan screen loads on Dispatchers.Default: there a request waiting for its turn on
        // another thread could get it between the failure and the cancellation of the load.
        val loadsWithALateRequest = (1..50).count {
            val single = PoiRepository(database.dao(), maxBlockCells = 1)
            val source = FirstFailsSource()
            val loaded = withContext(Dispatchers.Default) { single.load(source, sixCells, listOf("de")) }
            assertTrue(loaded.failed)
            source.started.get() > 2
        }
        assertEquals(0, loadsWithALateRequest)
    }

    @Test
    fun aSlowFailureOfOneOfTwoRequestsAtOnceStartsTheBackOff() = runTest {
        var tick = 0L
        val single = PoiRepository(database.dao(), clock = { now }, ticker = { tick }, maxBlockCells = 1)
        val source = SlowSource()
        source.failOn = 2
        source.failure = {
            tick += PoiRepository.SLOW_FAILURE.inWholeMilliseconds
            IOException("timeout")
        }
        assertTrue(single.load(source, sixCells, listOf("de")).failed)
        val asked = source.attempts.size
        assertTrue(single.load(source, sixCells, listOf("de")).failed)
        assertEquals(asked, source.attempts.size)
    }

    @Test
    fun aBusyAnswerAmongRequestsAtOnceStartsTheBackOff() = runTest {
        val single = PoiRepository(database.dao(), clock = { now }, maxBlockCells = 1)
        val source = SlowSource()
        source.failOn = 2
        source.failure = { SourceUnavailableException("Overpass answered HTTP 429", httpCode = 429) }
        assertTrue(single.load(source, sixCells, listOf("de")).failed)
        val asked = source.attempts.size
        assertTrue(single.load(source, sixCells, listOf("de")).failed)
        assertEquals(asked, source.attempts.size)
    }

    @Test
    fun aBusyServerStopsTheLoadWithoutQuarters() = runTest {
        val source = FakeSource()
        source.error = SourceUnavailableException("runtime error: Dispatcher_Client::request_read_and_idx::timeout")
        val area = BoundingBox(south = 48.2001, west = 16.3601, north = 48.2199, east = 16.3799)
        assertTrue(repository.load(source, area, listOf("de")).failed)
        assertEquals(1, source.attempts.size)
    }

    @Test
    fun anotherFailureStopsTheLoadAtOnce() = runTest {
        val source = FakeSource()
        source.failing = true
        val large = BoundingBox(south = 48.195, west = 16.365, north = 48.215, east = 16.385)
        assertTrue(repository.load(source, large, listOf("de")).failed)
        assertEquals(1, source.attempts.size)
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
        val complete: suspend (Poi) -> Details = { calls++; Details(it.copy(text = Text("Ein Baumstamm voller Nägel.", "de"))) }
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

    private val stephansplatz = Poi(
        "osm:node/1", Category.Historic, LatLon(48.2085, 16.3731), Attribution(SourceKind.OpenStreetMap),
        name = "Stock im Eisen", wikidata = "Q1", article = Article("de", "Stock im Eisen"),
        image = Image(url = "https://commons.example/old.jpg", file = "Old.jpg"),
    )

    /** What completion adds: an extract, and the license of the picture. */
    private val complete: suspend (Poi) -> Details = {
        Details(
            it.copy(
                text = Text("Ein Baumstamm voller Nägel.", "de"),
                image = it.image?.copy(license = "CC BY-SA 4.0", credit = "Jemand"),
            ),
        )
    }

    @Test
    fun aCachedCompletionIsAppliedToThePlacePassedIn() = runTest {
        repository.details(stephansplatz, listOf("de"), complete = complete)
        // The place was merged anew: a better name and a description of its own from another source.
        val merged = stephansplatz.copy(name = "Stock-im-Eisen-Platz", year = 1533)
        var calls = 0
        val shown = repository.details(merged, listOf("de")) { calls++; Details(it) }
        assertEquals(0, calls)
        assertEquals("Stock-im-Eisen-Platz", shown.name)
        assertEquals(1533, shown.year)
        assertEquals("Ein Baumstamm voller Nägel.", shown.text?.value)
        assertEquals("CC BY-SA 4.0", shown.image?.license)
    }

    @Test
    fun aCachedCompletionMadeFromAnotherPictureIsNotUsed() = runTest {
        repository.details(stephansplatz, listOf("de"), complete = complete)
        val newPicture = stephansplatz.copy(image = Image(url = "https://commons.example/new.jpg", file = "New.jpg"))
        var calls = 0
        val shown = repository.details(newPicture, listOf("de")) { calls++; complete(it) }
        assertEquals(1, calls)
        assertEquals("New.jpg", shown.image?.file)
        assertEquals("CC BY-SA 4.0", shown.image?.license)
        // The new completion is the cached one now.
        assertEquals(shown, repository.details(newPicture, listOf("de")) { calls++; complete(it) })
        assertEquals(1, calls)
    }

    @Test
    fun aDetailRowOfTheFirstFormatIsIgnored() = runTest {
        // Version 1 stored the whole completed place.
        val old = stephansplatz.copy(text = Text("alt", "de"), image = Image(url = "https://commons.example/stale.jpg", file = "Old.jpg"))
        val json = kotlinx.serialization.json.Json.encodeToString(Poi.serializer(), old)
        database.dao().upsertDetail(DetailRow("osm:node/1|de", json, now))
        var calls = 0
        val shown = repository.details(stephansplatz, listOf("de")) { calls++; complete(it) }
        assertEquals(1, calls)
        assertEquals("Ein Baumstamm voller Nägel.", shown.text?.value)
        // A row that is no JSON at all, too.
        database.dao().upsertDetail(DetailRow("osm:node/1|en", "oops", now))
        repository.details(stephansplatz, listOf("en")) { calls++; complete(it) }
        assertEquals(2, calls)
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

    @Test
    fun anyFailureKeepsWhatTheCacheHas() = runTest {
        val source = FakeSource()
        repository.load(source, box, listOf("de"))
        now += 30.days.inWholeMilliseconds
        // An unreadable answer, a full disk, a bug: all of them leave a failed source.
        val errors = listOf(
            SerializationException("not json"),
            IllegalStateException("unexpected"),
            IllegalArgumentException("unexpected"),
            android.database.sqlite.SQLiteFullException("database or disk is full"),
        )
        for (error in errors) {
            source.error = error
            now += PoiRepository.FAILURE_BACK_OFF.inWholeMilliseconds
            val loaded = repository.load(source, box, listOf("de"))
            assertTrue(error.toString(), loaded.failed)
            assertEquals(listOf("de-1"), loaded.batch.places.map { it.name })
        }
    }

    @Test
    fun aCancelledLoadIsNotAFailedSource() = runTest {
        val source = FakeSource()
        source.error = CancellationException("cancelled")
        assertThrows(CancellationException::class.java) { kotlinx.coroutines.runBlocking { repository.load(source, box, listOf("de")) } }
    }

    /** Every failure of this source takes [PoiRepository.SLOW_FAILURE] by the fake clock, like a server that does not answer. */
    private fun FakeSource.slowly() {
        beforeFailure = { now += PoiRepository.SLOW_FAILURE.inWholeMilliseconds }
    }

    @Test
    fun aFailureThatComesAtOnceStartsNoBackOff() = runTest {
        // No network for a moment: the request fails in no time.
        val source = FakeSource().apply { failing = true }
        assertTrue(repository.load(source, box, listOf("de")).failed)
        assertTrue(repository.load(source, box, listOf("de")).failed)
        assertEquals(2, source.attempts.size)
        // The network is back: the very next load gets the places.
        source.failing = false
        val loaded = repository.load(source, box, listOf("de"))
        assertFalse(loaded.failed)
        assertEquals(3, source.attempts.size)
        assertEquals(1, loaded.batch.places.size)
    }

    @Test
    fun aWaitInTheHttpClientsQueueIsNoPartOfARequestsTime() = runTest {
        // The client sends one call to a host at a time. The first block's request takes 1 s,
        // 12 s on a monotonic clock that runs 12 times faster; the second waits for it in the
        // client's queue and then fails after 0.2 s of its own (2.4 s on that clock), time
        // enough for the first block to be stored. That is no slow failure: no back-off.
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse.Builder().code(200).body("{}").headersDelay(1_000, TimeUnit.MILLISECONDS).build())
            server.enqueue(MockResponse.Builder().code(500).headersDelay(200, TimeUnit.MILLISECONDS).build())
            repeat(2) { server.enqueue(MockResponse.Builder().code(200).body("{}").build()) }
            val client = OkHttpClient.Builder().dispatcher(Dispatcher().apply { maxRequestsPerHost = 1 }).build()
            val source = object : PoiSource {
                override val id = "http"

                override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
                    client.fetch(Request.Builder().url(server.url("/")).build()).successBody("test")
                    return PoiBatch.Empty
                }
            }
            val fast = PoiRepository(database.dao(), clock = { now }, ticker = { System.nanoTime() / 83_333 }, maxBlockCells = 1)
            val twoCells = BoundingBox(south = 48.2035, west = 16.3720, north = 48.2065, east = 16.3880)
            assertTrue(fast.load(source, twoCells, listOf("de")).failed)
            assertEquals(2, server.requestCount)
            // Asked again at once.
            val again = fast.load(source, twoCells, listOf("de"))
            assertTrue("requests of the second load: ${server.requestCount - 2}", server.requestCount > 2)
            assertFalse(again.failed)
        } finally {
            server.close()
        }
    }

    /**
     * A repository with a monotonic clock of its own, [tick], apart from the cache's [now]. One
     * request at a time, so that the requests come in a known order.
     */
    private fun withTicker(tick: () -> Long) = PoiRepository(database.dao(), clock = { now }, ticker = tick, maxBlockCells = 2, parallelRequests = 1)

    /** Six cells wide: three blocks of two cells. */
    private val wide = BoundingBox(south = 48.2035, west = 16.3720, north = 48.2065, east = 16.4280)

    @Test
    fun blocksThatEachTookAWhileAndAThirdThatFailsAtOnceStartNoBackOff() = runTest {
        var tick = 0L
        val repository = withTicker { tick }
        val source = FakeSource()
        source.beforeFetch = { n ->
            if (n == 3) throw IOException("refused")
            tick += 5_000
        }
        // 5 s + 5 s + 0 s: the load took 10 s, but the request that failed took no time.
        assertTrue(repository.load(source, wide, listOf("de")).failed)
        assertEquals(3, source.attempts.size)
        source.beforeFetch = { throw IOException("refused") }
        assertTrue(repository.load(source, wide, listOf("de")).failed)
        assertTrue(source.attempts.size > 3)
    }

    @Test
    fun aSlowRequestThatFailsStartsTheBackOffWhateverTheLoadBefore() = runTest {
        var tick = 0L
        val repository = withTicker { tick }
        val source = FakeSource()
        source.beforeFetch = { n ->
            if (n == 2) {
                tick += PoiRepository.SLOW_FAILURE.inWholeMilliseconds
                throw IOException("timeout")
            }
        }
        assertTrue(repository.load(source, wide, listOf("de")).failed)
        assertEquals(2, source.attempts.size)
        assertTrue(repository.load(source, wide, listOf("de")).failed)
        assertEquals(2, source.attempts.size)
    }

    @Test
    fun aBusyServerStartsTheBackOffHoweverFastItAnswered() = runTest {
        for (code in listOf(429, 503, 504)) {
            repository.forgetFailures()
            val source = FakeSource().apply { error = SourceUnavailableException("busy", httpCode = code) }
            assertTrue(repository.load(source, box, listOf("de")).failed)
            assertTrue(repository.load(source, box, listOf("de")).failed)
            assertEquals("HTTP $code", 1, source.attempts.size)
        }
    }

    @Test
    fun aFastOtherHttpErrorStartsNoBackOff() = runTest {
        val source = FakeSource().apply { error = SourceUnavailableException("broken", httpCode = 500) }
        repository.load(source, box, listOf("de"))
        repository.load(source, box, listOf("de"))
        assertEquals(2, source.attempts.size)
    }

    @Test
    fun aFailureJustUnderTheLimitStartsNoBackOffAndOneAtTheLimitDoes() = runTest {
        val source = FakeSource().apply { failing = true }
        source.beforeFailure = { now += PoiRepository.SLOW_FAILURE.inWholeMilliseconds - 1 }
        repository.load(source, box, listOf("de"))
        repository.load(source, box, listOf("de"))
        assertEquals(2, source.attempts.size)
        source.slowly()
        repository.load(source, box, listOf("de"))
        repository.load(source, box, listOf("de"))
        assertEquals(3, source.attempts.size)
    }

    @Test
    fun aSlowFailureStartsTheBackOffAndAFastOneAfterItDoesNotExtendIt() = runTest {
        val source = FakeSource().apply { failing = true; slowly() }
        repository.load(source, box, listOf("de"))
        assertEquals(1, source.attempts.size)
        // Once the back-off is over, a fast failure ends it for good.
        now += PoiRepository.FAILURE_BACK_OFF.inWholeMilliseconds
        source.beforeFailure = {}
        repository.load(source, box, listOf("de"))
        repository.load(source, box, listOf("de"))
        assertEquals(3, source.attempts.size)
    }

    @Test
    fun aFailedSourceIsNotAskedAgainWithinTheBackOff() = runTest {
        val source = FakeSource().apply { slowly() }
        repository.load(source, box, listOf("de"))
        now += 30.days.inWholeMilliseconds
        source.failing = true
        assertTrue(repository.load(source, box, listOf("de")).failed)
        assertEquals(2, source.attempts.size)

        // Within the back-off: no request, the cache's answer, still failed.
        now += PoiRepository.FAILURE_BACK_OFF.inWholeMilliseconds - 1
        val second = repository.load(source, box, listOf("de"))
        assertEquals(2, source.attempts.size)
        assertTrue(second.failed)
        assertEquals(listOf("de-1"), second.batch.places.map { it.name })

        // After it: asked again.
        now += 1
        assertTrue(repository.load(source, box, listOf("de")).failed)
        assertEquals(3, source.attempts.size)
    }

    @Test
    fun theBackOffHoldsPerSourceKey() = runTest {
        val source = FakeSource().apply { failing = true; slowly() }
        repository.load(source, box, listOf("de"))
        repository.load(source, box, listOf("en"))
        assertEquals(2, source.attempts.size)
        // A whole source has its own mark (a fresh repository: the fake shares its id).
        val other = PoiRepository(database.dao(), clock = { now }, ticker = { now })
        val whole = FakeSource(whole = true).apply { failing = true; slowly() }
        other.load(whole, box, listOf("de"))
        other.load(whole, box, listOf("de"))
        assertEquals(1, whole.attempts.size)
    }

    @Test
    fun forgettingFailuresAsksAgainAtOnce() = runTest {
        val source = FakeSource().apply { failing = true; slowly() }
        repository.load(source, box, listOf("de"))
        repository.load(source, box, listOf("de"))
        assertEquals(1, source.attempts.size)
        repository.forgetFailures()
        repository.load(source, box, listOf("de"))
        assertEquals(2, source.attempts.size)
    }

    @Test
    fun aSuccessEndsTheBackOff() = runTest {
        val source = FakeSource().apply { failing = true; slowly() }
        assertTrue(repository.load(source, box, listOf("de")).failed)
        now += PoiRepository.FAILURE_BACK_OFF.inWholeMilliseconds
        source.failing = false
        assertFalse(repository.load(source, box, listOf("de")).failed)
        // A new failure starts a new back-off from its own time, not the old one.
        now += 30.days.inWholeMilliseconds
        source.failing = true
        assertTrue(repository.load(source, box, listOf("de")).failed)
        assertEquals(3, source.attempts.size)
    }

    @Test
    fun aSlowCancelledLoadDoesNotStartTheBackOff() = runTest {
        val source = FakeSource().apply { slowly() }
        source.error = CancellationException("cancelled")
        assertThrows(CancellationException::class.java) { kotlinx.coroutines.runBlocking { repository.load(source, box, listOf("de")) } }
        source.error = null
        assertFalse(repository.load(source, box, listOf("de")).failed)
        assertEquals(2, source.attempts.size)
    }

    @Test
    fun aCancelledLoadDoesNotStartTheBackOff() = runTest {
        val source = FakeSource()
        source.error = CancellationException("cancelled")
        assertThrows(CancellationException::class.java) { kotlinx.coroutines.runBlocking { repository.load(source, box, listOf("de")) } }
        source.error = null
        val loaded = repository.load(source, box, listOf("de"))
        assertFalse(loaded.failed)
        assertEquals(2, source.attempts.size)
    }

    private fun MockWebServer.ok(body: String) = enqueue(MockResponse.Builder().code(200).body(body).build())

    @Test
    fun anOverpassRuntimeErrorKeepsTheCachedPlacesAndMarksNothingFresh() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val source = OverpassPoiSource(OkHttpClient(), server.url("/").toString())
            val area = BoundingBox(south = 48.2075, west = 16.37, north = 48.2095, east = 16.374)
            server.ok(fixture("overpass/overpass_places_stephansplatz.json"))
            val first = repository.load(source, area, listOf("de"))
            assertFalse(first.failed)
            assertTrue(first.batch.places.isNotEmpty())

            now += 8.days.inWholeMilliseconds
            // HTTP 200, no elements, "runtime error: Query ran out of memory", as Overpass really answers.
            server.ok(fixture("overpass/overpass_runtime_error.json"))
            val broken = repository.load(source, area, listOf("de"))
            assertTrue(broken.failed)
            assertEquals(first.batch, broken.batch)
            val key = "osm|de"
            val sevenDaysAgo = now - 7.days.inWholeMilliseconds
            assertTrue(database.dao().freshCells(key, Cells.covering(area), sevenDaysAgo).isEmpty())

            // So the next load, once the back-off is over, asks again, and a good answer replaces the cache.
            now += PoiRepository.FAILURE_BACK_OFF.inWholeMilliseconds
            server.ok(fixture("overpass/overpass_places_stephansplatz.json"))
            val again = repository.load(source, area, listOf("de"))
            assertFalse(again.failed)
            assertEquals(3, server.requestCount)
            assertEquals(first.batch.places.map { it.id }.toSet(), again.batch.places.map { it.id }.toSet())
        } finally {
            server.close()
        }
    }

    @Test
    fun detailsFromAFailedWikidataLookupAreShownButNotCached() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val base = server.url("/%s/w/api.php").toString().replace("%25s", "%s")
            val details = WikipediaDetails(OkHttpClient(), base, wikidataUrl = server.url("/wikidata/w/api.php").toString(), pacer = WikimediaPacer())
            val poi = Poi(
                id = "wikipedia:de:44568",
                category = Category.Notable,
                position = LatLon(48.20833333, 16.37222222),
                attribution = Attribution(SourceKind.Wikipedia, "CC BY-SA 4.0"),
                name = "Virgilkapelle",
                wikidata = "Q1516408",
                article = Article("de", "Virgilkapelle"),
            )
            val languages = listOf("en", "de")
            // Wikidata answers with an error: the place's own article is shown, in the wrong language.
            server.ok(fixture("wikipedia/geosearch_toobig_de.json"))
            server.ok(fixture("wikipedia/details_virgilkapelle_de.json"))
            val shown = repository.details(poi, languages) { details.complete(it, languages) }
            assertTrue(shown.text?.value.orEmpty().startsWith("Die Virgilkapelle"))
            assertEquals(2, server.requestCount)
            // Not cached: the next call asks again. Now Wikidata answers: no English article, which is an answer.
            server.ok("""{"entities":{"Q1516408":{"type":"item","id":"Q1516408"}}}""")
            server.ok(fixture("wikipedia/details_virgilkapelle_de.json"))
            assertEquals(shown, repository.details(poi, languages) { details.complete(it, languages) })
            assertEquals(4, server.requestCount)
            // That one is cached.
            repository.details(poi, languages) { details.complete(it, languages) }
            assertEquals(4, server.requestCount)
        } finally {
            server.close()
        }
    }

    @Test
    fun aFailedDetailsLookupIsNotCached() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val details = WikipediaDetails(OkHttpClient(), server.url("/%s/w/api.php").toString().replace("%25s", "%s"), pacer = WikimediaPacer())
            val poi = Poi(
                id = "wikipedia:de:44568",
                category = Category.Notable,
                position = LatLon(48.20833333, 16.37222222),
                attribution = Attribution(SourceKind.Wikipedia, "CC BY-SA 4.0"),
                name = "Virgilkapelle",
                article = Article("de", "Virgilkapelle"),
            )
            val languages = listOf("de", "en")
            // A real MediaWiki error answer: HTTP 200 with an `error` object.
            server.ok(fixture("wikipedia/geosearch_toobig_de.json"))
            assertThrows(SourceUnavailableException::class.java) {
                kotlinx.coroutines.runBlocking { repository.details(poi, languages) { details.complete(it, languages) } }
            }
            server.ok(fixture("wikipedia/details_virgilkapelle_de.json"))
            val completed = repository.details(poi, languages) { details.complete(it, languages) }
            assertTrue(completed.text?.value.orEmpty().startsWith("Die Virgilkapelle"))
            // Now cached.
            assertEquals(completed, repository.details(poi, languages) { details.complete(it, languages) })
            assertEquals(2, server.requestCount)
        } finally {
            server.close()
        }
    }

    /**
     * Behaves like SQLite before 3.32 (Android 9 to 11), which fails a statement with more than
     * 999 variables; Robolectric's SQLite is newer. Records how many cells each freshness query
     * got (Room binds one variable per cell, plus the key and the time).
     */
    private class OldSqliteDriver(private val delegate: SQLiteDriver) : SQLiteDriver by delegate {
        val cellsPerQuery = CopyOnWriteArrayList<Int>()

        override fun open(fileName: String): SQLiteConnection = Connection(delegate.open(fileName))

        private inner class Connection(private val connection: SQLiteConnection) : SQLiteConnection by connection {
            override fun prepare(sql: String): SQLiteStatement {
                val variables = sql.count { it == '?' }
                if (variables > 999) throw android.database.sqlite.SQLiteException("too many SQL variables")
                if ("cell IN" in sql) cellsPerQuery += variables - 2
                return connection.prepare(sql)
            }
        }
    }

    @Test
    fun aWalkOverManyCellsAsksForFreshCellsInChunks() = runTest {
        val driver = OldSqliteDriver(AndroidSQLiteDriver())
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PoiDatabase::class.java).setDriver(driver).build()
        extraDatabase = db
        // One block can hold the whole area: only the freshness query is split.
        val repository = PoiRepository(db.dao(), clock = { now }, maxBlockCells = 40)
        val source = FakeSource()

        // 40 × 30 = 1,200 cells.
        val walk = BoundingBox(south = 48.0005, west = 16.0005, north = 48.3995, east = 16.2995)
        val first = repository.load(source, walk, listOf("de"))
        assertFalse(first.failed)
        assertEquals(1, source.boxes.size)
        assertEquals(1, first.batch.places.size)
        assertEquals(listOf(900, 300), driver.cellsPerQuery.toList())

        // Fresh in every chunk: nothing is asked for again.
        assertFalse(repository.load(source, walk, listOf("de")).failed)
        assertEquals(1, source.boxes.size)
        assertTrue(driver.cellsPerQuery.all { it <= PoiRepository.MAX_CELLS_PER_QUERY })

        // Moved five cells east: 1,000 of its 1,200 cells are fresh, the 200 others (the five
        // columns at 16.30 to 16.35) are the only ones asked for.
        val moved = BoundingBox(south = 48.0005, west = 16.0505, north = 48.3995, east = 16.3495)
        val loaded = repository.load(source, moved, listOf("de"))
        assertFalse(loaded.failed)
        assertEquals(2, source.boxes.size)
        val asked = source.boxes.last()
        assertEquals(16.30, asked.west, 1e-9)
        assertEquals(16.35, asked.east, 1e-9)
        assertEquals(48.0, asked.south, 1e-9)
        assertEquals(48.4, asked.north, 1e-9)
        assertEquals(2, loaded.batch.places.size)
        assertTrue(driver.cellsPerQuery.all { it <= PoiRepository.MAX_CELLS_PER_QUERY })
    }

    private companion object {
        /** The cache's tables in version 2 (1.1), as Room made them. */
        val VERSION_2 = listOf(
            "CREATE TABLE IF NOT EXISTS `places` (`cacheKey` TEXT NOT NULL, `id` TEXT NOT NULL, `lat` REAL NOT NULL, `lon` REAL NOT NULL, `payload` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`cacheKey`, `id`))",
            "CREATE INDEX IF NOT EXISTS `index_places_cacheKey_lat_lon` ON `places` (`cacheKey`, `lat`, `lon`)",
            "CREATE TABLE IF NOT EXISTS `trees` (`cacheKey` TEXT NOT NULL, `id` TEXT NOT NULL, `lat` REAL NOT NULL, `lon` REAL NOT NULL, `species` TEXT, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`cacheKey`, `id`))",
            "CREATE INDEX IF NOT EXISTS `index_trees_cacheKey_lat_lon` ON `trees` (`cacheKey`, `lat`, `lon`)",
            "CREATE TABLE IF NOT EXISTS `coverage` (`cacheKey` TEXT NOT NULL, `cell` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`cacheKey`, `cell`))",
            "CREATE TABLE IF NOT EXISTS `details` (`id` TEXT NOT NULL, `payload` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '65514cb97e391592d863ebecf90f6b68')",
        )
    }
}
