package app.brokoli5191.umweg.core.data.places

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.cache.PoiDatabase
import app.brokoli5191.umweg.core.data.cache.PoiRepository
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.data.poi.Details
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
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The catalog with the shipped packs and lists, and fake sources. */
@RunWith(RobolectricTestRunner::class)
class PlacesTest {
    private lateinit var database: PoiDatabase
    private lateinit var places: Places
    private val asked = mutableListOf<Pair<String, List<String>>>()
    private val down = mutableSetOf<String>()

    /** The repository's clock; a source that is down takes [PoiRepository.SLOW_FAILURE] to fail, as a timeout does. */
    private var now = 1_700_000_000_000L

    /** Around the hand-picked examples of the `wien` pack. */
    private val inPack = BoundingBox(south = 48.205, west = 16.36, north = 48.215, east = 16.38)

    /** A city without a pack. */
    private val noPack = BoundingBox(south = 47.065, west = 15.43, north = 47.075, east = 15.445)

    private inner class Fake(override val id: String) : PoiSource {
        override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
            if (id in down) {
                now += PoiRepository.SLOW_FAILURE.inWholeMilliseconds
                throw SourceUnavailableException("$id is down")
            }
            asked += id to languages
            val middle = LatLon((box.south + box.north) / 2, (box.west + box.east) / 2)
            return PoiBatch(places = listOf(Poi("$id:1", Category.Art, middle, Attribution(SourceKind.OpenStreetMap))))
        }

        override fun treeCredit(languages: List<String>) = Attribution(SourceKind.CityData, name = "$id, ${languages.first()}")
    }

    /** A walk from Vienna into Lower Austria: the city's border runs through it at about 16.566. */
    private val acrossBorder = BoundingBox(south = 48.20, west = 16.55, north = 48.21, east = 16.60)

    /** OpenStreetMap's trees: two in Vienna, one outside, wherever it is asked. */
    private inner class FakeTrees(override val id: String) : PoiSource {
        private val trees = listOf(
            TreePoint("$id:vienna-1", LatLon(48.205, 16.555)),
            TreePoint("$id:vienna-2", LatLon(48.205, 16.56)),
            TreePoint("$id:outside", LatLon(48.205, 16.59)),
        )

        override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
            asked += id to languages
            return PoiBatch(trees = trees.filter { it.position in box })
        }
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PoiDatabase::class.java).setDriver(AndroidSQLiteDriver()).build()
        val root = File(checkNotNull(System.getProperty("umweg.rootDir"))).resolve("app/src/main/assets")
        places = Places(
            cities = { CityAssets.read(list = { root.resolve(it).list()?.toList().orEmpty() }, open = { root.resolve(it).takeIf(File::isFile)?.readText() }) },
            repository = PoiRepository(database.dao(), clock = { now }, ticker = { now }),
            global = listOf(Fake("osm"), Fake("wikipedia")),
            fallbackTrees = FakeTrees("osm-trees"),
            citySource = { pack, spec -> Fake("${pack.id}/${spec.id}") },
            complete = { poi, languages -> Details(poi.copy(text = Text("in ${languages.first()}", languages.first()))) },
        )
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun aCityUsesItsPackAndItsLanguages() = runTest {
        val found = places.find(inPack, appLanguage = "en")
        assertEquals(listOf("wien"), found.packs.map { it.id })
        assertEquals(listOf("en", "de"), found.languages)
        // The pack has a tree inventory, so OpenStreetMap's trees are not asked for.
        assertEquals(setOf("osm", "wikipedia", "wien/baumkataster", "wien/kunstwerke"), asked.map { it.first }.toSet())
        assertTrue(asked.all { it.second == listOf("en", "de") })
        // The pack's hand-picked examples come along, named in English.
        val curated = found.batch.places.filter { it.curated }
        assertEquals(3, curated.size)
        assertTrue(curated.all { it.id.startsWith("wien/curated:example-") && it.text?.language == "en" })
        assertEquals(emptyList<String>(), found.failed)
    }

    @Test
    fun outsideEveryPackOnlyTheGlobalSourcesRun() = runTest {
        val found = places.find(noPack, appLanguage = "de")
        assertTrue(found.packs.isEmpty())
        assertEquals(listOf("de", "en"), found.languages)
        assertEquals(setOf("osm", "wikipedia", "osm-trees"), asked.map { it.first }.toSet())
        assertTrue(found.batch.places.none { it.curated })
    }

    @Test
    fun aWalkOverTheBorderGetsOpenStreetMapTreesOutsideTheInventory() = runTest {
        val found = places.find(acrossBorder, appLanguage = "de")
        assertEquals(listOf("wien"), found.packs.map { it.id })
        // Part of the box lies outside the inventory's area: OpenStreetMap's trees are asked for ...
        assertTrue("osm-trees" in asked.map { it.first })
        // ... and only those outside the area are kept: no tree twice.
        assertEquals(listOf("osm-trees:outside"), found.batch.trees.map { it.id })
    }

    @Test
    fun aWalkInsideTheInventoryAreaDoesNotAskForOpenStreetMapTrees() = runTest {
        places.find(inPack, appLanguage = "de")
        assertTrue("osm-trees" !in asked.map { it.first })
    }

    @Test
    fun treesAreCreditedToTheirSource() = runTest {
        val found = places.find(inPack, appLanguage = "en")
        val tree = TreePoint("wien/baumkataster:42", LatLon(48.21, 16.37))
        assertEquals("wien/baumkataster, en", found.credit(tree)?.name)
        assertNull(found.credit(tree.copy(id = "elsewhere:1")))
    }

    @Test
    fun aFailingSourceIsNamedAndTheRestStillCounts() = runTest {
        down += "wikipedia"
        val found = places.find(inPack, appLanguage = "de")
        assertEquals(listOf("wikipedia"), found.failed)
        assertTrue(found.batch.places.any { it.id.startsWith("osm:") })
    }

    @Test
    fun aFailedSourceIsLeftAloneUntilForgetFailuresIsCalled() = runTest {
        down += "wikipedia"
        assertEquals(listOf("wikipedia"), places.find(inPack, appLanguage = "de").failed)
        down -= "wikipedia"
        // Within the back-off it is not asked, and still named as failed.
        assertEquals(listOf("wikipedia"), places.find(inPack, appLanguage = "de").failed)
        assertTrue(asked.none { it.first == "wikipedia" })
        places.forgetFailures()
        assertEquals(emptyList<String>(), places.find(inPack, appLanguage = "de").failed)
        assertTrue(asked.any { it.first == "wikipedia" })
    }

    @Test
    fun detailsAreCompletedPerLanguageOrder() = runTest {
        val poi = Poi("osm:node/1", Category.Historic, LatLon(48.2085, 16.3731), Attribution(SourceKind.OpenStreetMap))
        assertEquals("in de", places.details(poi, listOf("de", "en")).text?.value)
        assertEquals("in en", places.details(poi, listOf("en", "de")).text?.value)
    }
}
