package app.brokoli5191.umweg.core.data.city

import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One record of a city source: its fields as text, and where it is if the geometry says so. */
internal class Record(val id: String?, val fields: Map<String, String>, val position: LatLon?) {
    operator fun get(field: String): String? = fields[field]?.takeIf { it.isNotBlank() }
}

/**
 * True if a FeatureCollection holds as many features as were asked for ([limit]), or the server
 * says it stopped early (ArcGIS: `exceededTransferLimit`): the area holds more.
 */
internal fun cutOff(root: JsonElement, limit: Int): Boolean {
    val collection = root as? JsonObject ?: return false
    val features = (collection["features"] as? JsonArray)?.size ?: 0
    val exceeded = listOfNotNull(collection["exceededTransferLimit"], (collection["properties"] as? JsonObject)?.get("exceededTransferLimit"))
        .any { (it as? JsonPrimitive)?.booleanOrNull == true }
    return features >= limit || exceeded
}

/**
 * How many features match the query, for the servers that say: OGC WFS 2.0 `numberMatched`,
 * GeoServer's `totalFeatures`. Null if absent or not a number (WFS 2.0 allows `"unknown"`).
 * Only used to cut a cut-off area into enough parts: not every server counts what the query
 * matches rather than what it returned.
 */
internal fun matchedCount(root: JsonElement): Int? {
    val collection = root as? JsonObject ?: return null
    return listOf("numberMatched", "totalFeatures").firstNotNullOfOrNull { key ->
        (collection[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()?.takeIf { it >= 0 }
    }
}

/** The features of a GeoJSON FeatureCollection; a geometry other than a point is reduced to one. */
internal fun geoJsonRecords(root: JsonElement): List<Record> {
    val features = (root as? JsonObject)?.get("features") as? JsonArray ?: throw IllegalArgumentException("not a FeatureCollection")
    return features.mapNotNull { feature ->
        val obj = feature as? JsonObject ?: return@mapNotNull null
        val properties = (obj["properties"] as? JsonObject).orEmpty().mapValues { (_, v) -> v.text() }
            .filterValues { it != null }.mapValues { it.value!! }
        Record(
            id = (obj["id"] as? JsonPrimitive)?.contentOrNull,
            fields = properties,
            position = (obj["geometry"] as? JsonObject)?.let(::representativePoint),
        )
    }
}

private fun JsonElement.text(): String? = when (this) {
    is JsonNull -> null
    is JsonPrimitive -> contentOrNull
    else -> toString()
}

/**
 * A point for a geometry: the point itself, the middle vertex of a line, the average of a
 * polygon's outer ring (good enough for a glyph on a map).
 */
internal fun representativePoint(geometry: JsonObject): LatLon? {
    val coordinates = geometry["coordinates"] ?: return null
    fun position(e: JsonElement): LatLon? {
        val pair = e.jsonArray
        val lon = pair.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: return null
        val lat = pair.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: return null
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) LatLon(lat, lon) else null
    }
    fun average(ring: JsonArray): LatLon? {
        val points = ring.mapNotNull(::position).let { if (it.size > 1 && it.first() == it.last()) it.dropLast(1) else it }
        if (points.isEmpty()) return null
        return LatLon(points.sumOf { it.lat } / points.size, points.sumOf { it.lon } / points.size)
    }
    return runCatching {
        when (geometry["type"]?.jsonPrimitive?.contentOrNull) {
            "Point" -> position(coordinates)
            "MultiPoint", "LineString" -> coordinates.jsonArray.let { it.getOrNull(it.size / 2) }?.let(::position)
            "MultiLineString" -> coordinates.jsonArray.firstOrNull()?.jsonArray?.let { it.getOrNull(it.size / 2) }?.let(::position)
            "Polygon" -> coordinates.jsonArray.firstOrNull()?.jsonArray?.let(::average)
            "MultiPolygon" -> coordinates.jsonArray.firstOrNull()?.jsonArray?.firstOrNull()?.jsonArray?.let(::average)
            else -> null
        }
    }.getOrNull()
}

/** RFC 4180 CSV with a header row: quoted fields, doubled quotes, line breaks inside quotes. */
internal fun csvRecords(text: String, delimiter: Char): List<Record> {
    val rows = parseCsv(text.removePrefix("\uFEFF"), delimiter)
    val header = rows.firstOrNull()?.map { it.trim() } ?: return emptyList()
    return rows.drop(1).filter { row -> row.any { it.isNotBlank() } }.map { row ->
        Record(id = null, fields = header.zip(row).toMap(), position = null)
    }
}

private fun parseCsv(text: String, delimiter: Char): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
            c == '"' && (quoted || field.isEmpty()) -> quoted = !quoted
            quoted -> field.append(c)
            c == delimiter -> { row += field.toString(); field.clear() }
            c == '\n' || c == '\r' -> {
                if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
                row += field.toString(); field.clear()
                rows += row; row = mutableListOf()
            }
            else -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) {
        row += field.toString()
        rows += row
    }
    return rows
}

private fun JsonObject?.orEmpty(): JsonObject = this ?: JsonObject(emptyMap())
