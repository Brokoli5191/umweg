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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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

    /** Only what runs on the ground counts: straight across, in and out at two sides, past it, and across a pond. */
    @Test
    fun theMetersOfAWalkInAParkAreTheOnesOnItsGround() {
        val square = park(0.0 to 0.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 100.0)
        assertEquals(100.0, Parks.metersInside(square, listOf(at(-50.0, 50.0), at(150.0, 50.0))), 0.1)
        assertEquals(100.0, Parks.metersInside(square, listOf(at(-20.0, 50.0), at(50.0, 50.0), at(50.0, -20.0))), 0.1)
        // Along the outline, two meters outside it, and past it.
        assertEquals(0.0, Parks.metersInside(square, listOf(at(-2.0, -2.0), at(-2.0, 102.0))), 0.0)
        assertEquals(0.0, Parks.metersInside(square, listOf(at(-50.0, 150.0), at(150.0, 150.0))), 0.0)
        // A pond 20 m wide in the middle is no ground.
        val withPond = square + listOf(ring(40.0 to 40.0, 60.0 to 40.0, 60.0 to 60.0, 40.0 to 60.0))
        assertEquals(80.0, Parks.metersInside(withPond, listOf(at(-50.0, 50.0), at(150.0, 50.0))), 0.1)
        // A corner cut: from (80, -10) to (110, 20) runs 14 m on the ground, from (90, 0) to (100, 10).
        assertEquals(10 * sqrt(2.0), Parks.metersInside(square, listOf(at(80.0, -10.0), at(110.0, 20.0))), 0.1)
    }

    /** The outline of each piece of a park, without the ponds in them, also a pond that touches the outline. */
    @Test
    fun theOuterRingsOfAParkAreTheOnesInNoOther() {
        val ground = ring(0.0 to 0.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 100.0)
        val pond = ring(40.0 to 40.0, 60.0 to 40.0, 60.0 to 60.0, 40.0 to 60.0)
        val bay = ring(0.0 to 70.0, 20.0 to 75.0, 30.0 to 80.0, 25.0 to 90.0, 10.0 to 90.0)
        val piece = ring(200.0 to 0.0, 250.0 to 0.0, 250.0 to 50.0, 200.0 to 50.0)
        assertEquals(listOf(ground, piece), Parks.outer(listOf(pond, ground, bay, piece)))
        assertEquals(emptyList<List<LatLon>>(), Parks.outer(emptyList()))
    }

    /** Points on a straight edge and a corner that sticks out a little go; the corners of the square and a notch stay. */
    @Test
    fun aShrunkRingKeepsItsCornersAndNeverGrows() {
        val straight = ring(0.0 to 0.0, 50.0 to 0.0, 100.0 to 0.0, 100.0 to 50.0, 100.0 to 100.0, 50.0 to 100.0, 0.0 to 100.0, 0.0 to 50.0)
        val square = ring(0.0 to 0.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 100.0)
        assertEquals(square.map { it.lat to it.lon }, Parks.shrunk(straight, 10.0).map { it.lat to it.lon }.rotatedTo(square.first().lat to square.first().lon))
        // A bump 5 m out of the south edge is cut off; one 15 m out stays.
        val bump = ring(0.0 to 0.0, 50.0 to -5.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 100.0)
        assertEquals(5, Parks.shrunk(bump, 10.0).size)
        assertFalse(Parks.contains(listOf(Parks.shrunk(bump, 10.0)), at(50.0, -3.0)))
        assertEquals(6, Parks.shrunk(ring(0.0 to 0.0, 50.0 to -15.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 100.0), 10.0).size)
        // A notch 5 m into the park stays: without it, the ring would take in the street beside it.
        val notch = ring(0.0 to 0.0, 50.0 to 5.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 100.0)
        val shrunk = Parks.shrunk(notch, 10.0)
        assertEquals(6, shrunk.size)
        assertFalse(Parks.contains(listOf(shrunk), at(50.0, 3.0)))
        // The same either way round.
        assertEquals(5, Parks.shrunk(bump.reversed(), 10.0).size)
        assertEquals(6, Parks.shrunk(notch.reversed(), 10.0).size)
        // A triangle keeps its three points, and the ring stays closed.
        val triangle = ring(0.0 to 0.0, 100.0 to 0.0, 50.0 to 5.0)
        assertEquals(4, Parks.shrunk(triangle, 10.0).size)
        assertEquals(Parks.shrunk(bump, 10.0).first(), Parks.shrunk(bump, 10.0).last())
    }

    /** A round park of 89 points, as large as Augarten: a few points stay, all of them its own, and none farther out. */
    @Test
    fun aRoundParkKeepsFewOfItsPoints() {
        val round = ring(*Array(89) { i -> 300.0 * cos(2 * PI * i / 89) to 300.0 * sin(2 * PI * i / 89) })
        val shrunk = Parks.shrunk(round, 10.0)
        assertTrue("${shrunk.size}", shrunk.size in 6..30)
        assertTrue(shrunk.all { it in round })
        // Each edge left cuts at most 10 m off the circle.
        val middle = at(0.0, 0.0)
        for ((a, b) in shrunk.zipWithNext()) {
            val halfway = LatLon((a.lat + b.lat) / 2, (a.lon + b.lon) / 2)
            assertTrue(300.0 - halfway.distanceTo(middle) <= 10.0 + 0.5)
        }
    }

    private fun List<Pair<Double, Double>>.rotatedTo(first: Pair<Double, Double>): List<Pair<Double, Double>> {
        val open = dropLast(1)
        val i = open.indexOf(first)
        val rotated = open.drop(i) + open.take(i)
        return rotated + rotated.first()
    }
}
