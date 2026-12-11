package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.lengthMeters
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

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

    /** A walk through [points] in meters, as long as its path, at 1.25 m/s. */
    private fun walked(vararg points: Pair<Double, Double>): Route {
        val path = points.map { (x, y) -> at(x, y) }
        return Route(path, path.lengthMeters(), path.lengthMeters() / 1.25, emptyList())
    }

    private fun Route.ends() = listOf(Waypoint(path.first()), Waypoint(path.last()))

    /** A closed ring through [points] in meters. */
    private fun ring(points: List<Pair<Double, Double>>) = (points + points.first()).map { (x, y) -> at(x, y) }

    /** A park of [teeth] teeth around ([x], [y]), 100 m out and 80 m in: none of its points can go ([Parks.shrunk]). */
    private fun gear(x: Double, y: Double, teeth: Int = 30): ParkArea {
        val points = List(2 * teeth) { i ->
            val r = if (i % 2 == 0) 100.0 else 80.0
            val angle = PI * i / teeth
            x + r * cos(angle) to y + r * sin(angle)
        }
        return ParkArea(listOf(Polyline.encode(ring(points))), "Mo-Su 06:00-21:00")
    }

    @Test
    fun aWalkThroughAClosedParkKeepsOutOfItsOutline() {
        val garden = checkNotNull(park("garden", "Mo-Su 06:00-21:00").park)
        val across = walked(-100.0 to 100.0, 300.0 to 100.0)
        assertEquals(garden.rings, ringsToAvoid(across, listOf(garden), across.ends()))
        // Once, however often the park is named.
        assertEquals(garden.rings, ringsToAvoid(across, listOf(garden, garden.copy()), across.ends()))
        // Past it, or across a corner for 8.5 m: only grazed.
        assertEquals(emptyList<List<LatLon>>(), ringsToAvoid(walked(-100.0 to 250.0, 300.0 to 250.0), listOf(garden), across.ends()))
        val corner = walked(-10.0 to 16.0, 16.0 to -10.0)
        assertEquals(6 * sqrt(2.0), Parks.metersInside(garden.rings, corner.path), 0.1)
        assertEquals(emptyList<List<LatLon>>(), ringsToAvoid(corner, listOf(garden), corner.ends()))
        // 14 m across the corner is a way through it.
        val through = walked(-10.0 to 20.0, 20.0 to -10.0)
        assertEquals(garden.rings, ringsToAvoid(through, listOf(garden), through.ends()))
        // A walk that starts in the park cannot keep out of it.
        val fromInside = walked(100.0 to 100.0, 300.0 to 100.0)
        assertEquals(emptyList<List<LatLon>>(), ringsToAvoid(fromInside, listOf(garden), fromInside.ends()))
        // Nor one with a stop in it.
        val stop = Waypoint(at(150.0, 150.0), passThrough = true)
        assertEquals(emptyList<List<LatLon>>(), ringsToAvoid(across, listOf(garden), listOf(across.ends().first(), stop, across.ends().last())))
    }

    /**
     * Over the limit of points, the park the walk runs through longest is kept out of; over the
     * limit of the perimeter too, and a park too large for it alone is walked through.
     */
    @Test
    fun theParksTheWalkRunsThroughLongestComeFirstWithinTheLimits() {
        val near = gear(0.0, 0.0)
        val aside = gear(400.0, 50.0)
        assertEquals(61, near.rings.single().size)
        val walk = walked(-200.0 to 0.0, 600.0 to 0.0)
        assertTrue(Parks.metersInside(near.rings, walk.path) > Parks.metersInside(aside.rings, walk.path))
        assertEquals(near.rings, ringsToAvoid(walk, listOf(aside, near), walk.ends()))
        // Each alone fits.
        assertEquals(aside.rings, ringsToAvoid(walk, listOf(aside), walk.ends()))

        val huge = ParkArea(listOf(Polyline.encode(ring(listOf(1_000.0 to -1_000.0, 4_000.0 to -1_000.0, 4_000.0 to 1_100.0, 1_000.0 to 1_100.0)))), "closed")
        assertTrue(huge.rings.single().lengthMeters() > MAX_AVOID_PERIMETER_METERS)
        val small = checkNotNull(park("small", "closed", x = 5_000.0).park)
        val long = walked(-200.0 to 100.0, 6_000.0 to 100.0)
        assertEquals(small.rings, ringsToAvoid(long, listOf(huge, small), long.ends()))
        assertEquals(emptyList<List<LatLon>>(), ringsToAvoid(long, listOf(huge), long.ends()))
    }

    @Test
    fun theRouterIsAskedOnceMoreOnlyForAWalkThroughAClosedPark() = runTest {
        val garden = checkNotNull(park("garden", "Mo-Su 06:00-21:00").park)
        val across = walked(-100.0 to 100.0, 300.0 to 100.0)
        val around = walked(-100.0 to 100.0, -100.0 to 250.0, 300.0 to 250.0, 300.0 to 100.0)
        val router = RingsRouter { _, _ -> around }
        assertSame(around, router.keepingOutOf(listOf(garden), across.ends(), across))
        assertEquals(listOf(across.ends() to garden.rings), router.asked)

        router.asked.clear()
        val past = walked(-100.0 to 250.0, 300.0 to 250.0)
        assertSame(past, router.keepingOutOf(listOf(garden), past.ends(), past))
        assertSame(across, router.keepingOutOf(emptyList(), across.ends(), across))
        assertTrue(router.asked.isEmpty())
    }

    /** Where the router finds no way around, or cannot be reached, the walk through the park stays. */
    @Test
    fun aWalkTheRouterCannotTakeAroundStays() = runTest {
        val garden = checkNotNull(park("garden", "Mo-Su 06:00-21:00").park)
        val across = walked(-100.0 to 100.0, 300.0 to 100.0)
        for (reason in RoutingException.Reason.entries) {
            val router = RingsRouter { _, _ -> throw RoutingException(reason, "no") }
            assertSame(across, router.keepingOutOf(listOf(garden), across.ends(), across))
            assertEquals(1, router.asked.size)
        }
    }

    /**
     * A way around, or the router finding none, is an answer on the way around; a router out of
     * reach gives none: a caller that remembers the answer must not remember that (docs/SPEC.md,
     * step 5).
     */
    @Test
    fun onlyARouterOutOfReachGivesNoAnswerOnAWayAround() = runTest {
        val garden = checkNotNull(park("garden", "Mo-Su 06:00-21:00").park)
        val across = walked(-100.0 to 100.0, 300.0 to 100.0)
        val around = walked(-100.0 to 100.0, -100.0 to 250.0, 300.0 to 250.0, 300.0 to 100.0)
        assertSame(around, RingsRouter { _, _ -> around }.around(across.ends(), garden.rings))
        for (reason in listOf(RoutingException.Reason.NoRoute, RoutingException.Reason.TooFar)) {
            assertNull(RingsRouter { _, _ -> throw RoutingException(reason, "no") }.around(across.ends(), garden.rings))
        }
        val offline = RingsRouter { _, _ -> throw RoutingException(RoutingException.Reason.Unavailable, "offline") }
        val thrown = try {
            offline.around(across.ends(), garden.rings)
            null
        } catch (e: RoutingException) {
            e.reason
        }
        assertEquals(RoutingException.Reason.Unavailable, thrown)
    }

    /** Answers every request with [answer], and notes the rings each kept out of. */
    private class RingsRouter(private val answer: (List<Waypoint>, List<List<LatLon>>) -> Route) : Router {
        val asked = mutableListOf<Pair<List<Waypoint>, List<List<LatLon>>>>()

        override suspend fun route(waypoints: List<Waypoint>): Route = route(waypoints, emptyList())

        override suspend fun route(waypoints: List<Waypoint>, avoid: List<List<LatLon>>): Route {
            asked += waypoints to avoid
            return answer(waypoints, avoid)
        }
    }
}
