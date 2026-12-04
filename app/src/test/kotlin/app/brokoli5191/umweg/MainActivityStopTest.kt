package app.brokoli5191.umweg

import android.app.Application
import android.content.Intent
import app.brokoli5191.umweg.feature.navigate.NavigationHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** MainActivity itself starts the real app (MapLibre's native library); its stop rule is a function. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MainActivityStopTest {
    private val tapped = Intent().putExtra(NavigationHost.EXTRA_STOP, "osm:node/1")

    @Test
    fun aTappedNotificationOpensItsStopWhileWalking() {
        assertEquals("osm:node/1", stopToOpen(tapped, walking = true))
        assertNull(stopToOpen(Intent(), walking = true))
    }

    @Test
    fun anOldNotificationOpensNothingWhenNoWalkIsOn() {
        assertNull(stopToOpen(tapped, walking = false))
    }
}
