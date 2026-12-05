package app.brokoli5191.umweg.core.data.geocode

import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.data.net.fetch
import app.brokoli5191.umweg.core.wander.geo.LatLon
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

/**
 * Autocomplete with Photon (docs/DATA_SOURCES.md): one request per call, biased to [Geocoder.search]'s
 * `near`, names in the app language where the instance has them.
 */
class PhotonGeocoder(
    private val client: Call.Factory,
    baseUrl: String,
    private val limit: Int = 8,
) : Geocoder {
    private val endpoint: HttpUrl = baseUrl.toHttpUrl().newBuilder().addPathSegment("api").build()

    // An instance supports a fixed set of languages and answers HTTP 400 for others
    // (the public one: de, en, fr). Those are then searched with local names.
    private val rejectedLanguages: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override suspend fun search(query: String, near: LatLon?, language: String): List<Place> {
        val text = query.trim()
        if (text.isEmpty()) return emptyList()
        val lang = language.lowercase().takeUnless { it.isEmpty() || it in rejectedLanguages } ?: LOCAL_NAMES
        val result = client.fetch(request(text, near, lang))
        if (result.code == 400 && lang != LOCAL_NAMES && "\"lang\"" in result.body) {
            rejectedLanguages += lang
            return parsePhoton(client.fetch(request(text, near, LOCAL_NAMES)).successBody(SOURCE))
        }
        return parsePhoton(result.successBody(SOURCE))
    }

    private fun request(text: String, near: LatLon?, lang: String): Request {
        val url = endpoint.newBuilder()
            .addQueryParameter("q", text)
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("lang", lang)
            .apply {
                if (near != null) {
                    addQueryParameter("lat", bias(near.lat))
                    addQueryParameter("lon", bias(near.lon))
                }
            }
            .build()
        return Request.Builder().url(url).get().build()
    }

    /** The walker's position goes to a third party: three decimals (about 100 m) are plenty for a bias. */
    private fun bias(degrees: Double): String = String.format(Locale.ROOT, "%.3f", degrees)

    private companion object {
        const val SOURCE = "Photon"

        /** Photon's name for "no translation, local names". */
        const val LOCAL_NAMES = "default"
    }
}

private val json = Json { ignoreUnknownKeys = true }

internal fun parsePhoton(body: String): List<Place> {
    val response = try {
        json.decodeFromString<PhotonResponse>(body)
    } catch (e: IllegalArgumentException) { // SerializationException is one
        throw SourceUnavailableException("Photon answered something unreadable", e)
    }
    return response.features.mapNotNull { it.toPlace() }.distinctBy { it.id }
}

private fun PhotonFeature.toPlace(): Place? {
    if (geometry.type != "Point" || geometry.coordinates.size < 2) return null
    val p = properties
    val street = listOfNotNull(p.street, p.housenumber).joinToString(" ").ifBlank { null }
    val name = p.name ?: street ?: return null
    // The nearest named area that is not the place itself (a town's own result names the town).
    val area = listOf(p.city, p.locality, p.district, p.county, p.state).firstOrNull { it != null && it != name }
    val address = listOfNotNull(street?.takeIf { it != name }, area, p.country?.takeIf { area == null && it != name })
    val position = LatLon(lat = geometry.coordinates[1], lon = geometry.coordinates[0])
    val id = if (p.osmType != null && p.osmId != null) "osm:${p.osmType}${p.osmId}" else "photon:${position.lat},${position.lon}"
    return Place(id, name, address, position)
}

@Serializable
private class PhotonResponse(val features: List<PhotonFeature> = emptyList())

@Serializable
private class PhotonFeature(val geometry: PhotonGeometry, val properties: PhotonProperties)

@Serializable
private class PhotonGeometry(val type: String, val coordinates: List<Double> = emptyList())

@Serializable
private class PhotonProperties(
    @SerialName("osm_type") val osmType: String? = null,
    @SerialName("osm_id") val osmId: Long? = null,
    val name: String? = null,
    val street: String? = null,
    val housenumber: String? = null,
    val locality: String? = null,
    val district: String? = null,
    val city: String? = null,
    val county: String? = null,
    val state: String? = null,
    val country: String? = null,
)
