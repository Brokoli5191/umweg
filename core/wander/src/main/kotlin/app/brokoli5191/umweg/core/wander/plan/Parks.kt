package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import java.util.PriorityQueue
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

/** The point of a park farthest from its edges, [depthMeters] from the nearest. */
internal data class DeepestPoint(val position: LatLon, val depthMeters: Double)

/**
 * The ground of a park as the planner needs it: [rings] are its edges
 * ([app.brokoli5191.umweg.core.wander.poi.ParkArea.rings]), and a point is in the park if it
 * lies inside an odd number of them.
 */
internal object Parks {
    /** How close [deepest] gets to the deepest point, in meters. */
    const val PRECISION_METERS = 1.0

    /**
     * The point of the park farthest from its edges: a walk sent there goes into the park, where
     * a walk to the middle of its bounding box may stay on the street along it (that middle lies
     * within 10 m of the edge of many a park, or outside it). Searched cell by cell, the cells
     * that may hold a deeper point first, to [PRECISION_METERS]. Null for rings without area.
     */
    fun deepest(rings: List<List<LatLon>>): DeepestPoint? {
        val open = rings.map(::open).filter { it.size >= 3 }
        if (open.isEmpty()) return null
        val frame = LocalFrame(open.first().first())
        val polygon = open.map { ring -> ring.map(frame::point) }
        val all = polygon.flatten()
        val minX = all.minOf { it.x }
        val maxX = all.maxOf { it.x }
        val minY = all.minOf { it.y }
        val maxY = all.maxOf { it.y }
        val size = min(maxX - minX, maxY - minY)
        if (size <= 0.0) return null
        val cells = PriorityQueue(compareByDescending<Cell> { it.potential }.thenBy { it.x }.thenBy { it.y })
        var x = minX
        while (x < maxX) {
            var y = minY
            while (y < maxY) {
                cells += Cell(x + size / 2, y + size / 2, size / 2, polygon)
                y += size
            }
            x += size
        }
        var best = Cell((minX + maxX) / 2, (minY + maxY) / 2, 0.0, polygon)
        while (cells.isNotEmpty()) {
            val cell = cells.poll()
            if (cell.depth > best.depth) best = cell
            if (cell.potential - best.depth <= PRECISION_METERS) continue
            val half = cell.half / 2
            for (dx in listOf(-half, half)) for (dy in listOf(-half, half)) cells += Cell(cell.x + dx, cell.y + dy, half, polygon)
        }
        return if (best.depth > 0.0) DeepestPoint(frame.latLon(Vec(best.x, best.y)), best.depth) else null
    }

    /**
     * [deepest] of [park]'s ground, remembered for the last [REMEMBERED] parks by their outlines:
     * every plan and every move of the slider asks for the same parks again, each time read
     * anew from the cache.
     */
    fun deepest(park: ParkArea): DeepestPoint? {
        synchronized(remembered) { remembered[park.outlines] }?.let { return it.point }
        val point = deepest(park.rings)
        synchronized(remembered) { remembered[park.outlines] = Remembered(point) }
        return point
    }

    /** How many parks' deepest points [deepest] keeps. */
    const val REMEMBERED = 1024

    private class Remembered(val point: DeepestPoint?)

    private val remembered = object : LinkedHashMap<List<String>, Remembered>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<List<String>, Remembered>) = size > REMEMBERED
    }

    /** Whether [point] lies in the park. */
    fun contains(rings: List<List<LatLon>>, point: LatLon): Boolean {
        val open = rings.map(::open).filter { it.size >= 3 }
        if (open.isEmpty()) return false
        val frame = LocalFrame(point)
        return depth(Vec(0.0, 0.0), open.map { ring -> ring.map(frame::point) }) > 0.0
    }

    /** A square cell around (x, y), [half] wide each way, and how deep in the park its middle is (negative outside). */
    private class Cell(val x: Double, val y: Double, val half: Double, polygon: List<List<Vec>>) {
        val depth: Double = depth(Vec(x, y), polygon)

        /** The deepest any point of the cell can be. */
        val potential: Double = depth + half * sqrt(2.0)
    }

    /** How far [p] is from the nearest edge of [polygon]: positive in it, negative outside. */
    private fun depth(p: Vec, polygon: List<List<Vec>>): Double {
        var inside = false
        var nearest = Double.MAX_VALUE
        for (points in polygon) {
            var j = points.size - 1
            for (i in points.indices) {
                val a = points[i]
                val b = points[j]
                if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
                nearest = min(nearest, distanceToSegment(p, a, b))
                j = i
            }
        }
        return if (inside) nearest else -nearest
    }

    private fun distanceToSegment(p: Vec, a: Vec, b: Vec): Double {
        val ab = b - a
        val length2 = ab dot ab
        val t = if (length2 == 0.0) 0.0 else (((p - a) dot ab) / length2).coerceIn(0.0, 1.0)
        val q = a + ab * t
        return hypot(p.x - q.x, p.y - q.y)
    }

    /** [ring] without its closing point. */
    private fun open(ring: List<LatLon>): List<LatLon> = if (ring.size > 1 && ring.first() == ring.last()) ring.dropLast(1) else ring
}
