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
    fun aTappedNotificationOpensItsStopWhileWalkingOrArrived() {
        assertEquals("osm:node/1", stopToOpen(tapped, active = true))
        assertNull(stopToOpen(Intent(), active = true))
    }

    @Test
    fun anOldNotificationOpensNothingWhenNoWalkIsOn() {
        assertNull(stopToOpen(tapped, active = false))
    }

    @Test
    fun anIntentRedeliveredFromRecentsOpensNothing() {
        val old = Intent(tapped).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(stopToOpen(old, active = true))
    }
}
