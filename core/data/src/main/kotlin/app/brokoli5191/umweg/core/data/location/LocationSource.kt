package app.brokoli5191.umweg.core.data.location

import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlinx.coroutines.flow.Flow

/** Where the user is. Without location permission it knows nothing and says so with null/empty. */
interface LocationSource {
    /**
     * A fresh position if one can be had soon, else the last known one, else null: balanced
     * accuracy, which may be a cell-level fix. With [precise] one GPS-grade fix instead: asked
     * for fresh, never the last known position (that would be the rough fix again), and null
     * when none comes in time. It can take longer, so the caller gives it a time of its own.
     */
    suspend fun current(precise: Boolean = false): Fix?

    /**
     * Positions while collected. [precise] asks for GPS-grade accuracy (navigation); otherwise
     * the balanced, battery-friendly mode used while planning.
     */
    fun updates(precise: Boolean): Flow<Fix>

    /** Whether positions can come at all, so that a walk is not started to wait for them forever. */
    fun readiness(): LocationReadiness = LocationReadiness.Ready
}

/** Why [LocationSource.updates] would stay silent, as far as the phone can tell beforehand. */
enum class LocationReadiness {
    Ready,

    /** The phone's Location switch is off. */
    LocationOff,

    /** Google Play services is missing, disabled or too old. */
    NoPlayServices,
}

data class Fix(
    val position: LatLon,
    /** Direction of travel in degrees clockwise from north, if moving. */
    val bearing: Float?,
    val accuracyMeters: Float?,
)
