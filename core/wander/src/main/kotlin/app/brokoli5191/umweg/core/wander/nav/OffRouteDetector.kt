package app.brokoli5191.umweg.core.wander.nav

import kotlin.math.max

/**
 * When to re-route (docs/SPEC.md, flow C): once the walker has been more than [ON_ROUTE_METERS]
 * off the route for [HOLD_MILLIS]. A fix less accurate than that only counts as off by more
 * than its accuracy, so a poor fix alone starts no re-route.
 */
class OffRouteDetector {
    private var offSince: Long? = null

    /** True when it is time to re-route; the wait then starts again. */
    fun update(offMeters: Double, accuracyMeters: Double?, nowMillis: Long): Boolean {
        if (offMeters <= max(ON_ROUTE_METERS, accuracyMeters ?: 0.0)) {
            offSince = null
            return false
        }
        val since = offSince ?: nowMillis.also { offSince = it }
        if (nowMillis - since < HOLD_MILLIS) return false
        offSince = null
        return true
    }

    fun reset() {
        offSince = null
    }

    companion object {
        const val ON_ROUTE_METERS = RouteTracker.ON_ROUTE_METERS

        /**
         * A fix less accurate than [ON_ROUTE_METERS] is too poor to trust for moving along the
         * route: it may not jump the route ahead or engage a re-route. Reaching a stop is judged
         * by [PassingDetector.canReach].
         */
        fun isPoor(accuracyMeters: Double?): Boolean = accuracyMeters != null && accuracyMeters > ON_ROUTE_METERS

        /** docs/SPEC.md, flow C. */
        const val HOLD_MILLIS = 10_000L
    }
}
