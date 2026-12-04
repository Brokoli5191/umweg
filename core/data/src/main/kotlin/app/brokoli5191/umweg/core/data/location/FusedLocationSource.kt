package app.brokoli5191.umweg.core.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import androidx.core.content.ContextCompat
import app.brokoli5191.umweg.core.wander.geo.LatLon
import com.google.android.gms.common.api.ApiException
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

/**
 * [LocationSource] on Google Play services' fused location provider (docs/SPEC.md, section 6).
 * A device without Play services, or with too old a version, has no position here: [current]
 * answers null and [updates] stays silent, so the plan asks for a start instead.
 */
class FusedLocationSource(context: Context) : LocationSource {
    private val context = context.applicationContext
    private val client = LocationServices.getFusedLocationProviderClient(this.context)

    private fun permitted(): Boolean = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    // await(CancellationTokenSource) cancels the Play services task with the coroutine.
    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun current(): Fix? {
        if (!permitted()) return null
        val cancellation = CancellationTokenSource()
        return try {
            val fresh = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cancellation.token).await(cancellation)
            (fresh ?: client.lastLocation.await())?.toFix()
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
                    result.lastLocation?.let { trySend(it.toFix()) }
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

    private companion object {
        const val PRECISE_INTERVAL_MS = 1_000L
        const val BALANCED_INTERVAL_MS = 10_000L
    }
}

private fun Location.toFix() = Fix(
    position = LatLon(latitude, longitude),
    bearing = if (hasBearing()) bearing else null,
    accuracyMeters = if (hasAccuracy()) accuracy else null,
)
