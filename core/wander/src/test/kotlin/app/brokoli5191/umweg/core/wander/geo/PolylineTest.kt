package app.brokoli5191.umweg.core.wander.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PolylineTest {
    @Test
    fun decodesGooglesReferenceExample() {
        // developers.google.com/maps/documentation/utilities/polylinealgorithm
        val points = Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@", precision = 5)
        assertEquals(listOf(LatLon(38.5, -120.2), LatLon(40.7, -120.95), LatLon(43.252, -126.453)), points)
    }

    @Test
    fun roundTripsWithSixDigits() {
        val points = listOf(LatLon(48.196631, 16.338121), LatLon(48.208492, 16.373169), LatLon(-33.856784, 151.215297), LatLon(0.0, -0.000001))
        val decoded = Polyline.decode(Polyline.encode(points))
        assertEquals(points.size, decoded.size)
        points.zip(decoded).forEach { (a, b) ->
            assertEquals(a.lat, b.lat, 1e-9)
            assertEquals(a.lon, b.lon, 1e-9)
        }
    }

    @Test
    fun emptyIsEmpty() {
        assertEquals(emptyList<LatLon>(), Polyline.decode(""))
    }

    @Test
    fun rejectsTruncatedInput() {
        assertThrows(IllegalArgumentException::class.java) { Polyline.decode("_p~iF~ps|U_") }
    }
}
