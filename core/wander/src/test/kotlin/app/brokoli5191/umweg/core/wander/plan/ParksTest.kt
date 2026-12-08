package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class ParksTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))

    /** A closed ring through points given in meters east and north. */
    private fun ring(vararg xy: Pair<Double, Double>): List<LatLon> = (xy.toList() + xy.first()).map { (x, y) -> frame.latLon(Vec(x, y)) }

    /** A park of one ring. */
    private fun park(vararg xy: Pair<Double, Double>): List<List<LatLon>> = listOf(ring(*xy))

    private fun at(x: Double, y: Double) = frame.latLon(Vec(x, y))

    /** Each plan and each move of the slider read the parks anew from the cache: the search runs once a park. */
    @Test
    fun theDeepestPointOfAParkIsRememberedByItsOutlines() {
        val area = ParkArea(listOf(Polyline.encode(ring(0.0 to 0.0, 80.0 to 0.0, 80.0 to 60.0, 0.0 to 60.0))), "Mo-Su 06:00-21:00")
        val first = checkNotNull(Parks.deepest(area))
        // The same ground read again: equal outlines in new strings, the hours changed meanwhile.
        assertSame(first, Parks.deepest(ParkArea(area.outlines.map { String(it.toCharArray()) }, null)))
        assertEquals(30.0, first.depthMeters, Parks.PRECISION_METERS)
    }

    @Test
    fun theDeepestPointOfASquareIsItsMiddle() {
        val deepest = checkNotNull(Parks.deepest(park(0.0 to 0.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 100.0)))
        assertEquals(50.0, deepest.depthMeters, Parks.PRECISION_METERS)
        assertTrue(deepest.position.distanceTo(at(50.0, 50.0)) <= 2 * Parks.PRECISION_METERS)
    }

    /** An L whose bounding box's middle lies outside it: the deepest point is in the corner where the arms meet. */
    @Test
    fun theDeepestPointOfAnLIsInsideIt() {
        val l = park(0.0 to 0.0, 120.0 to 0.0, 120.0 to 30.0, 30.0 to 30.0, 30.0 to 120.0, 0.0 to 120.0)
        assertFalse(Parks.contains(l, at(60.0, 60.0)))
        val deepest = checkNotNull(Parks.deepest(l))
        assertTrue(Parks.contains(l, deepest.position))
        // The widest circle in an arm 30 m wide is 15 m deep; in the corner it is a little deeper.
        assertTrue("${deepest.depthMeters}", deepest.depthMeters in 15.0..(15.0 * 1.5))
    }

    @Test
    fun aRingWithoutAreaHasNoDeepestPoint() {
        assertNull(Parks.deepest(park(0.0 to 0.0, 100.0 to 0.0)))
        assertNull(Parks.deepest(park(0.0 to 0.0, 50.0 to 0.0, 100.0 to 0.0)))
        assertNull(Parks.deepest(emptyList()))
    }

    /**
     * A park with a pond (a second ring inside the first): the pond is not park, and the deepest
     * point lies in the strip around it, not in its middle. The strip is 20 m wide, 10 m deep
     * along its sides; in its corners, away from both outer edges and the pond's corner, it is
     * 20√2 / (1 + √2) m deep.
     */
    @Test
    fun aHoleIsNotPark() {
        val ground = listOf(
            ring(0.0 to 0.0, 200.0 to 0.0, 200.0 to 100.0, 0.0 to 100.0),
            ring(20.0 to 20.0, 180.0 to 20.0, 180.0 to 80.0, 20.0 to 80.0),
        )
        assertFalse(Parks.contains(ground, at(100.0, 50.0)))
        assertTrue(Parks.contains(ground, at(100.0, 10.0)))
        val deepest = checkNotNull(Parks.deepest(ground))
        assertTrue(Parks.contains(ground, deepest.position))
        assertEquals(20 * sqrt(2.0) / (1 + sqrt(2.0)), deepest.depthMeters, Parks.PRECISION_METERS)
    }

    /** A park of two separate pieces: the deeper piece holds the deepest point. */
    @Test
    fun twoPiecesTheDeeperWins() {
        val ground = listOf(
            ring(0.0 to 0.0, 40.0 to 0.0, 40.0 to 40.0, 0.0 to 40.0),
            ring(300.0 to 0.0, 400.0 to 0.0, 400.0 to 100.0, 300.0 to 100.0),
        )
        val deepest = checkNotNull(Parks.deepest(ground))
        assertEquals(50.0, deepest.depthMeters, Parks.PRECISION_METERS)
        assertTrue(deepest.position.distanceTo(at(350.0, 50.0)) <= 2 * Parks.PRECISION_METERS)
    }

    @Test
    fun insideAndOutside() {
        val square = ring(0.0 to 0.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 100.0)
        assertTrue(Parks.contains(listOf(square), at(10.0, 90.0)))
        assertFalse(Parks.contains(listOf(square), at(110.0, 50.0)))
        assertFalse(Parks.contains(listOf(square.take(2)), at(10.0, 10.0)))
        // Either way round, closed or not.
        assertTrue(Parks.contains(listOf(square.dropLast(1).reversed()), at(10.0, 90.0)))
    }
}
