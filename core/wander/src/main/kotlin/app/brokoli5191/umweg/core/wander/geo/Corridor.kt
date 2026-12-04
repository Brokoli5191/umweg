package app.brokoli5191.umweg.core.wander.geo

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The area a detour may reach: the ellipse with foci [a] and [b] whose major axis is
 * [majorAxisMeters], that is every point whose distances to a and b add up to at most that.
 */
class Corridor(val a: LatLon, val b: LatLon, val majorAxisMeters: Double) {
    init {
        require(majorAxisMeters >= a.distanceTo(b)) { "major axis shorter than the distance between the foci" }
    }

    operator fun contains(point: LatLon): Boolean = point.distanceTo(a) + point.distanceTo(b) <= majorAxisMeters

    /** The smallest north-up box around the ellipse; sources are queried for this box. */
    fun bounds(): BoundingBox {
        val center = LatLon((a.lat + b.lat) / 2, (a.lon + b.lon) / 2)
        val metersPerDegreeLat = EARTH_RADIUS_METERS * PI / 180
        val metersPerDegreeLon = metersPerDegreeLat * cos(Math.toRadians(center.lat))
        // A local flat frame is exact enough at walking scale.
        val dx = (b.lon - a.lon) * metersPerDegreeLon
        val dy = (b.lat - a.lat) * metersPerDegreeLat
        val semiMajor = majorAxisMeters / 2
        val focal = hypot(dx, dy) / 2
        val semiMinor = sqrt(max(0.0, semiMajor * semiMajor - focal * focal))
        val angle = atan2(dy, dx)
        val halfWidth = hypot(semiMajor * cos(angle), semiMinor * sin(angle))
        val halfHeight = hypot(semiMajor * sin(angle), semiMinor * cos(angle))
        return BoundingBox(
            south = center.lat - halfHeight / metersPerDegreeLat,
            west = center.lon - halfWidth / metersPerDegreeLon,
            north = center.lat + halfHeight / metersPerDegreeLat,
            east = center.lon + halfWidth / metersPerDegreeLon,
        )
    }

    companion object {
        /**
         * How much longer a walk through the streets is than the straight line, on average.
         * A city pack may override it.
         */
        const val CIRCUITY = 1.25

        /** The narrowest corridor: stops this close to the direct line still count. */
        const val MIN_SLACK_METERS = 60.0

        /**
         * The corridor for a walk of at most [budgetMeters] through the streets: the major axis
         * is the budget divided by [circuity], and never shorter than the direct distance plus
         * [MIN_SLACK_METERS].
         */
        fun forBudget(a: LatLon, b: LatLon, budgetMeters: Double, circuity: Double = CIRCUITY): Corridor {
            require(circuity >= 1.0) { "circuity below 1: $circuity" }
            val direct = a.distanceTo(b)
            return Corridor(a, b, max(budgetMeters / circuity, direct + MIN_SLACK_METERS))
        }
    }
}
