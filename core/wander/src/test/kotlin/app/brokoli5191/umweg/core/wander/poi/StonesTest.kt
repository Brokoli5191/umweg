package app.brokoli5191.umweg.core.wander.poi

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StonesTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))
    private fun at(x: Double, y: Double) = frame.latLon(Vec(x, y))
    private val route = listOf(at(0.0, 0.0), at(500.0, 0.0), at(500.0, 400.0))

    private fun poi(id: String, x: Double, y: Double, group: String? = null) =
        Poi(id, Category.Historic, at(x, y), Attribution(SourceKind.OpenStreetMap, "ODbL"), group = group)

    private fun onRoute(vararg places: Poi) = stonesOnRoute(places.toList(), route).map { it.id }

    @Test
    fun onlyStonesAndTheirBundlesAreStones() {
        assertTrue(poi("a", 0.0, 0.0, STONE_GROUP).isStone)
        assertTrue(poi("b", 0.0, 0.0, "$STONE_GROUP|hauptstrasse|1").isStone)
        assertFalse(poi("c", 0.0, 0.0).isStone)
        assertFalse(poi("d", 0.0, 0.0, "other|x").isStone)
    }

    @Test
    fun aStoneWithinTheLimitIsOnTheRouteAndOneBeyondIsNot() {
        assertEquals(listOf("in"), onRoute(poi("in", 250.0, 14.9, STONE_GROUP), poi("out", 250.0, 15.1, STONE_GROUP)))
        // Past a corner, and beyond the end of a segment (distance to its end point).
        assertEquals(listOf("corner"), onRoute(poi("corner", 510.0, -9.0, STONE_GROUP), poi("past", 530.0, -9.0, STONE_GROUP)))
        assertEquals(listOf("side"), onRoute(poi("side", 514.0, 200.0, STONE_GROUP), poi("far", 516.0, 200.0, STONE_GROUP)))
    }

    @Test
    fun placesThatAreNoStonesNeverComeBack() {
        assertEquals(emptyList<String>(), onRoute(poi("plaque", 250.0, 2.0), poi("synagogue", 250.0, 60.0)))
    }

    @Test
    fun theResultKeepsTheOrderOfThePlaces() {
        assertEquals(listOf("z", "a"), onRoute(poi("z", 400.0, 5.0, STONE_GROUP), poi("off", 400.0, 90.0, STONE_GROUP), poi("a", 100.0, -5.0, STONE_GROUP)))
    }

    @Test
    fun aBundleIsOnTheRouteWhenOneOfItsStonesIs() {
        // A corner address: stones along two streets, the centroid between them is 18.5 m off.
        val corner = poi("corner", 27.5, 18.5, "$STONE_GROUP|eckgasse|1").copy(
            members = listOf(
                Member("m1", "A", at(5.0, 6.0)), Member("m2", "B", at(10.0, 3.0)), Member("m3", "C", at(15.0, 6.0)),
                Member("m4", "D", at(45.0, 31.0)), Member("m5", "E", at(50.0, 31.0)), Member("m6", "F", at(55.0, 31.0)),
            ),
        )
        assertEquals(listOf("corner"), onRoute(corner))
        // It stands at its stone nearest to the route, not at the centre of them all, so it is drawn on the route.
        val drawn = stonesOnRoute(listOf(corner), route).single().position
        assertEquals(0.0, drawn.distanceTo(at(10.0, 3.0)), 0.01)
        assertTrue(route.distanceTo(drawn) <= STONE_ON_ROUTE_METERS)
        // Without the positions of its stones (a made-up bundle, as in a preview): by its own.
        assertEquals(emptyList<String>(), onRoute(corner.copy(members = corner.members.map { it.copy(position = null) })))
        // None of the stones near.
        assertEquals(emptyList<String>(), onRoute(corner.copy(members = corner.members.map { it.copy(position = at(250.0, 60.0)) })))
    }

    @Test
    fun theGridAgreesWithMeasuringEveryStoneAgainstEverySegment() {
        val random = Random(7)
        val path = listOf(at(0.0, 0.0), at(300.0, 40.0), at(420.0, 260.0), at(380.0, 500.0), at(700.0, 520.0))
        val stones = List(400) { poi("s$it", random.nextDouble(-50.0, 750.0), random.nextDouble(-50.0, 570.0), STONE_GROUP) }
        val expected = stones.filter { stone ->
            path.zipWithNext().any { (a, b) ->
                val p = frame.point(stone.position)
                val pa = frame.point(a)
                val ab = frame.point(b) - pa
                val t = (((p - pa) dot ab) / (ab dot ab)).coerceIn(0.0, 1.0)
                (p - (pa + ab * t)).length <= STONE_ON_ROUTE_METERS
            }
        }.map { it.id }
        assertTrue(expected.size in 10..390)
        assertEquals(expected, stonesOnRoute(stones, path).map { it.id })
    }
}
