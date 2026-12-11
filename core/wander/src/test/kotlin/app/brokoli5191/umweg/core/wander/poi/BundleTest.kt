package app.brokoli5191.umweg.core.wander.poi

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BundleTest {
    private val here = LatLon(48.2078, 16.3705)

    /** [meters] north of [here]. */
    private fun north(meters: Double) = LatLon(here.lat + meters / 111_195.0, here.lon)

    private fun stone(
        node: Long,
        name: String? = "Stone $node",
        at: LatLon = here,
        key: String = "$STONE_GROUP|spiegelgasse|3",
        category: Category = Category.Historic,
        image: Image? = null,
    ) = Poi(
        id = "osm:node/$node",
        category = category,
        position = at,
        attribution = Attribution(SourceKind.OpenStreetMap, "ODbL", link = "https://www.openstreetmap.org/node/$node"),
        name = name,
        text = Text("Inscription $node"),
        wikidata = "Q$node",
        year = 1942,
        image = image,
        group = key,
    )

    private val plain = Poi("osm:node/5", Category.Art, here, Attribution(SourceKind.OpenStreetMap), name = "Statue")

    @Test
    fun placesWithoutAStoneGroupPassThroughInOrder() {
        val other = plain.copy(id = "osm:node/1", group = "something else")
        val ownMembers = stone(2).copy(members = listOf(Member("osm:node/2"), Member("osm:node/3")))
        val places = listOf(plain, other, ownMembers)
        assertEquals(places, bundle(places))
        assertEquals(emptyList<Poi>(), bundle(emptyList()))
    }

    @Test
    fun aSingleStoneStaysTheOriginalPlace() {
        val one = stone(7)
        val result = bundle(listOf(plain, one))
        assertSame(plain, result[0])
        assertSame(one, result[1])
    }

    @Test
    fun stonesAtOneAddressBecomeOnePlace() {
        val a = stone(10, "Berta Adler", at = north(0.0), image = Image("https://example.org/a.jpg", file = "A.jpg"))
        val b = stone(9, "Anton Adler", at = north(1.0), image = Image("https://example.org/b.jpg", file = "B.jpg"))
        val c = stone(11, null, at = north(2.0), category = Category.Art)
        val d = stone(12, "anna Adler", at = north(3.0), image = Image("https://example.org/d.jpg"))
        val bundled = bundle(listOf(a, b, c, d)).single()

        // The lowest OSM number, compared as a number: 9 before 10.
        assertEquals("osm:node/9", bundled.id)
        assertEquals("https://www.openstreetmap.org/node/9", bundled.attribution.link)
        // Three Historic, one Art.
        assertEquals(Category.Historic, bundled.category)
        assertEquals(north(1.5).lat, bundled.position.lat, 1e-9)
        assertEquals(here.lon, bundled.position.lon, 1e-9)
        // By name regardless of case, nameless last.
        assertEquals(
            listOf(Member("osm:node/12", "anna Adler", d.position), Member("osm:node/9", "Anton Adler", b.position), Member("osm:node/10", "Berta Adler", a.position), Member("osm:node/11", null, c.position)),
            bundled.members,
        )
        assertTrue(bundled.isBundle)
        assertNull(bundled.name)
        assertNull(bundled.text)
        assertNull(bundled.wikidata)
        assertNull(bundled.article)
        assertNull(bundled.year)
        assertFalse(bundled.curated)
        assertFalse(bundled.enrichOnly)
        assertEquals("$STONE_GROUP|spiegelgasse|3", bundled.group)
        // The picture of the lowest id.
        assertEquals("B.jpg", bundled.image?.file)
    }

    @Test
    fun theCategoryIsTheMostCommonOneAndAtAnEvenSplitHistoric() {
        fun category(vararg categories: Category) =
            bundle(categories.mapIndexed { i, c -> stone(i + 1L, category = c) }).single().category
        assertEquals(Category.Art, category(Category.Art, Category.Art, Category.Historic))
        assertEquals(Category.Historic, category(Category.Art, Category.Historic))
        assertEquals(Category.Historic, category(Category.Art, Category.Park, Category.Historic, Category.Art, Category.Park, Category.Historic))
        // A tie without Historic: the first of the categories, so the answer does not move around.
        assertEquals(Category.Art, category(Category.Park, Category.Art))
    }

    @Test
    fun theFirstImageIsTheLowestIdsThatHasOne() {
        val image = Image("https://example.org/c.jpg", file = "C.jpg")
        val result = bundle(listOf(stone(3, image = image), stone(2), stone(1)))
        assertEquals(image, result.single().image)
        assertNull(bundle(listOf(stone(2), stone(1))).single().image)
    }

    @Test
    fun differentAddressesAreDifferentPlaces() {
        val result = bundle(
            listOf(
                stone(1), stone(2),
                stone(3, key = "$STONE_GROUP|spiegelgasse|5"), stone(4, key = "$STONE_GROUP|spiegelgasse|5"),
                stone(5, key = "$STONE_GROUP|spiegelgasse|7"),
            ),
        )
        assertEquals(listOf("osm:node/1", "osm:node/3", "osm:node/5"), result.map { it.id })
        assertEquals(listOf(2, 2, 0), result.map { it.members.size })
    }

    @Test
    fun aStoneFarFromTheFirstOneOfItsAddressIsAnotherAddress() {
        // 49 m from the first stone is at the address; 51 m is the same street name elsewhere.
        val first = stone(1, at = north(0.0))
        val near = stone(2, at = north(49.0))
        val far = stone(3, at = north(51.0))
        val farToo = stone(4, at = north(60.0))
        val result = bundle(listOf(first, near, far, farToo))
        assertEquals(listOf("osm:node/1", "osm:node/3"), result.map { it.id })
        assertEquals(listOf("osm:node/1", "osm:node/2"), result[0].members.map { it.id })
        assertEquals(listOf("osm:node/3", "osm:node/4"), result[1].members.map { it.id })
        // The 50 m are measured from the first stone, so a chain of stones does not grow the group.
        val chain = bundle((0..4).map { stone(it + 1L, at = north(it * 30.0)) })
        assertEquals(listOf("osm:node/1", "osm:node/3", "osm:node/5"), chain.map { it.id })
        assertEquals(listOf(2, 2, 0), chain.map { it.members.size })
    }

    @Test
    fun stonesWithoutAnAddressGatherWithinTenMetersOfTheFirstOne() {
        val none = STONE_GROUP
        val result = bundle(
            listOf(
                stone(1, key = none, at = north(0.0)),
                stone(2, key = none, at = north(9.0)),
                // 11 m from the first stone, although 2 m from the second: it starts a group.
                stone(3, key = none, at = north(11.0)),
                stone(4, key = none, at = north(12.0)),
                stone(5, key = none, at = north(500.0)),
            ),
        )
        assertEquals(listOf("osm:node/1", "osm:node/3", "osm:node/5"), result.map { it.id })
        assertEquals(listOf(2, 2, 0), result.map { it.members.size })
    }

    @Test
    fun aGroupWithoutAnAddressHoldsEightStonesAtMost() {
        val stones = (1..19).map { stone(it.toLong(), key = STONE_GROUP) }
        val result = bundle(stones)
        assertEquals(listOf("osm:node/1", "osm:node/9", "osm:node/17"), result.map { it.id })
        assertEquals(listOf(8, 8, 3), result.map { it.members.size })
        // At an address there is no cap.
        assertEquals(19, bundle((1..19).map { stone(it.toLong()) }).single().members.size)
    }

    @Test
    fun stonesWithAndWithoutAnAddressDoNotMix() {
        val result = bundle(listOf(stone(1), stone(2, key = STONE_GROUP), stone(3, key = STONE_GROUP)))
        assertEquals(listOf("osm:node/1", "osm:node/2"), result.map { it.id })
        assertEquals(listOf(0, 2), result.map { it.members.size })
    }

    @Test
    fun theResultDoesNotDependOnTheOrderOfTheInput() {
        val places = buildList {
            add(plain)
            add(plain.copy(id = "osm:node/6", name = "Fountain"))
            // An address in two places, one with a chain, stones without an address, and singles.
            for (i in 0 until 6) add(stone(100L + i, at = north(i * 20.0)))
            for (i in 0 until 12) add(stone(200L + i, key = STONE_GROUP, at = north(1000.0 + i * 1.5)))
            add(stone(300, key = "$STONE_GROUP|other|1", at = north(2000.0)))
            add(stone(9, key = "$STONE_GROUP|other|2", at = north(2000.0)))
            add(stone(10, key = "$STONE_GROUP|other|2", at = north(2001.0)))
        }
        val expected = bundle(places)
        val random = java.util.Random(7)
        repeat(25) {
            val shuffled = places.shuffled(random)
            val result = bundle(shuffled)
            // The other places keep the order they came in; the stones come after them, sorted by id.
            assertEquals(shuffled.filter { !it.group.orEmpty().startsWith(STONE_GROUP) }, result.take(2))
            assertEquals(expected.drop(2), result.drop(2))
            assertEquals(expected.drop(2).map { it.id }, expected.drop(2).map { it.id }.sortedBy { it.substringAfter('/').toLong() })
        }
    }

    @Test
    fun theCentroidIsTheMeanOfThePositions() {
        val result = bundle(listOf(stone(1, at = north(0.0)), stone(2, at = north(4.0)), stone(3, at = north(8.0)))).single()
        assertEquals(0.0, result.position.distanceTo(north(4.0)), 0.01)
    }

    @Test
    fun idsWithoutANumberFallBackToTheString() {
        val a = stone(1).copy(id = "x:b")
        val b = stone(1).copy(id = "x:a")
        val c = stone(1).copy(id = "osm:node/20")
        val result = bundle(listOf(a, b, c)).single()
        // Numbers first, then the rest as strings.
        assertEquals("osm:node/20", result.id)
        assertEquals(listOf("osm:node/20", "x:a", "x:b"), result.members.map { it.id })
    }
}
