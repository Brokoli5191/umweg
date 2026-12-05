package app.brokoli5191.umweg.core.city

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AreaTest {
    // A square from (0, 0) to (10, 10) with a hole from (4, 4) to (6, 6), as [lon, lat].
    private val square = Json.decodeFromString(
        Area.serializer(),
        """
        {"type": "Polygon", "coordinates": [
          [[0, 0], [10, 0], [10, 10], [0, 10], [0, 0]],
          [[4, 4], [6, 4], [6, 6], [4, 6], [4, 4]]
        ]}
        """,
    )

    @Test
    fun pointsInsideOutsideAndInTheHole() {
        assertTrue(LatLon(1.0, 1.0) in square)
        assertTrue(LatLon(9.0, 2.0) in square)
        assertFalse(LatLon(5.0, 5.0) in square)
        assertFalse(LatLon(11.0, 5.0) in square)
        assertFalse(LatLon(-1.0, -1.0) in square)
    }

    @Test
    fun boxesThatTouchTheArea() {
        assertTrue("overlapping a corner", square.intersects(BoundingBox(9.0, 9.0, 12.0, 12.0)))
        assertTrue("inside", square.intersects(BoundingBox(1.0, 1.0, 2.0, 2.0)))
        assertTrue("around it", square.intersects(BoundingBox(-5.0, -5.0, 15.0, 15.0)))
        assertTrue("crossing an edge, no corner inside", square.intersects(BoundingBox(2.0, -1.0, 3.0, 11.0)))
        assertFalse("beside it", square.intersects(BoundingBox(11.0, 11.0, 12.0, 12.0)))
        assertFalse("beside it in latitude only", square.intersects(BoundingBox(-3.0, 2.0, -1.0, 3.0)))
    }

    @Test
    fun aMultiPolygonCountsEachPart() {
        val islands = Json.decodeFromString(
            Area.serializer(),
            """
            {"type": "MultiPolygon", "coordinates": [
              [[[0, 0], [1, 0], [1, 1], [0, 1], [0, 0]]],
              [[[5, 5], [6, 5], [6, 6], [5, 6], [5, 5]]]
            ]}
            """,
        )
        assertTrue(LatLon(0.5, 0.5) in islands)
        assertTrue(LatLon(5.5, 5.5) in islands)
        assertFalse(LatLon(3.0, 3.0) in islands)
        assertFalse(islands.intersects(BoundingBox(2.0, 2.0, 4.0, 4.0)))
    }

    @Test
    fun boxesThatLieWhollyInside() {
        assertTrue(square.covers(BoundingBox(1.0, 1.0, 2.0, 2.0)))
        assertFalse("overlapping a corner", square.covers(BoundingBox(9.0, 9.0, 12.0, 12.0)))
        assertFalse("around it", square.covers(BoundingBox(-5.0, -5.0, 15.0, 15.0)))
        assertFalse("crossing both sides", square.covers(BoundingBox(2.0, -1.0, 3.0, 11.0)))
        assertFalse("beside it", square.covers(BoundingBox(11.0, 11.0, 12.0, 12.0)))
        assertFalse("touching the hole", square.covers(BoundingBox(3.0, 3.0, 5.0, 5.0)))
        assertFalse("around the hole", square.covers(BoundingBox(3.0, 3.0, 7.0, 7.0)))
        assertTrue("beside the hole", square.covers(BoundingBox(1.0, 1.0, 3.0, 9.0)))
    }

    @Test
    fun aNotchInTheBoundaryMeansTheBoxIsNotInside() {
        // A U: the square (0, 0)-(10, 10) without the notch from longitude 3 to 7, latitude 4 to 10.
        val u = Json.decodeFromString(
            Area.serializer(),
            """{"type": "Polygon", "coordinates": [[[0, 0], [10, 0], [10, 10], [7, 10], [7, 4], [3, 4], [3, 10], [0, 10], [0, 0]]]}""",
        )
        assertTrue("the left arm", u.covers(BoundingBox(1.0, 1.0, 9.0, 2.0)))
        // All four corners are inside the U, but the notch cuts through the box.
        assertFalse(u.covers(BoundingBox(1.0, 1.0, 9.0, 9.0)))
        assertTrue(LatLon(1.0, 1.0) in u && LatLon(9.0, 1.0) in u && LatLon(1.0, 9.0) in u && LatLon(9.0, 9.0) in u)
    }
}
