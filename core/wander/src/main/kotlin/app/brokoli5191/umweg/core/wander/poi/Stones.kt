package app.brokoli5191.umweg.core.wander.poi

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * How far from the route a stumbling stone may lie and still be on it. Stones are set in the
 * pavement in front of a house, a few metres to about 15 m from the centre line of its street.
 * A route runs on the carriageway or, often, on a footway mapped beside it, so a stone on the
 * route's side of the street is within a few metres of it and one on the far side within about
 * 15 m. A stone further away is at another street or in a courtyard, and nobody walking the
 * route passes it. A bundle (one address) is on the route if one of its stones is (see
 * [stonesOnRoute]).
 */
const val STONE_ON_ROUTE_METERS = 15.0

/**
 * Whether this is a stumbling stone or a bundle of them (OpenStreetMap `memorial=stolperstein`).
 * Other memorials (plaques, monuments, a former synagogue's memorial) are not.
 */
val Poi.isStone: Boolean get() = group.isStone()

/**
 * The stumbling stones among [places] that lie on [route], within [STONE_ON_ROUTE_METERS] of its
 * line, in the order of [places]; places that are no stones are not in the result. A bundle is on
 * the route if one of its stones is (so an address on a corner that the route passes along one
 * street is found), and the place returned for it stands at that stone, the one nearest to the
 * route, not at the centre of all its stones, which can lie well beyond the limit. A bundle
 * without the positions of its stones (only a made-up one, as in a preview) counts by its own.
 *
 * Meant to run once per route, off the main thread: the stones go into a grid, and each segment
 * of the route looks only at the cells its box touches.
 */
fun stonesOnRoute(places: List<Poi>, route: List<LatLon>): List<Poi> {
    val stones = places.filter { it.isStone }
    val box = BoundingBox.around(route)
    if (stones.isEmpty() || box == null || route.size < 2) return emptyList()
    val frame = LocalFrame(LatLon((box.south + box.north) / 2, (box.west + box.east) / 2))
    val points = route.map(frame::point)
    // Each stone, or each of a bundle's stones, as a point in a cell of a grid as coarse as the limit.
    val cells = HashMap<Long, MutableList<Entry>>()
    for ((index, stone) in stones.withIndex()) {
        val positions = stone.members.mapNotNull { it.position }.ifEmpty { listOf(stone.position) }
        for (position in positions) {
            val point = frame.point(position)
            cells.getOrPut(key(cell(point.x), cell(point.y))) { mutableListOf() } += Entry(index, point, position)
        }
    }
    val nearest = DoubleArray(stones.size) { Double.POSITIVE_INFINITY }
    val nearestAt = arrayOfNulls<LatLon>(stones.size)
    for (i in 0 until points.lastIndex) {
        val a = points[i]
        val b = points[i + 1]
        val x0 = cell(min(a.x, b.x) - STONE_ON_ROUTE_METERS)
        val x1 = cell(max(a.x, b.x) + STONE_ON_ROUTE_METERS)
        val y0 = cell(min(a.y, b.y) - STONE_ON_ROUTE_METERS)
        val y1 = cell(max(a.y, b.y) + STONE_ON_ROUTE_METERS)
        for (x in x0..x1) for (y in y0..y1) {
            for (entry in cells[key(x, y)].orEmpty()) {
                val d = distance(entry.point, a, b)
                if (d <= STONE_ON_ROUTE_METERS && d < nearest[entry.index]) {
                    nearest[entry.index] = d
                    nearestAt[entry.index] = entry.position
                }
            }
        }
    }
    return stones.mapIndexedNotNull { index, stone -> nearestAt[index]?.let { stone.copy(position = it) } }
}

private class Entry(val index: Int, val point: Vec, val position: LatLon)

private fun cell(meters: Double): Int = floor(meters / STONE_ON_ROUTE_METERS).toInt()

private fun key(x: Int, y: Int): Long = (x.toLong() shl 32) xor (y.toLong() and 0xffffffffL)

/** How far [p] is from the segment [a]-[b], in meters. */
private fun distance(p: Vec, a: Vec, b: Vec): Double {
    val ab = b - a
    val t = if (ab.length == 0.0) 0.0 else (((p - a) dot ab) / (ab dot ab)).coerceIn(0.0, 1.0)
    return (p - (a + ab * t)).length
}
