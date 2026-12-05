package app.brokoli5191.umweg.core.wander.nav

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.plan.Candidate

/**
 * The stops the walker is passing.
 *
 * @property reached the stops come within [PassingDetector.ENTER_METERS] for the first time on
 *   this walk, with this fix.
 * @property near the stops within reach now, the nearest first.
 */
data class Passing(val reached: List<Candidate>, val near: List<Candidate>)

/**
 * Which stops the walker is passing (docs/SPEC.md, section 6): a stop is near from
 * [ENTER_METERS] and stays near until [EXIT_METERS], so the card does not flicker at the edge.
 * A stretch is near along its whole length.
 */
class PassingDetector(stops: List<Candidate>) {
    private var stops = stops
    private val near = mutableSetOf<String>()
    private val reached = mutableSetOf<String>()

    /** The walk changed (a new route): these are its stops now. A stop reached stays reached. */
    fun setStops(stops: List<Candidate>) {
        this.stops = stops
        near.retainAll(stops.map { it.poi.id }.toSet())
    }

    /**
     * A fix too coarse to reach a stop (see [canReach]) reaches none. It leaves a stop only when
     * even its accuracy circle is beyond [EXIT_METERS], so a run of poor fixes in an arcade does
     * not keep a stop far behind on the card.
     */
    fun update(position: LatLon, accuracyMeters: Double? = null): Passing {
        val poor = !canReach(accuracyMeters)
        val slack = if (poor) accuracyMeters ?: 0.0 else 0.0
        val first = mutableListOf<Candidate>()
        val distances = HashMap<String, Double>()
        for (stop in stops) {
            val id = stop.poi.id
            val distance = distance(position, stop)
            distances[id] = distance
            if (id in near) {
                if (distance - slack > EXIT_METERS) near -= id
            } else if (!poor && distance <= ENTER_METERS) {
                near += id
                if (reached.add(id)) first += stop
            }
        }
        return Passing(first, stops.filter { it.poi.id in near }.sortedBy { distances.getValue(it.poi.id) })
    }

    private fun distance(position: LatLon, stop: Candidate): Double =
        stop.ends?.let { (a, b) -> listOf(a, b).distanceTo(position) } ?: position.distanceTo(stop.poi.position)

    companion object {
        /** docs/SPEC.md, section 6. */
        const val ENTER_METERS = 40.0
        const val EXIT_METERS = 70.0

        /**
         * Whether a fix is good enough to reach a stop or to arrive: its accuracy is no worse than
         * [ENTER_METERS]. That still rejects the network fixes of 100 m and more, but not the 30 to 40 m
         * that narrow lanes give. A looser cut than [OffRouteDetector.isPoor], which guards route jumps.
         */
        fun canReach(accuracyMeters: Double?): Boolean = accuracyMeters == null || accuracyMeters <= ENTER_METERS
    }
}
