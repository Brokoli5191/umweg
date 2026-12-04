package app.brokoli5191.umweg.core.wander.nav

/** Announce [maneuver] now: it is [thresholdMeters] or less ahead. */
data class Announcement(val maneuver: UpcomingManeuver, val thresholdMeters: Double)

/**
 * When to announce the next maneuver (docs/SPEC.md, section 6): once as it comes within each of
 * [thresholdsMeters]. A maneuver first seen inside several of them is announced once, for the
 * nearest; one that was announced is not announced again for a threshold it already passed.
 */
class Announcer(thresholdsMeters: List<Double> = THRESHOLDS_METERS) {
    private val thresholds = thresholdsMeters.sortedDescending()
    private var maneuver = -1

    /** The nearest threshold announced for [maneuver] so far. */
    private var announced = Double.POSITIVE_INFINITY

    fun update(next: UpcomingManeuver?): Announcement? {
        if (next == null) return null
        if (next.index != maneuver) {
            maneuver = next.index
            announced = Double.POSITIVE_INFINITY
        }
        val within = thresholds.lastOrNull { next.distanceMeters <= it } ?: return null
        if (within >= announced) return null
        announced = within
        return Announcement(next, within)
    }

    companion object {
        /** docs/SPEC.md, section 6. */
        val THRESHOLDS_METERS = listOf(100.0, 30.0)
    }
}
