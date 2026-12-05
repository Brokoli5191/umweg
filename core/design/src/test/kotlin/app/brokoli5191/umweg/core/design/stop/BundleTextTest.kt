package app.brokoli5191.umweg.core.design.stop

import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Member
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The title and the names of a bundle, in the language of the resources the test runs with. */
@RunWith(RobolectricTestRunner::class)
class BundleTextTest {
    private val resources get() = RuntimeEnvironment.getApplication().resources

    private fun poi(name: String? = null, members: List<Member> = emptyList()) =
        Poi("osm:node/1", Category.Historic, LatLon(48.2, 16.37), Attribution(SourceKind.OpenStreetMap), name = name, members = members)

    private fun members(vararg names: String?) = names.mapIndexed { i, name -> Member("osm:node/${i + 1}", name) }

    @Test
    fun aBundleIsTitledByItsCountInEnglish() {
        assertEquals("2 stumbling stones", poi(members = members("A", "B")).title(resources))
        assertEquals("21 stumbling stones", poi(members = members(*Array<String?>(21) { null })).title(resources))
    }

    @Test
    @Config(qualifiers = "de")
    fun aBundleIsTitledByItsCountInGerman() {
        assertEquals("2 Stolpersteine", poi(members = members("A", "B")).title(resources))
        assertEquals("21 Stolpersteine", poi(members = members(*Array<String?>(21) { null })).title(resources))
    }

    @Test
    fun theSingularFormsExistToo() {
        assertEquals("1 stumbling stone", resources.getQuantityString(R.plurals.stop_stones, 1, 1))
    }

    @Test
    @Config(qualifiers = "de")
    fun theGermanSingularToo() {
        assertEquals("1 Stolperstein", resources.getQuantityString(R.plurals.stop_stones, 1, 1))
    }

    @Test
    fun otherPlacesKeepTheirNameOrTheirCategory() {
        assertEquals("Stephansdom", poi(name = "Stephansdom").title(resources))
        assertEquals("history", poi().title(resources))
        // One member is no bundle: the place itself.
        assertEquals("history", poi(members = members("A")).title(resources))
        assertTrue(poi(members = members("A", "B")).hasOwnTitle)
        assertTrue(poi(name = "x").hasOwnTitle)
        assertFalse(poi().hasOwnTitle)
    }

    @Test
    fun theNamesAreListedTheWayTheLanguageWritesALongList() {
        assertEquals("Anna Roth, Karl Roth, and Eva Roth", poi(members = members("Anna Roth", "Karl Roth", "Eva Roth")).memberNames(Locale.US, resources))
        assertEquals("Anna Roth and Karl Roth", poi(members = members("Anna Roth", "Karl Roth")).memberNames(Locale.US, resources))
        assertEquals("Anna Roth, Karl Roth und Eva Roth", poi(members = members("Anna Roth", "Karl Roth", "Eva Roth")).memberNames(Locale.GERMANY, resources))
    }

    @Test
    fun atMostEightNamesAreListedAndTheRestIsCounted() {
        val names = (1..8).map { "N$it" }
        assertEquals("N1, N2, N3, N4, N5, N6, N7, and N8", poi(members = members(*names.toTypedArray())).memberNames(Locale.US, resources))
        assertEquals(
            "N1, N2, N3, N4, N5, N6, N7, N8, and 1 more",
            poi(members = members(*(names + "N9").toTypedArray())).memberNames(Locale.US, resources),
        )
        assertEquals(
            "N1, N2, N3, N4, N5, N6, N7, N8, and 4 more",
            poi(members = members(*(names + "N9" + "N10" + "N11" + "N12").toTypedArray())).memberNames(Locale.US, resources),
        )
    }

    @Test
    fun unnamedMembersAreOnlyCounted() {
        assertEquals("Anna Roth and 2 more", poi(members = members("Anna Roth", null, " ")).memberNames(Locale.US, resources))
        // Nothing to list: the title says how many.
        assertNull(poi(members = members(null, null)).memberNames(Locale.US, resources))
        assertNull(poi(name = "Stephansdom").memberNames(Locale.US, resources))
        assertNull(poi(members = members("Anna Roth")).memberNames(Locale.US, resources))
    }

    @Test
    @Config(qualifiers = "de")
    fun theCountOfTheRestIsGerman() {
        val named = poi(members = members("Anna Roth", "Karl Roth", null, null))
        assertEquals("Anna Roth, Karl Roth und 2 weitere", named.memberNames(Locale.GERMANY, resources))
    }
}
