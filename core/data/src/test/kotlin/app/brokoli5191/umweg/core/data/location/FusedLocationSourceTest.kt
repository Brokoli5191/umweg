package app.brokoli5191.umweg.core.data.location

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.wander.geo.LatLon
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LastLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationResult
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
class FusedLocationSourceTest {
    /**
     * Robolectric's device has no Google Play services, like phones sold without Google's apps.
     * The client fails there with an ApiException, on the main looper, which the test turns.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun withoutPlayServicesThereIsNoPositionAndNoCrash() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val source = FusedLocationSource(app)
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            val answer = scope.async { runCatching { source.current() } }
            val deadline = System.nanoTime() + 10_000_000_000L
            while (!answer.isCompleted && System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(10)
            }
            assertTrue("the location client did not answer", answer.isCompleted)
            assertNull(answer.getCompleted().getOrThrow())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun readinessNamesWhatIsMissing() {
        val manager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val withPlayServices = FusedLocationSource(app, client(ageMs = 0), playServicesAvailable = { true })
        shadowOf(manager).setLocationEnabled(true)
        assertEquals(LocationReadiness.Ready, withPlayServices.readiness())
        shadowOf(manager).setLocationEnabled(false)
        assertEquals(LocationReadiness.LocationOff, withPlayServices.readiness())

        // Play services come first: with the switch on they still decide.
        shadowOf(manager).setLocationEnabled(true)
        val without = FusedLocationSource(app, client(ageMs = 0), playServicesAvailable = { false })
        assertEquals(LocationReadiness.NoPlayServices, without.readiness())
        // Robolectric's device has none.
        assertEquals(LocationReadiness.NoPlayServices, FusedLocationSource(app).readiness())
    }

    private val app get() = ApplicationProvider.getApplicationContext<Application>().also {
        shadowOf(it).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    /**
     * A client whose current location never arrives and whose last location is [ageMs] old.
     * Like Play services it answers null for a last location older than the request allows.
     */
    private fun client(
        ageMs: Long,
        lastRequests: MutableList<LastLocationRequest> = mutableListOf(),
        lastLatitude: Double = 48.2,
    ): FusedLocationProviderClient {
        val location = Location("fused").apply {
            latitude = lastLatitude
            longitude = 16.37
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - ageMs * 1_000_000
        }
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(FusedLocationProviderClient::class.java)) { _, method, args ->
            when {
                method.name == "getCurrentLocation" -> {
                    // The request bounds what Play services would wait; the source must not rely on it.
                    val request = args[0] as CurrentLocationRequest
                    assertTrue(request.durationMillis in 1..10_000)
                    TaskCompletionSource<Location>().task
                }
                method.name == "getLastLocation" && args?.size == 1 -> {
                    val request = args[0] as LastLocationRequest
                    lastRequests += request
                    Tasks.forResult(location.takeIf { ageMs <= request.maxUpdateAgeMillis })
                }
                else -> error("unexpected ${method.name}")
            }
        } as FusedLocationProviderClient
    }

    @Test
    fun aFreshPositionThatNeverComesStillGivesTheRecentLastOneInTime() = runTest {
        val source = FusedLocationSource(app, client(ageMs = 60_000))
        // The caller's own limit, in virtual time.
        val fix = withTimeoutOrNull(15_000) { source.current() }
        assertEquals(LatLon(48.2, 16.37), fix?.position)
    }

    @Test
    fun aLastPositionFromHoursAgoIsNoPosition() = runTest {
        val lastRequests = mutableListOf<LastLocationRequest>()
        val source = FusedLocationSource(app, client(ageMs = 3 * 3_600_000L, lastRequests))
        assertNull(withTimeoutOrNull(15_000) { source.current() })
        assertEquals(1, lastRequests.size)
        assertTrue(lastRequests.single().maxUpdateAgeMillis in 1..10 * 60_000L)
    }

    /** A client that answers getCurrentLocation with [answer] and records the requests; any last-location call fails the test. */
    private fun preciseClient(requests: MutableList<CurrentLocationRequest>, answer: Location?): FusedLocationProviderClient =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(FusedLocationProviderClient::class.java)) { _, method, args ->
            when (method.name) {
                "getCurrentLocation" -> {
                    requests += args[0] as CurrentLocationRequest
                    if (answer != null) Tasks.forResult(answer) else TaskCompletionSource<Location>().task
                }
                else -> error("unexpected ${method.name}")
            }
        } as FusedLocationProviderClient

    @Test
    fun aPreciseAskIsHighAccuracyWithAShortCacheAndItsOwnDuration() = runTest {
        val requests = mutableListOf<CurrentLocationRequest>()
        val source = FusedLocationSource(app, preciseClient(requests, location(48.3)))
        val fix = source.current(precise = true)
        assertEquals(LatLon(48.3, 16.37), fix?.position)
        val request = requests.single()
        assertEquals(com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY, request.priority)
        assertEquals(FusedLocationSource.PRECISE_TIMEOUT_MS, request.durationMillis)
        assertTrue(request.maxUpdateAgeMillis in 0..10_000L)
    }

    @Test
    fun aPreciseAskWithoutAFixIsNullAndNeverTheLastKnownPosition() = runTest {
        val requests = mutableListOf<CurrentLocationRequest>()
        val source = FusedLocationSource(app, preciseClient(requests, null))
        // The last-location call would fail the test ("unexpected"), so null means no fallback.
        assertNull(withTimeoutOrNull(FusedLocationSource.PRECISE_TIMEOUT_MS + 5_000) { source.current(precise = true) })
        assertEquals(1, requests.size)
    }

    private fun location(lat: Double, lon: Double = 16.37) = Location("mock").apply {
        latitude = lat
        longitude = lon
    }

    @Test
    fun aLocationWithoutARealPositionIsNoFix() {
        assertNull(location(Double.NaN).toFix())
        assertNull(location(48.2, Double.NaN).toFix())
        assertNull(location(Double.POSITIVE_INFINITY).toFix())
        assertNull(location(91.0).toFix())
        assertNull(location(48.2, -181.0).toFix())
        assertEquals(LatLon(48.2, 16.37), location(48.2).toFix()?.position)
        assertNotNull(location(90.0, 180.0).toFix())
    }

    @Test
    fun aBearingAndAccuracyArePassedOn() {
        // Location.setBearing and setAccuracy themselves refuse NaN and infinity, so only valid ones get here.
        val fix = location(48.2).apply {
            bearing = 90f
            accuracy = 5f
        }.toFix()
        assertEquals(90f, fix?.bearing)
        assertEquals(5f, fix?.accuracyMeters)
    }

    @Test
    fun anImpossibleLastPositionIsNoPositionAndNoCrash() = runTest {
        val source = FusedLocationSource(app, client(ageMs = 0, lastLatitude = Double.NaN))
        assertNull(withTimeoutOrNull(15_000) { source.current() })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun updatesSkipImpossibleFixesAndKeepGoing() = runTest {
        var callback: LocationCallback? = null
        val updatesClient = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(FusedLocationProviderClient::class.java)) { _, method, args ->
            when (method.name) {
                "requestLocationUpdates" -> {
                    callback = args[1] as LocationCallback
                    Tasks.forResult<Void>(null)
                }
                "removeLocationUpdates" -> Tasks.forResult<Void>(null)
                else -> error("unexpected ${method.name}")
            }
        } as FusedLocationProviderClient
        val got = mutableListOf<Fix>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            FusedLocationSource(app, updatesClient).updates(precise = true).collect { got += it }
        }
        // Must not throw in the callback, which runs on the main looper in the app.
        callback!!.onLocationResult(LocationResult.create(listOf(location(Double.NaN))))
        callback!!.onLocationResult(LocationResult.create(listOf(location(91.0))))
        callback!!.onLocationResult(LocationResult.create(listOf(location(48.2))))
        job.cancel()
        assertEquals(listOf(LatLon(48.2, 16.37)), got.map { it.position })
    }
}
