package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ClosedParksTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))

    private fun at(x: Double, y: Double) = frame.latLon(Vec(x, y))

    /** A square park 200 m wide with its corner at (0, 0), its place in the middle. */
    private fun park(id: String, hours: String?, x: Double = 0.0): Poi {
        val ring = listOf(at(x, 0.0), at(x + 200.0, 0.0), at(x + 200.0, 200.0), at(x, 200.0), at(x, 0.0))
        return place(id, x + 100.0, 100.0, Category.Park).copy(park = ParkArea(listOf(Polyline.encode(ring)), hours))
    }

    private fun place(id: String, x: Double, y: Double, category: Category = Category.Art) =
        Poi(id, category, at(x, y), Attribution(SourceKind.OpenStreetMap, "ODbL"))

    // 2026-12-07 is a Monday.
    private fun monday(hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, 7, hour, minute).atZone(ZoneOffset.UTC)

    private fun kept(candidates: List<Candidate>, places: List<Poi>, from: ZonedDateTime, until: ZonedDateTime) =
        withoutClosedParks(candidates, closedParks(places, from, until)).map { it.poi.id }

    @Test
    fun aParkClosedForTheWalkTakesWhatLiesInItAlong() {
        val garden = park("garden", "Mo-Su 06:00-21:00")
        val inside = place("statue", 50.0, 150.0)
        val outside = place("fountain", 250.0, 100.0)
        val stretch = Candidate(place("row", 150.0, 220.0, Category.Tree), at(150.0, 190.0) to at(150.0, 250.0))
        val candidates = listOf(garden, inside, outside).map { Candidate(it) } + stretch
        // An hour from half past nine at night: closed all of it.
        assertEquals(listOf("fountain"), kept(candidates, listOf(garden, inside, outside), monday(21, 30), monday(22, 30)))
        // In the morning, open throughout.
        assertEquals(listOf("garden", "statue", "fountain", "row"), kept(candidates, listOf(garden, inside, outside), monday(10), monday(11)))
        // A walk that would still be on its way when the gates close.
        assertEquals(listOf("fountain"), kept(candidates, listOf(garden, inside, outside), monday(20, 30), monday(21, 0)))
    }

    /** Hours that are not read may mean closed at any time; a park without hours is open. */
    @Test
    fun unreadableHoursAreClosedAndNoHoursAreOpen() {
        val sun = park("sun", "sunrise-sunset")
        val free = park("free", null, x = 400.0)
        val candidates = listOf(sun, free, place("in sun", 20.0, 20.0), place("in free", 420.0, 20.0)).map { Candidate(it) }
        assertEquals(listOf("free", "in free"), kept(candidates, listOf(sun, free), monday(12), monday(13)))
        assertFalse(checkNotNull(free.park).mayBeClosed(monday(2), monday(3)))
        assertTrue(checkNotNull(sun.park).mayBeClosed(monday(12), monday(13)))
    }

    /**
     * The park goes even where its place lies off its ground (the middle of an L), and whatever
     * its category; also with parks switched off, where the candidate no longer carries its ground.
     */
    @Test
    fun aClosedParkGoesWhereverItsPlaceIs() {
        val l = listOf(at(0.0, 0.0), at(120.0, 0.0), at(120.0, 30.0), at(30.0, 30.0), at(30.0, 120.0), at(0.0, 120.0), at(0.0, 0.0))
        val historic = place("castle park", 60.0, 60.0, Category.Historic).copy(park = ParkArea(listOf(Polyline.encode(l)), "closed"))
        assertEquals(emptyList<String>(), kept(listOf(Candidate(historic)), listOf(historic), monday(12), monday(13)))
        assertEquals(emptyList<String>(), kept(listOf(Candidate(historic.copy(park = null))), listOf(historic), monday(12), monday(13)))
    }

    /**
     * The minutes of the walk as the clocks show them where the park is: on the night the clocks
     * go forward, an hour's walk from 01:50 ends at 03:50 and meets a park that closes at 03:00;
     * on the night they go back, two hours from 01:30 end at the second 02:30, before it closes.
     */
    @Test
    fun theWalksMinutesAreReadOnTheParksClocks() {
        val vienna = ZoneId.of("Europe/Vienna")
        val night = ParkArea(emptyList(), "Mo-Su 06:00-03:00")
        val spring = LocalDateTime.of(2027, 3, 28, 1, 50).atZone(vienna)
        assertTrue(night.mayBeClosed(spring, spring.plusSeconds(3600)))
        assertFalse(night.mayBeClosed(spring, spring.plusSeconds(9 * 60)))
        val autumn = LocalDateTime.of(2026, 10, 25, 1, 30).atZone(vienna)
        assertFalse(night.mayBeClosed(autumn, autumn.plusSeconds(7200)))
        assertTrue(night.mayBeClosed(autumn, autumn.plusSeconds(7200 + 30 * 60)))
        // An hour from 01:50 on a night without a change of clocks ends at 02:50.
        val november = LocalDateTime.of(2026, 11, 1, 1, 50).atZone(vienna)
        assertFalse(night.mayBeClosed(november, november.plusSeconds(3600)))
    }

    /** The ground counts wherever its place lies: a park out of the corridor still closes what is in it. */
    @Test
    fun theGroundOfAParkThatIsNoCandidateCounts() {
        val garden = park("garden", "closed")
        assertEquals(listOf("fountain"), kept(listOf(place("statue", 10.0, 10.0), place("fountain", 210.0, 10.0)).map { Candidate(it) }, listOf(garden), monday(12), monday(13)))
    }
}
