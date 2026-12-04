package app.brokoli5191.umweg.core.wander.geo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * A flat frame in meters around [origin], x to the east and y to the north. Exact enough for
 * the few kilometers a walk spans.
 */
class LocalFrame(val origin: LatLon) {
    private val metersPerDegreeLat = EARTH_RADIUS_METERS * PI / 180
    private val metersPerDegreeLon = metersPerDegreeLat * cos(Math.toRadians(origin.lat))

    fun point(p: LatLon): Vec = Vec((p.lon - origin.lon) * metersPerDegreeLon, (p.lat - origin.lat) * metersPerDegreeLat)

    fun latLon(v: Vec): LatLon = LatLon(origin.lat + v.y / metersPerDegreeLat, origin.lon + v.x / metersPerDegreeLon)
}

/** A vector in a [LocalFrame], in meters. */
data class Vec(val x: Double, val y: Double) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y)

    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y)

    operator fun times(f: Double) = Vec(x * f, y * f)

    operator fun unaryMinus() = Vec(-x, -y)

    infix fun dot(o: Vec) = x * o.x + y * o.y

    infix fun cross(o: Vec) = x * o.y - y * o.x

    val length: Double get() = hypot(x, y)

    /** This vector at length 1, or zero for zero. */
    fun unit(): Vec = length.let { if (it == 0.0) this else Vec(x / it, y / it) }
}

/**
 * Where a point lies along a path.
 *
 * @property alongMeters the distance from the path's start to the point of the path nearest to it.
 * @property offMeters how far the point is from the path.
 * @property segment the index of the segment that nearest point lies on.
 */
data class PathPosition(val alongMeters: Double, val offMeters: Double, val segment: Int)

/**
 * The point of this path nearest to [point], looking only at segments from [fromSegment] on,
 * so stops passed in order are found in order. Null for a path of fewer than two points.
 */
fun List<LatLon>.locate(point: LatLon, fromSegment: Int = 0): PathPosition? {
    if (size < 2) return null
    val frame = LocalFrame(point)
    var along = 0.0
    for (i in 0 until min(fromSegment, size - 1)) along += this[i].distanceTo(this[i + 1])
    var best: PathPosition? = null
    for (i in max(0, fromSegment) until size - 1) {
        val a = frame.point(this[i])
        val b = frame.point(this[i + 1])
        val ab = b - a
        val length = this[i].distanceTo(this[i + 1])
        // Infix calls bind looser than arithmetic: keep the parentheses.
        val t = if (ab.length == 0.0) 0.0 else (((-a) dot ab) / (ab dot ab)).coerceIn(0.0, 1.0)
        val off = (a + ab * t).length
        if (best == null || off < best.offMeters) best = PathPosition(along + t * length, off, i)
        along += length
    }
    return best
}

/** How far [point] is from this path, in meters; infinite for a path of fewer than two points. */
fun List<LatLon>.distanceTo(point: LatLon): Double = locate(point)?.offMeters ?: Double.POSITIVE_INFINITY

/** The box around this path widened by [meters] on every side. */
fun List<LatLon>.boundsWidenedBy(meters: Double): BoundingBox? = BoundingBox.around(this)?.let { box ->
    val dLat = meters / (EARTH_RADIUS_METERS * PI / 180)
    val dLon = dLat / max(MIN_COS, abs(cos(Math.toRadians((box.south + box.north) / 2))))
    BoundingBox(box.south - dLat, box.west - dLon, box.north + dLat, box.east + dLon)
}

private const val MIN_COS = 0.01
