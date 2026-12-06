package app.brokoli5191.umweg

import android.app.Application
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Looper
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.settings.Appearance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboSplashScreen

/**
 * UmwegActivity in each appearance and through each change of it, shown as the app shows a
 * setting: its window's ground from the first frame on, its system bar icons, the splash theme it
 * leaves for the next start, and that a change makes it again once, at once or as it comes back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = UmwegActivityTest.App::class, sdk = [34])
class UmwegActivityTest {
    /** The application's part in it, without the rest of UmwegApplication. */
    class App : Application(), AppearanceHost {
        val shown = MutableStateFlow(Appearance.Light)
        override val appearance: StateFlow<Appearance> get() = shown
    }

    class Screen : UmwegActivity() {
        val madeIn: Appearance get() = appearance

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            made += 1
        }

        companion object {
            /** How many screens were made since it was last set to 0. */
            var made = 0
        }
    }

    private val app: App get() = ApplicationProvider.getApplicationContext()

    @After
    fun followTheSystemAgain() = AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

    @Test
    fun everyAppearanceHasItsGroundFromTheFirstFrameAndLeavesItsSplashTheme() {
        for (appearance in Appearance.entries) {
            show(appearance)
            val controller = Robolectric.buildActivity(Screen::class.java).setup()
            val screen = controller.get()
            assertEquals(appearance, screen.madeIn)
            assertEquals("$appearance window", appearance.palette.colors.paper.toArgb(), screen.ground())
            val darkIcons = WindowCompat.getInsetsController(screen.window, screen.window.decorView).isAppearanceLightStatusBars
            assertEquals("$appearance system bar icons dark", appearance == Appearance.Light, darkIcons)
            assertEquals("$appearance splash theme", appearance.splashTheme, (screen.splashScreen as RoboSplashScreen).splashScreenTheme)
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun everyChangeMakesTheScreenAgainOnceInTheNewAppearance() {
        for (from in Appearance.entries) {
            for (to in Appearance.entries.filter { it != from }) {
                show(from)
                Screen.made = 0
                val controller = Robolectric.buildActivity(Screen::class.java).setup()
                val before = controller.get()
                show(to)
                shadowOf(Looper.getMainLooper()).idle()
                val after = controller.get()
                assertNotSame("$from to $to: made again", before, after)
                assertEquals("$from to $to: made again once", 2, Screen.made)
                assertEquals(to, after.madeIn)
                assertEquals("$from to $to window", to.palette.colors.paper.toArgb(), after.ground())
                controller.pause().stop().destroy()
            }
        }
    }

    @Test
    fun aScreenInTheBackgroundGoesFromDarkToGreyAsItComesBack() {
        show(Appearance.Dark)
        Screen.made = 0
        val controller = Robolectric.buildActivity(Screen::class.java).setup().pause().stop()
        show(Appearance.Grey)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("not made again while stopped", 1, Screen.made)

        controller.restart().resume()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, Screen.made)
        assertEquals(Appearance.Grey, controller.get().madeIn)
        assertEquals(Appearance.Grey.palette.colors.paper.toArgb(), controller.get().ground())
        controller.pause().stop().destroy()
    }

    /**
     * Shows [appearance] as the app does. On a device AppCompat puts its night mode into an
     * activity's context before onCreate, so the window, which UmwegActivity makes before
     * super.onCreate, has it. Under Robolectric AppCompat does so only in onCreate
     * (AppCompatDelegateImpl.sCanReturnDifferentContext is false when Build.FINGERPRINT is
     * "robolectric"); the qualifier gives the window the night mode it has on a device.
     */
    private fun show(appearance: Appearance) {
        RuntimeEnvironment.setQualifiers(if (appearance.nightMode == AppCompatDelegate.MODE_NIGHT_YES) "+night" else "+notnight")
        app.shown.show(appearance)
    }

    private fun Screen.ground(): Int = (window.decorView.background as ColorDrawable).color
}
