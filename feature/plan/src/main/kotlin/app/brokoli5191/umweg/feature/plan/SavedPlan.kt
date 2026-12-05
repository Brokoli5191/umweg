package app.brokoli5191.umweg.feature.plan

import androidx.lifecycle.SavedStateHandle
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.wander.geo.LatLon

/**
 * What of the plan survives the system ending the process: the places picked, the detour and
 * whether the start field is open. The rest is made again from these. A [Place] is kept as its
 * plain parts, which the saved state takes without a Parcelable.
 */
internal data class Picks(val destination: Place?, val start: Place?, val detourStop: Int, val startFieldShown: Boolean) {
    /** The screen state to begin with, before the plan made from it is there. */
    fun toState(): PlanUiState = PlanUiState(
        destinationQuery = destination?.name.orEmpty(),
        startQuery = start?.name.orEmpty(),
        destination = destination,
        start = start,
        startFieldShown = startFieldShown || start != null,
        detourStop = detourStop,
    )

    fun saveTo(handle: SavedStateHandle) {
        handle.putPlace(DESTINATION, destination)
        handle.putPlace(START, start)
        handle[DETOUR_STOP] = detourStop
        handle[START_FIELD_SHOWN] = startFieldShown
    }

    companion object {
        fun of(state: PlanUiState) = Picks(state.destination, state.start, state.detourStop, state.startFieldShown)

        fun from(handle: SavedStateHandle) = Picks(
            destination = handle.getPlace(DESTINATION),
            start = handle.getPlace(START),
            detourStop = (handle.get<Int>(DETOUR_STOP) ?: PlanUiState.DEFAULT_DETOUR_STOP).coerceIn(DetourPercents.indices),
            startFieldShown = handle.get<Boolean>(START_FIELD_SHOWN) ?: false,
        )

        private const val DESTINATION = "destination"
        private const val START = "start"
        private const val DETOUR_STOP = "detourStop"
        private const val START_FIELD_SHOWN = "startFieldShown"

        private fun SavedStateHandle.putPlace(key: String, place: Place?) {
            this["$key.id"] = place?.id
            this["$key.name"] = place?.name
            this["$key.address"] = place?.address?.let { ArrayList(it) }
            this["$key.position"] = place?.position?.let { doubleArrayOf(it.lat, it.lon) }
        }

        private fun SavedStateHandle.getPlace(key: String): Place? {
            val id = get<String>("$key.id") ?: return null
            val name = get<String>("$key.name") ?: return null
            val position = get<DoubleArray>("$key.position")?.takeIf { it.size == 2 } ?: return null
            val address = get<ArrayList<String>>("$key.address").orEmpty()
            // Saved state is not trusted to hold a position: a bad one is no place.
            return runCatching { Place(id, name, address, LatLon(position[0], position[1])) }.getOrNull()
        }
    }
}
