package app.brokoli5191.umweg.core.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import app.brokoli5191.umweg.core.wander.geo.LatLon
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LastLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * [LocationSource] on Google Play services' fused location provider (docs/SPEC.md, section 6).
 * A device without Play services, or with too old a version, has no position here: [current]
 * answers null and [updates] stays silent, so the plan asks for a start instead.
 */
class FusedLocationSource internal constructor(
    context: Context,
    private val client: FusedLocationProviderClient,
    private val freshTimeoutMs: Long = FRESH_TIMEOUT_MS,
    private val preciseTimeoutMs: Long = PRECISE_TIMEOUT_MS,
    private val playServicesAvailable: (Context) -> Boolean = ::playServicesWork,
) : LocationSource {
    constructor(context: Context) : this(context, LocationServices.getFusedLocationProviderClient(context.applicationContext))

    private val context = context.applicationContext

    override fun readiness(): LocationReadiness {
        if (!playServicesAvailable(context)) return LocationReadiness.NoPlayServices
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        return if (manager != null && LocationManagerCompat.isLocationEnabled(manager)) LocationReadiness.Ready else LocationReadiness.LocationOff
    }

    private fun permitted(): Boolean = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    // await(CancellationTokenSource) cancels the Play services task with the coroutine.
    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun current(precise: Boolean): Fix? {
        if (!permitted()) return null
        return try {
            // The caller gives up after its own limit: leave time for the last-known fallback.
            val timeoutMs = if (precise) preciseTimeoutMs else freshTimeoutMs
            val fresh = withTimeoutOrNull(timeoutMs) {
                val cancellation = CancellationTokenSource()
                // The duration is how long Play services may wait for a fix; the max update age is
                // how old a cached position may be to count as the answer. Age 0 means only a
                // freshly derived one: the balanced updates of the plan screen keep a rough fix
                // cached, and a young one would answer the precise ask before GPS starts.
                val request = CurrentLocationRequest.Builder()
                    .setPriority(if (precise) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                    .setDurationMillis(timeoutMs)
                    .setMaxUpdateAgeMillis(if (precise) PRECISE_MAX_AGE_MS else FRESH_MAX_AGE_MS)
                    .build()
                client.getCurrentLocation(request, cancellation.token).await(cancellation)
            }
            // The last known position is the rough fix again: a precise ask has no fallback.
            val fix = fresh ?: if (precise) null else client.getLastLocation(LastLocationRequest.Builder().setMaxUpdateAgeMillis(LAST_MAX_AGE_MS).build()).await()
            fix?.toFix()
        } catch (_: SecurityException) {
            null
        } catch (_: ApiException) {
            null // Play services missing or out of date.
        }
    }

    override fun updates(precise: Boolean): Flow<Fix> {
        if (!permitted()) return emptyFlow()
        return callbackFlow {
            val request = LocationRequest.Builder(
                if (precise) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                if (precise) PRECISE_INTERVAL_MS else BALANCED_INTERVAL_MS,
            ).build()
            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.toFix()?.let { trySend(it) }
                }
            }
            try {
                client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            } catch (_: SecurityException) {
                close() // Permission withdrawn in the meantime: no positions, no crash.
            }
            awaitClose { client.removeLocationUpdates(callback) }
        }
    }

    internal companion object {
        /** Well below PlanViewModel's 15 s. */
        const val FRESH_TIMEOUT_MS = 8_000L

        /** How long a GPS fix may take (a cold start can need this long). Below PlanViewModel's limit for it. */
        const val PRECISE_TIMEOUT_MS = 15_000L

        /** A precise ask takes no cached position at all: a cached one may be the rough fix. */
        const val PRECISE_MAX_AGE_MS = 0L

        /** A cached position this young is as good as a fresh one for balanced accuracy. */
        const val FRESH_MAX_AGE_MS = 60_000L

        /**
         * The last known position counts for "where am I now" only for a few minutes: a walk
         * starts where the user stands, and a position from an hour ago may be in another town.
         */
        const val LAST_MAX_AGE_MS = 5 * 60_000L

        const val PRECISE_INTERVAL_MS = 1_000L
        const val BALANCED_INTERVAL_MS = 10_000L
    }
}

private fun playServicesWork(context: Context): Boolean =
    GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

/**
 * Null for a location with no real position (a mock provider can send NaN or out-of-range
 * degrees): [LatLon] would throw on it, in the location callback or in [FusedLocationSource.current].
 * A bearing or accuracy that is not a finite number is left out.
 */
internal fun Location.toFix(): Fix? {
    if (!latitude.isFinite() || !longitude.isFinite() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return Fix(
        position = LatLon(latitude, longitude),
        bearing = if (hasBearing() && bearing.isFinite()) bearing else null,
        accuracyMeters = if (hasAccuracy() && accuracy.isFinite()) accuracy else null,
    )
}
