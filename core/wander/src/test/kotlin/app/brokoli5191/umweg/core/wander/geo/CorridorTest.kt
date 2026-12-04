package app.brokoli5191.umweg.core.wander.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class CorridorTest {
    private val a = LatLon(48.2000, 16.3600)
    private val b = LatLon(48.2100, 16.3800)

    @Test
    fun containsTheFociAndTheMiddleButNotWhatLiesBeyond() {
        val corridor = Corridor(a, b, majorAxisMeters = a.distanceTo(b) * 1.2)
        assertTrue(a in corridor)
        assertTrue(b in corridor)
        assertTrue(LatLon(48.2050, 16.3700) in corridor)
        // Past b along the axis, and far off to the side.
        assertFalse(LatLon(48.2200, 16.4000) in corridor)
        assertFalse(LatLon(48.2200, 16.3500) in corridor)
    }

    @Test
    fun boundsHoldTheWholeEllipseAndTouchIt() {
        val corridor = Corridor(a, b, majorAxisMeters = a.distanceTo(b) * 1.5)
        val box = corridor.bounds()
        val rim = rim(corridor, steps = 720)
        // A sliver of tolerance for the flat-frame approximation.
        val slack = 1e-6
        for (p in rim) {
            assertTrue("$p outside $box", p.lat in box.south - slack..box.north + slack && p.lon in box.west - slack..box.east + slack)
        }
        assertEquals(box.north, rim.maxOf { it.lat }, 2e-5)
        assertEquals(box.south, rim.minOf { it.lat }, 2e-5)
        assertEquals(box.east, rim.maxOf { it.lon }, 2e-5)
        assertEquals(box.west, rim.minOf { it.lon }, 2e-5)
        // The rim points really lie on the ellipse.
        for (p in rim) assertEquals(corridor.majorAxisMeters, p.distanceTo(a) + p.distanceTo(b), corridor.majorAxisMeters * 0.002)
    }

    @Test
    fun aBudgetIsShrunkByTheCircuityButNeverBelowTheDirectLine() {
        val direct = a.distanceTo(b)
        assertEquals(direct * 1.8 / 1.25, Corridor.forBudget(a, b, budgetMeters = direct * 1.8).majorAxisMeters, 1e-6)
        assertEquals(direct * 1.8 / 1.5, Corridor.forBudget(a, b, budgetMeters = direct * 1.8, circuity = 1.5).majorAxisMeters, 1e-6)
        // A budget that only covers the route itself still leaves a slim corridor.
        assertEquals(direct + Corridor.MIN_SLACK_METERS, Corridor.forBudget(a, b, budgetMeters = direct).majorAxisMeters, 1e-6)
    }

    @Test
    fun aRoundTripIsACircle() {
        val corridor = Corridor(a, a, majorAxisMeters = 2000.0)
        assertTrue(LatLon(a.lat + 0.008, a.lon) in corridor) // about 890 m north
        assertFalse(LatLon(a.lat + 0.01, a.lon) in corridor) // about 1110 m north
    }

    /** Points on the ellipse, built in the same flat frame the corridor uses. */
    private fun rim(corridor: Corridor, steps: Int): List<LatLon> {
        val center = LatLon((a.lat + b.lat) / 2, (a.lon + b.lon) / 2)
        val mLat = EARTH_RADIUS_METERS * PI / 180
        val mLon = mLat * cos(Math.toRadians(center.lat))
        val dx = (b.lon - a.lon) * mLon
        val dy = (b.lat - a.lat) * mLat
        val semiMajor = corridor.majorAxisMeters / 2
        val focal = sqrt(dx * dx + dy * dy) / 2
        val semiMinor = sqrt(semiMajor * semiMajor - focal * focal)
        val angle = kotlin.math.atan2(dy, dx)
        return (0 until steps).map { i ->
            val t = 2 * PI * i / steps
            val x = semiMajor * cos(t) * cos(angle) - semiMinor * sin(t) * sin(angle)
            val y = semiMajor * cos(t) * sin(angle) + semiMinor * sin(t) * cos(angle)
            LatLon(center.lat + y / mLat, center.lon + x / mLon)
        }
    }
}
