package app.brokoli5191.umweg.core.data.route

import app.brokoli5191.umweg.core.data.net.HttpResult
import app.brokoli5191.umweg.core.data.net.Throttle
import app.brokoli5191.umweg.core.data.net.fetch
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.RoutingException.Reason
import app.brokoli5191.umweg.core.wander.route.Waypoint
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Walking routes from Valhalla (`pedestrian` costing, docs/DATA_SOURCES.md).
 *
 * @param language the app language (ISO 639). Valhalla has it as an alias ("de" for de-DE) or
 *   answers in English, which is the fallback the spec asks for.
 * @param costing the costing options of every walk, the direct one as well as the walk
 *   through the stops, so that the extra time is the stops' alone.
 * @param minInterval the least time from the answer to one request to the start of the next;
 *   the public FOSSGIS instance allows one request per second.
 */
class ValhallaRouter(
    private val client: Call.Factory,
    baseUrl: String,
    private val language: () -> String,
    private val costing: PedestrianCosting = PedestrianCosting(),
    minInterval: Duration = 1.seconds,
) : Router {
    private val endpoint: HttpUrl = baseUrl.toHttpUrl().newBuilder().addPathSegment("route").build()
    private val throttle = Throttle(minInterval)

    override suspend fun route(waypoints: List<Waypoint>): Route = route(waypoints, emptyList())

    /**
     * The walk through [waypoints] on no way that crosses or lies inside one of the rings of
     * [avoid], sent as `exclude_polygons`, each point as `[lon, lat]` (docs/DATA_SOURCES.md).
     */
    override suspend fun route(waypoints: List<Waypoint>, avoid: List<List<LatLon>>): Route {
        require(waypoints.size >= 2) { "a route needs a start and a destination" }
        val request = ValhallaRequest(
            locations = waypoints.mapIndexed { i, w ->
                val inner = i != 0 && i != waypoints.lastIndex
                // "via": no leg, no arrival, but a U-turn is allowed, so a stop at the end of a
                // dead end stays reachable ("through" forbids the U-turn).
                ValhallaLocation(w.position.lat, w.position.lon, if (w.passThrough && inner) "via" else "break")
            },
            language = language(),
            costingOptions = ValhallaCostingOptions(pedestrian = costing),
        )
        val fields = json.encodeToJsonElement(ValhallaRequest.serializer(), request).jsonObject
        val body = if (avoid.isEmpty()) fields else JsonObject(fields + (EXCLUDE_POLYGONS to avoid.toJson()))
        val call = Request.Builder()
            .url(endpoint)
            .post(body.toString().toRequestBody(JSON_TYPE))
            .build()
        val result = try {
            throttle.run { client.fetch(call) }
        } catch (e: IOException) {
            throw RoutingException(Reason.Unavailable, "Valhalla could not be reached", e)
        }
        if (!result.isSuccessful) throw result.toRoutingException()
        return try {
            parseValhallaRoute(result.body)
        } catch (e: SerializationException) {
            throw RoutingException(Reason.Unavailable, "Valhalla answered something unexpected", e)
        } catch (e: IllegalArgumentException) {
            throw RoutingException(Reason.Unavailable, "Valhalla answered something unexpected", e)
        }
    }

    private companion object {
        val JSON_TYPE = "application/json".toMediaType()
        const val EXCLUDE_POLYGONS = "exclude_polygons"
    }
}

/** Rings as Valhalla reads them: an array of rings, each an array of `[lon, lat]` points. */
private fun List<List<LatLon>>.toJson(): JsonArray =
    JsonArray(map { ring -> JsonArray(ring.map { JsonArray(listOf(JsonPrimitive(it.lon), JsonPrimitive(it.lat))) }) })

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

