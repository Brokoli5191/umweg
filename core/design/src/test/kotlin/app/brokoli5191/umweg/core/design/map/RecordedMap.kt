package app.brokoli5191.umweg.core.design.map

import androidx.compose.runtime.snapshots.Snapshot
import app.brokoli5191.umweg.core.wander.geo.LatLon

/**
 * Changes state from the test, and lets Compose know as the app does before every frame: the
 * test's clock makes frames only for those that wait for one.
 */
internal inline fun change(block: () -> Unit) {
    block()
    Snapshot.sendApplyNotifications()
}

/** What the route's effect sent to the map, each with the test clock's time in ms. */
internal class RecordedMap(private val now: () -> Long) : RouteLayers {
    class At<T>(val time: Long, val value: T)

    var route: List<LatLon> = emptyList()
        private set
    var baseline: List<LatLon> = emptyList()
        private set
    val reveals = mutableListOf<At<Float>>()

    /** The stops drawn, by id, with how far each has popped in. */
    val stops = mutableListOf<At<Map<String, Float>>>()

    override fun setRoute(path: List<LatLon>) {
        route = path
    }

    override fun setBaseline(path: List<LatLon>) {
        baseline = path
    }

    override fun setReveal(fraction: Float) {
        reveals += At(now(), fraction)
    }

    override fun setStops(stops: List<MapStop>, progress: (String) -> Float) {
        this.stops += At(now(), stops.associate { it.id to progress(it.id) })
    }

    /** How long after the route came onto the map it was first whole, in ms. */
    fun wholeAfter(): Long = reveals.first { it.value >= 1f }.time - reveals.first().time

    /** How much of the route showed at [time]. */
    fun revealAt(time: Long): Float = reveals.last { it.time <= time }.value
}
