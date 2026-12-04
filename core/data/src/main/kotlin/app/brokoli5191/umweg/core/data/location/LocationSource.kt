package app.brokoli5191.umweg.core.data.location

import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlinx.coroutines.flow.Flow

/** Where the user is. Without location permission it knows nothing and says so with null/empty. */
interface LocationSource {
    /** A fresh position if one can be had soon, else the last known one, else null. */
    suspend fun current(): Fix?

    /**
     * Positions while collected. [precise] asks for GPS-grade accuracy (navigation); otherwise
     * the balanced, battery-friendly mode used while planning.
     */
    fun updates(precise: Boolean): Flow<Fix>
}

data class Fix(
    val position: LatLon,
    /** Direction of travel in degrees clockwise from north, if moving. */
    val bearing: Float?,
    val accuracyMeters: Float?,
)
