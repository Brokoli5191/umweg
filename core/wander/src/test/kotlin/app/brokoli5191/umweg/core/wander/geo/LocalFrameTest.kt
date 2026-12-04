package app.brokoli5191.umweg.core.wander.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFrameTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))
    private fun at(x: Double, y: Double) = frame.latLon(Vec(x, y))

    @Test
    fun metersInTheFrameAreMetersOnTheGround() {
        val p = at(300.0, 400.0)
        assertEquals(500.0, frame.origin.distanceTo(p), 0.5)
        val back = frame.point(p)
        assertEquals(300.0, back.x, 1e-6)
        assertEquals(400.0, back.y, 1e-6)
    }

    @Test
    fun aPointIsLocatedAlongAPathFromWhereTheLastOneWas() {
        // There and back along the same street.
        val path = listOf(at(0.0, 0.0), at(200.0, 0.0), at(200.0, 10.0), at(0.0, 10.0))
        val first = checkNotNull(path.locate(at(50.0, 4.0)))
        assertEquals(50.0, first.alongMeters, 0.5)
        assertEquals(4.0, first.offMeters, 0.1)
        assertEquals(0, first.segment)
        // The same place, passed again on the way back.
        val again = checkNotNull(path.locate(at(50.0, 6.0), fromSegment = 1))
        assertEquals(360.0, again.alongMeters, 0.5)
        assertEquals(2, again.segment)

        assertEquals(4.0, path.distanceTo(at(50.0, 4.0)), 0.1)
        assertNull(listOf(at(0.0, 0.0)).locate(at(1.0, 1.0)))
        assertTrue(listOf(at(0.0, 0.0)).distanceTo(at(1.0, 1.0)).isInfinite())
    }

    @Test
    fun aWidenedBoxReachesThatFarOnEverySide() {
        val box = checkNotNull(listOf(at(0.0, 0.0), at(100.0, 50.0)).boundsWidenedBy(30.0))
        assertTrue(at(-29.0, -29.0) in box && at(129.0, 79.0) in box)
        assertTrue(at(-31.0, 0.0) !in box && at(0.0, 81.0) !in box)
    }
}
