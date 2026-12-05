package app.brokoli5191.umweg.core.data.visit

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Member
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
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
class VisitsTest {
    private lateinit var database: VisitDatabase
    private var now = 1_700_000_000_000L
    private lateinit var visits: Visits

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VisitDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .build()
        visits = Visits(database) { now }
    }

    @After
    fun tearDown() = database.close()

    private fun place(id: String, wikidata: String? = null, source: SourceKind = SourceKind.OpenStreetMap) =
        Poi(id, Category.Art, LatLon(48.2, 16.37), Attribution(source, "ODbL"), wikidata = wikidata)

    @Test
    fun aPlaceWalkedPastIsKnownByItsIdAndItsItemForAMonth() = runTest {
        visits.record(listOf(place("osm:node/1", wikidata = "Q1"), place("osm:node/2")))

        now += 29.days.inWholeMilliseconds
        val recent = visits.recent()
        assertTrue(place("osm:node/1") in recent)
        // The same place from another source.
        assertTrue(place("wikipedia:de:7", wikidata = "Q1", source = SourceKind.Wikipedia) in recent)
        assertTrue(place("osm:node/2") in recent)
        assertFalse(place("osm:node/3") in recent)

        // Walked past again: remembered from then on.
        visits.record(listOf(place("osm:node/2")))
        now += 2.days.inWholeMilliseconds
        val later = visits.recent()
        assertFalse(place("osm:node/1") in later)
        assertFalse(place("wikipedia:de:7", wikidata = "Q1") in later)
        assertTrue(place("osm:node/2") in later)

        // What is forgotten is gone from the database too.
        assertEquals(listOf("osm:node/2"), database.dao().placesSince(0))
    }

    @Test
    fun nothingWalkedIsNothingRecent() = runTest {
        visits.record(emptyList())
        now += 1.hours.inWholeMilliseconds
        assertFalse(place("osm:node/1") in visits.recent())
        assertFalse(place("osm:node/1") in RecentVisits.None)
    }

    private fun bundle(vararg ids: String) =
        place(ids.first()).copy(members = ids.map { Member(it, null) }, group = "stolperstein|a|1")

    @Test
    fun walkingPastABundleRecordsEveryStoneInIt() = runTest {
        visits.record(listOf(bundle("osm:node/2", "osm:node/3", "osm:node/5")))
        assertEquals(listOf("osm:node/2", "osm:node/3", "osm:node/5"), database.dao().placesSince(0).sorted())

        val recent = visits.recent()
        // A stone seen on its own later is known, and so is the bundle with another stone added.
        assertTrue(place("osm:node/3") in recent)
        assertTrue(place("osm:node/5") in recent)
        assertTrue(bundle("osm:node/2", "osm:node/3", "osm:node/4", "osm:node/5") in recent)
        assertFalse(place("osm:node/4") in recent)
        assertFalse(bundle("osm:node/8", "osm:node/9") in recent)
    }

    @Test
    fun aStoneWalkedPastMakesALaterBundleOfItKnown() = runTest {
        visits.record(listOf(place("osm:node/7")))
        val recent = visits.recent()
        // Not the bundle's own id, only a member's.
        assertTrue(bundle("osm:node/6", "osm:node/7") in recent)
        assertFalse(bundle("osm:node/6", "osm:node/8") in recent)
    }

    @Test
    fun theKeysOfABundleAreItsIdAndItsMembersOnce() {
        assertEquals(
            listOf("osm:node/2", "osm:node/3", "wikidata:Q9"),
            RecentVisits.keys(bundle("osm:node/2", "osm:node/3").copy(wikidata = "Q9")),
        )
        assertEquals(listOf("osm:node/1"), RecentVisits.keys(place("osm:node/1")))
    }
}
