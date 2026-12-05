package app.brokoli5191.umweg.core.city

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * Where a pack applies: a GeoJSON `Polygon` or `MultiPolygon` in WGS 84, `[lon, lat]` pairs.
 * Holes are honored for [contains]; [intersects] ignores them.
 */
@Serializable
data class Area(val type: String, val coordinates: JsonElement) {
    @Transient
    private val polygons: List<Polygon> = when (type) {
        "Polygon" -> listOf(polygon(coordinates.jsonArray))
        "MultiPolygon" -> coordinates.jsonArray.map { polygon(it.jsonArray) }
        else -> throw IllegalArgumentException("area must be a Polygon or MultiPolygon, not $type")
    }

    @Transient
    val bounds: BoundingBox = checkNotNull(BoundingBox.around(polygons.flatMap { it.outer })) { "empty area" }

    operator fun contains(point: LatLon): Boolean = point in bounds && polygons.any { it.contains(point) }

    fun intersects(box: BoundingBox): Boolean = overlaps(bounds, box) && polygons.any { it.intersects(box) }

    /**
     * Whether [box] lies wholly inside one part of the area, holes honored. A box that touches
     * the boundary does not count as inside.
     */
    fun covers(box: BoundingBox): Boolean = overlaps(bounds, box) && polygons.any { it.covers(box) }
}

private class Polygon(val outer: List<LatLon>, val holes: List<List<LatLon>>) {
    fun contains(point: LatLon): Boolean = inRing(point, outer) && holes.none { inRing(point, it) }

    fun intersects(box: BoundingBox): Boolean {
        if (outer.any { it in box }) return true
        if (corners(box).any { inRing(it, outer) }) return true
        return edgesCross(outer, box)
    }

    fun covers(box: BoundingBox): Boolean =
        corners(box).all { inRing(it, outer) } && !edgesCross(outer, box) && holes.none { Polygon(it, emptyList()).intersects(box) }

    private fun corners(box: BoundingBox) = listOf(
        LatLon(box.south, box.west), LatLon(box.south, box.east),
        LatLon(box.north, box.east), LatLon(box.north, box.west),
    )

    private fun edgesCross(ring: List<LatLon>, box: BoundingBox): Boolean {
        val corners = corners(box)
        val boxEdges = (corners + corners.first()).zipWithNext()
        return (ring + ring.first()).zipWithNext().any { edge -> boxEdges.any { crosses(edge, it) } }
    }
}

private fun polygon(rings: JsonArray): Polygon {
    require(rings.isNotEmpty()) { "polygon without rings" }
    val parsed = rings.map { ring ->
        ring.jsonArray.map { pair ->
            val (lon, lat) = pair.jsonArray.map { it.jsonPrimitive.double }
            LatLon(lat, lon)
        }.also { require(it.size >= 4) { "a ring needs at least four positions" } }
    }
    return Polygon(parsed.first(), parsed.drop(1))
}

/** Even-odd ray casting with longitude as x and latitude as y. */
private fun inRing(point: LatLon, ring: List<LatLon>): Boolean {
    var inside = false
    var j = ring.lastIndex
    for (i in ring.indices) {
        val a = ring[i]
        val b = ring[j]
        if ((a.lat > point.lat) != (b.lat > point.lat) &&
            point.lon < (b.lon - a.lon) * (point.lat - a.lat) / (b.lat - a.lat) + a.lon
        ) {
            inside = !inside
        }
        j = i
    }
    return inside
}

private fun overlaps(a: BoundingBox, b: BoundingBox): Boolean =
    a.south <= b.north && b.south <= a.north && a.west <= b.east && b.west <= a.east

/** Whether two segments meet, touching included. */
private fun crosses(p: Pair<LatLon, LatLon>, q: Pair<LatLon, LatLon>): Boolean {
    val d1 = orientation(q.first, q.second, p.first)
    val d2 = orientation(q.first, q.second, p.second)
    val d3 = orientation(p.first, p.second, q.first)
    val d4 = orientation(p.first, p.second, q.second)
    if (d1 == 0.0 && d2 == 0.0) return spansOverlap(p, q)
    return d1 * d2 <= 0 && d3 * d4 <= 0
}

private fun orientation(a: LatLon, b: LatLon, c: LatLon): Double =
    Math.signum((b.lon - a.lon) * (c.lat - a.lat) - (b.lat - a.lat) * (c.lon - a.lon))

private fun spansOverlap(p: Pair<LatLon, LatLon>, q: Pair<LatLon, LatLon>): Boolean =
    minOf(p.first.lon, p.second.lon) <= maxOf(q.first.lon, q.second.lon) &&
        minOf(q.first.lon, q.second.lon) <= maxOf(p.first.lon, p.second.lon) &&
        minOf(p.first.lat, p.second.lat) <= maxOf(q.first.lat, q.second.lat) &&
        minOf(q.first.lat, q.second.lat) <= maxOf(p.first.lat, p.second.lat)
