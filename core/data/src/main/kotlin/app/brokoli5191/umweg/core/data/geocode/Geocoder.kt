package app.brokoli5191.umweg.core.data.geocode

import app.brokoli5191.umweg.core.wander.geo.LatLon

/** Finds places by name or address while the user types. */
interface Geocoder {
    /**
     * Places matching [query], preferring those near [near].
     *
     * @param language ISO 639 code of the app language; the source may fall back to local names.
     * @throws java.io.IOException if the source cannot answer.
     */
    suspend fun search(query: String, near: LatLon?, language: String): List<Place>
}

data class Place(
    /** The same for the same place across searches. */
    val id: String,
    val name: String,
    /** Where it is, most specific first (street, then area or country), without [name]. */
    val address: List<String>,
    val position: LatLon,
)
