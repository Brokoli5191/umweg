package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import kotlin.math.abs

/**
 * Where a walk goes through a park: in at one end of the park's longest chord that runs in the
 * walk's direction through the middle of the park, out at the other.
 */
internal object ParkCrossing {
    /**
     * How far inside the outline the walk is sent in and out, so that the router takes a path in
     * the park and not the street along its edge.
     */
    const val INSET_METERS = 15.0

    /** A park the walk would cross for less than this is no crossing; it stays a place like the others. */
    const val MIN_CROSSING_METERS = 40.0

    private const val EPSILON = 1e-9

    /**
     * The ends of the crossing, the one nearer [start] first: on the line through the centroid of
     * [outline] parallel to the line from [start] to [end], the longest stretch inside the outline,
     * each end [INSET_METERS] inside. Null for an outline that is no polygon, a walk without a
     * direction, or a crossing shorter than [MIN_CROSSING_METERS].
     */
    fun ends(outline: List<LatLon>, start: LatLon, end: LatLon): Pair<LatLon, LatLon>? {
        val ring = if (outline.size > 1 && outline.first() == outline.last()) outline.dropLast(1) else outline
        if (ring.size < 3) return null
        val frame = LocalFrame(ring.first())
        val points = ring.map(frame::point)
        val centroid = centroid(points) ?: return null
        val direction = (frame.point(end) - frame.point(start)).unit()
        if (direction.length == 0.0) return null
        val crossings = mutableListOf<Double>()
        for (i in points.indices) {
            val a = points[i]
            val edge = points[(i + 1) % points.size] - a
            val denominator = direction cross edge
            if (abs(denominator) < EPSILON) continue
            val toA = a - centroid
            val s = (toA cross direction) / denominator
            if (s < 0.0 || s >= 1.0) continue
            crossings += (toA cross edge) / denominator
        }
        crossings.sort()
        // Between two crossings the line is inside or outside. A line that only touches a corner
        // counts one crossing there, so each part is tested, and parts inside one after another
        // are one way through.
        var best: Pair<Double, Double>? = null
        var runFrom: Double? = null
        for (i in 0 until crossings.size - 1) {
            val (from, to) = crossings[i] to crossings[i + 1]
            if (contains(points, centroid + direction * ((from + to) / 2))) {
                val first = runFrom ?: from
                runFrom = first
                if (best == null || to - first > best.second - best.first) best = first to to
            } else {
                runFrom = null
            }
        }
        val (from, to) = best ?: return null
        if (to - from - 2 * INSET_METERS < MIN_CROSSING_METERS) return null
        val entry = centroid + direction * (from + INSET_METERS)
        val exit = centroid + direction * (to - INSET_METERS)
        return frame.latLon(entry) to frame.latLon(exit)
    }

    /** Whether [p] lies inside the polygon [points] (even-odd rule). */
    private fun contains(points: List<Vec>, p: Vec): Boolean {
        var inside = false
        var j = points.size - 1
        for (i in points.indices) {
            val a = points[i]
            val b = points[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
            j = i
        }
        return inside
    }

    /** The centroid of the polygon [points]; null for one without area. */
    private fun centroid(points: List<Vec>): Vec? {
        var area2 = 0.0
        var cx = 0.0
        var cy = 0.0
        for (i in points.indices) {
            val p = points[i]
            val q = points[(i + 1) % points.size]
            val c = p cross q
            area2 += c
            cx += (p.x + q.x) * c
            cy += (p.y + q.y) * c
        }
        if (abs(area2) < EPSILON) return null
        return Vec(cx / (3 * area2), cy / (3 * area2))
    }

    /** The area of the polygon [outline], in square meters. */
    fun areaSquareMeters(outline: List<LatLon>): Double {
        val ring = if (outline.size > 1 && outline.first() == outline.last()) outline.dropLast(1) else outline
        if (ring.size < 3) return 0.0
        val frame = LocalFrame(ring.first())
        val points = ring.map(frame::point)
        var area2 = 0.0
        for (i in points.indices) area2 += points[i] cross points[(i + 1) % points.size]
        return abs(area2) / 2
    }
}