internal fun parseValhallaRoute(body: String): Route {
    val trip = json.decodeFromString<ValhallaResponse>(body).trip
    val toMeters = if (trip.units == "miles" || trip.units == "mi") METERS_PER_MILE else METERS_PER_KILOMETER
    val path = ArrayList<LatLon>()
    val maneuvers = ArrayList<Maneuver>()
    for (leg in trip.legs) {
        val points = Polyline.decode(leg.shape, precision = 6)
        // Each leg starts where the previous one ended; keep that point once.
        val offset = if (path.isEmpty()) 0 else path.size - 1
        path += if (path.isEmpty()) points else points.drop(1)
        leg.maneuvers.mapTo(maneuvers) { m ->
            Maneuver(
                kind = maneuverKind(m.type),
                instruction = m.instruction,
                lengthMeters = m.length * toMeters,
                durationSeconds = m.time,
                pathIndex = offset + m.beginShapeIndex,
            )
        }
    }
    require(path.size >= 2) { "a route without a path" }
    return Route(path, trip.summary.length * toMeters, trip.summary.time, maneuvers)
}

/** Valhalla's maneuver types (api/route/api-reference, "maneuver type"). */
internal fun maneuverKind(type: Int): ManeuverKind = when (type) {
    1, 2, 3 -> ManeuverKind.Depart
    4, 5, 6 -> ManeuverKind.Arrive
    7, 8, 17, 22, 25 -> ManeuverKind.Straight
    9, 20, 23, 37 -> ManeuverKind.SlightRight
    10, 18 -> ManeuverKind.Right
    11 -> ManeuverKind.SharpRight
    12, 13 -> ManeuverKind.UTurn
    14 -> ManeuverKind.SharpLeft
    15, 19 -> ManeuverKind.Left
    16, 21, 24, 38 -> ManeuverKind.SlightLeft
    40, 41 -> ManeuverKind.Stairs
    else -> ManeuverKind.Other
}

private fun HttpResult.toRoutingException(): RoutingException {
    val error = try {
        json.decodeFromString<ValhallaError>(body)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
    val reason = when (error?.code) {
        in NO_ROUTE_CODES, FAILED_ON_THESE_LOCATIONS -> Reason.NoRoute
        in TOO_FAR_CODES -> Reason.TooFar
        else -> Reason.Unavailable
    }
    return RoutingException(reason, "Valhalla answered HTTP $code (${error?.code}: ${error?.message})")
}

// Error codes from Valhalla's API reference ("Internal error codes and conditions").
private val NO_ROUTE_CODES = setOf(170, 171, 441, 442, 443)
private val TOO_FAR_CODES = setOf(154)

/**
 * "Unknown", with HTTP 500: Valhalla failed on this request, not in general. It did on two
 * stops less than a metre apart (2026-12-04); a walk through other stops can still work.
 */
private const val FAILED_ON_THESE_LOCATIONS = 499

private const val METERS_PER_KILOMETER = 1_000.0
private const val METERS_PER_MILE = 1_609.344

@Serializable
private class ValhallaRequest(
    val locations: List<ValhallaLocation>,
    val costing: String = "pedestrian",
    @SerialName("costing_options") val costingOptions: ValhallaCostingOptions,
    val units: String = "kilometers",
    val language: String,
    @SerialName("directions_type") val directionsType: String = "instructions",
)

/** `costing_options`, keyed by costing (api/route/api-reference, "Costing options"). */
@Serializable
private class ValhallaCostingOptions(val pedestrian: PedestrianCosting)

@Serializable
private class ValhallaLocation(val lat: Double, val lon: Double, val type: String)

@Serializable
private class ValhallaResponse(val trip: ValhallaTrip)

@Serializable
private class ValhallaTrip(
    val legs: List<ValhallaLeg>,
    val summary: ValhallaSummary,
    val units: String? = null,
    val language: String? = null,
)

@Serializable
private class ValhallaLeg(val shape: String, val maneuvers: List<ValhallaManeuver> = emptyList())

@Serializable
private class ValhallaSummary(val length: Double, val time: Double)

@Serializable
private class ValhallaManeuver(
    val type: Int,
    val instruction: String = "",
    val length: Double = 0.0,
    val time: Double = 0.0,
    @SerialName("begin_shape_index") val beginShapeIndex: Int = 0,
)

@Serializable
private class ValhallaError(
    @SerialName("error_code") val code: Int? = null,
    @SerialName("error") val message: String? = null,
)
