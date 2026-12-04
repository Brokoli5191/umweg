package app.brokoli5191.umweg.core.wander.geo

import kotlinx.serialization.Serializable
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A WGS 84 position in degrees. */
@Serializable
data class LatLon(val lat: Double, val lon: Double) {
    init {
        require(lat in -90.0..90.0 && lon in -180.0..180.0) { "not a position: $lat, $lon" }
    }
}

/** Mean earth radius (IUGG), in meters. */
const val EARTH_RADIUS_METERS = 6_371_008.8

/** Great-circle distance in meters (haversine). */
fun LatLon.distanceTo(other: LatLon): Double {
    val dLat = Math.toRadians(other.lat - lat)
    val dLon = Math.toRadians(other.lon - lon)
    val h = sin(dLat / 2).let { it * it } +
        cos(Math.toRadians(lat)) * cos(Math.toRadians(other.lat)) * sin(dLon / 2).let { it * it }
    return 2 * EARTH_RADIUS_METERS * asin(min(1.0, sqrt(h)))
}

/** The length of a path in meters. */
fun List<LatLon>.lengthMeters(): Double = zipWithNext { a, b -> a.distanceTo(b) }.sum()

/** An axis-aligned box in degrees. Does not handle the antimeridian; walks do not cross it. */
data class BoundingBox(val south: Double, val west: Double, val north: Double, val east: Double) {
    operator fun contains(point: LatLon): Boolean = point.lat in south..north && point.lon in west..east

    /** The smallest box around both. */
    infix fun union(other: BoundingBox): BoundingBox =
        BoundingBox(minOf(south, other.south), minOf(west, other.west), maxOf(north, other.north), maxOf(east, other.east))

    companion object {
        /** The smallest box around [points], or null if there are none. */
        fun around(points: Iterable<LatLon>): BoundingBox? {
            val iterator = points.iterator()
            if (!iterator.hasNext()) return null
            val first = iterator.next()
            var box = BoundingBox(first.lat, first.lon, first.lat, first.lon)
            for (p in iterator) {
                box = BoundingBox(minOf(box.south, p.lat), minOf(box.west, p.lon), maxOf(box.north, p.lat), maxOf(box.east, p.lon))
            }
            return box
        }
    }
}
