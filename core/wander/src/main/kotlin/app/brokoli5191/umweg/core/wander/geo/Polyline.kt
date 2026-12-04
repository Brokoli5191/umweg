package app.brokoli5191.umweg.core.wander.geo

import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * The encoded polyline format (Google's algorithm). Valhalla uses it with 6 decimal digits
 * ("polyline6"), Google with 5.
 */
object Polyline {
    fun decode(encoded: String, precision: Int = 6): List<LatLon> {
        val factor = 10.0.pow(precision)
        val points = ArrayList<LatLon>(encoded.length / 4)
        var index = 0
        var lat = 0L
        var lon = 0L
        fun next(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                require(index < encoded.length) { "truncated polyline" }
                val b = encoded[index++].code - 63
                require(b in 0..63) { "not a polyline character at ${index - 1}" }
                result = result or ((b and 0x1f).toLong() shl shift)
                shift += 5
                if (b < 0x20) break
            }
            return if (result and 1L != 0L) (result shr 1).inv() else result shr 1
        }
        while (index < encoded.length) {
            lat += next()
            lon += next()
            points += LatLon(lat / factor, lon / factor)
        }
        return points
    }

    fun encode(points: List<LatLon>, precision: Int = 6): String {
        val factor = 10.0.pow(precision)
        val out = StringBuilder()
        var lastLat = 0L
        var lastLon = 0L
        fun write(value: Long) {
            var v = if (value < 0) (value shl 1).inv() else value shl 1
            while (v >= 0x20) {
                out.append(((0x20 or (v and 0x1f).toInt()) + 63).toChar())
                v = v shr 5
            }
            out.append((v.toInt() + 63).toChar())
        }
        for (p in points) {
            val lat = (p.lat * factor).roundToLong()
            val lon = (p.lon * factor).roundToLong()
            write(lat - lastLat)
            write(lon - lastLon)
            lastLat = lat
            lastLon = lon
        }
        return out.toString()
    }
}
