package app.brokoli5191.umweg.core.data.location

import android.Manifest
import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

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
}
