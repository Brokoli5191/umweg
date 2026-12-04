package app.brokoli5191.umweg.core.wander.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LatLonTest {
    @Test
    fun distanceOfOneDegreeOfLatitude() {
        assertEquals(111_195.0, LatLon(48.0, 16.0).distanceTo(LatLon(49.0, 16.0)), 1.0)
    }

    @Test
    fun distanceIsSymmetricAndZeroToItself() {
        val a = LatLon(48.2085, 16.3731)
        val b = LatLon(48.1966, 16.3381)
        assertEquals(a.distanceTo(b), b.distanceTo(a), 1e-9)
        assertEquals(0.0, a.distanceTo(a), 0.0)
        assertEquals(2_912.0, a.distanceTo(b), 2.0)
    }

    @Test
    fun boundingBox() {
        assertNull(BoundingBox.around(emptyList()))
        val box = BoundingBox.around(listOf(LatLon(48.2, 16.4), LatLon(48.1, 16.3), LatLon(48.15, 16.5)))!!
        assertEquals(BoundingBox(48.1, 16.3, 48.2, 16.5), box)
        assertTrue(LatLon(48.15, 16.35) in box)
    }
}
