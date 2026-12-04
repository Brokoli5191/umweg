package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TreeStretchesTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))
    private fun at(x: Double, y: Double) = frame.latLon(Vec(x, y))

    private val city = Attribution(SourceKind.CityData, "CC BY 4.0", name = "Trees")
    private val credit: (TreePoint) -> Attribution? = { city }

    /** [count] trees from ([x], [y]) every [spacing] m in the direction [degrees] (0 = east). */
    private fun row(
        prefix: String,
        count: Int,
        spacing: Double = 10.0,
        x: Double = 0.0,
        y: Double = 0.0,
        degrees: Double = 0.0,
        species: (Int) -> String? = { "Tilia cordata" },
    ): List<TreePoint> {
        val dx = cos(Math.toRadians(degrees)) * spacing
        val dy = sin(Math.toRadians(degrees)) * spacing
        return List(count) { i -> TreePoint("$prefix-${i.toString().padStart(3, '0')}", at(x + i * dx, y + i * dy), species(i)) }
    }

    @Test
    fun aRowOf150MetersIsOneStretchWithItsMidpointAndEnds() {
        val stretches = TreeStretches.find(row("r", 16), credit)
        val stretch = stretches.single()
        assertEquals(Category.Tree, stretch.poi.category)
        assertEquals(0.0, stretch.poi.position.distanceTo(at(75.0, 0.0)), 1.0)
        assertEquals(150.0, stretch.lengthMeters, 1.0)
        assertEquals("Tilia cordata", stretch.poi.text?.value)
        assertEquals(city, stretch.poi.attribution)
        assertEquals("trees:r-000", stretch.poi.id)
    }

    @Test
    fun tooShortOrTooSparseIsNoStretch() {
        // 100 m.
        assertTrue(TreeStretches.find(row("short", 11), credit).isEmpty())
        // 15 m apart: fewer than one tree per 12 m.
        assertTrue(TreeStretches.find(row("sparse", 15, spacing = 15.0), credit).isEmpty())
        // One tree is no row.
        assertTrue(TreeStretches.find(row("one", 1), credit).isEmpty())
    }

    @Test
    fun bothSidesOfAStreetAreOneStretch() {
        val north = row("n", 21, x = 0.0, y = 9.0)
        val south = row("s", 20, x = 5.0, y = -9.0, degrees = 1.0)
        val stretch = TreeStretches.find(north + south, credit).single()
        assertEquals(0.0, stretch.poi.position.distanceTo(at(100.0, 0.0)), 5.0)
        assertEquals(200.0, stretch.lengthMeters, 8.0)
    }

    @Test
    fun aCornerMakesTwoStretches() {
        val along = row("a", 16)
        val up = row("b", 16, x = 150.0, y = 12.0, degrees = 90.0)
        assertEquals(2, TreeStretches.find(along + up, credit).size)
    }

    @Test
    fun aRowGoesOnAcrossASideStreet() {
        // Two blocks of 80 m, a side street of 35 m between.
        val stretch = TreeStretches.find(row("w", 9) + row("e", 9, x = 115.0), credit).single()
        assertEquals(195.0, stretch.lengthMeters, 1.0)
        assertEquals(0.0, stretch.poi.position.distanceTo(at(97.5, 0.0)), 1.0)
        // Too wide a gap: two blocks too short each.
        assertTrue(TreeStretches.find(row("w", 9) + row("e", 9, x = 140.0), credit).isEmpty())
        // Not in line: another street.
        assertTrue(TreeStretches.find(row("w", 9) + row("e", 9, x = 115.0, y = 20.0), credit).isEmpty())
    }

    @Test
    fun aBendingRowIsCutAndEachStretchKeepsToItsTrees() {
        // 150 m east, a bend of 30 degrees over 100 m, 150 m on.
        val trees = buildList {
            var x = 0.0
            var y = 0.0
            var degrees = 0.0
            repeat(42) { i ->
                add(TreePoint("b-${i.toString().padStart(3, '0')}", at(x, y), "Tilia cordata"))
                if (i in 15 until 25) degrees -= 3.0
                x += 10 * cos(Math.toRadians(degrees))
                y += 10 * sin(Math.toRadians(degrees))
            }
        }
        val stretches = TreeStretches.find(trees, credit)
        assertEquals(2, stretches.size)
        for (stretch in stretches) {
            val (first, last) = checkNotNull(stretch.ends)
            for (point in listOf(first, last, stretch.poi.position)) {
                assertTrue("$point is off the row", trees.minOf { it.position.distanceTo(point) } < TreeStretches.MAX_BEND_METERS + 3)
            }
        }
    }

    @Test
    fun treesStandingAroundInAParkAreNoStretch() {
        val random = Random(7)
        val park = List(400) { i -> TreePoint("park-$i", at(random.nextDouble(0.0, 200.0), random.nextDouble(0.0, 200.0))) }
        assertTrue(TreeStretches.find(park, credit).isEmpty())
    }

    @Test
    fun aLongAvenueIsCutIntoParts() {
        val stretches = TreeStretches.find(row("long", 91), credit)
        assertEquals(3, stretches.size)
        stretches.forEach { assertEquals(300.0, it.lengthMeters, 1.0) }
    }

    @Test
    fun cultivarsOfOneSpeciesAreOneKind() {
        assertEquals("Tilia cordata", TreeStretches.speciesName("Tilia  cordata 'Greenspire' (common name)"))
        assertEquals("Platanus × hispanica", TreeStretches.speciesName("Platanus × hispanica [planted 1890]"))
        assertNull(TreeStretches.speciesName(" (unknown) "))
        val cultivars = row("c", 16) { i -> if (i % 2 == 0) "Tilia cordata 'Greenspire'" else "Tilia cordata (common name)" }
        assertEquals("Tilia cordata", TreeStretches.find(cultivars, credit).single().poi.text?.value)
    }

    @Test
    fun mixedSpeciesNameNothingAndTreesWithoutASourceMakeNoStop() {
        val mixed = row("m", 16) { i -> if (i % 2 == 0) "Tilia cordata" else "Acer platanoides" }
        assertNull(TreeStretches.find(mixed, credit).single().poi.text)
        // Of the trees with a species, 80 % share it.
        val mostly = row("o", 16) { i -> if (i < 13) "Tilia cordata" else if (i < 15) "Acer platanoides" else null }
        assertEquals("Tilia cordata", TreeStretches.find(mostly, credit).single().poi.text?.value)

        assertTrue(TreeStretches.find(row("x", 16), credit = { null }).isEmpty())
    }
}
