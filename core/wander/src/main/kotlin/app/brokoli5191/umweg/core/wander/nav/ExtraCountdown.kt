package app.brokoli5191.umweg.core.wander.nav

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import kotlin.math.max
import kotlin.math.min

/**
 * The extra minutes of the bottom bar (docs/SPEC.md, flow C), counting down as the detours are
 * walked: what is left of the walk, less the direct walk from here to [end]. The direct walk is
 * estimated from the straight distance at the pace of the planned direct walk, seconds per
 * meter as the crow flies; the count never goes up again.
 *
 * At the start it is the plan's extra time exactly: the direct walk is the planned one.
 *
 * @param start where the planned direct walk starts.
 * @param baselineSeconds how long the planned direct walk takes.
 */
class ExtraCountdown(start: LatLon, private val end: LatLon, baselineSeconds: Double) {
    private val secondsPerMeter = start.distanceTo(end).let { if (it < 1.0) 0.0 else baselineSeconds / it }
    private var extra = Double.POSITIVE_INFINITY

    /** The extra seconds still ahead, at [position] with [remainingSeconds] of the walk left. */
    fun update(position: LatLon, remainingSeconds: Double): Double {
        extra = min(extra, max(0.0, remainingSeconds - position.distanceTo(end) * secondsPerMeter))
        return extra
    }
}
