package app.brokoli5191.umweg

import android.app.Application
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.annotation.AttrRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.settings.Appearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What Compose does not draw takes the appearance from the activity's theme and AppCompat's night
 * mode (UmwegActivity): the window background, which shows until Compose has drawn, platform
 * dialogs, and the splash screen from Android 12 on. Each must be in the appearance's palette.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AppearanceThemeTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun everyAppearanceHasItsPaletteInTheWindowAndInPlatformDialogs() {
        for (appearance in Appearance.entries) {
            inNightMode(appearance.nightMode == AppCompatDelegate.MODE_NIGHT_YES)
            val colors = appearance.palette.colors
            val window = ContextThemeWrapper(app, appearance.theme)
            assertEquals("$appearance window", colors.paper.toArgb(), window.color(android.R.attr.windowBackground))
            val dialog = ContextThemeWrapper(app, window.reference(android.R.attr.alertDialogTheme))
            assertEquals("$appearance dialog", colors.paperRaised.toArgb(), dialog.color(android.R.attr.colorBackground))
            assertEquals("$appearance dialog text", colors.ink.toArgb(), dialog.color(android.R.attr.textColorPrimary))
            assertEquals("$appearance dialog muted text", colors.inkMuted.toArgb(), dialog.color(android.R.attr.textColorSecondary))
            assertEquals("$appearance dialog buttons", colors.pen.toArgb(), dialog.color(android.R.attr.colorAccent))
        }
    }

    @Test
    fun theSplashScreenHasTheAppearancesPaperInEitherNightModeOfTheSystem() {
        // The system resolves the splash theme in its own night mode, which AppCompat never sets.
        for (systemNight in listOf(false, true)) {
            inNightMode(systemNight)
            for (appearance in Appearance.entries) {
                val splash = ContextThemeWrapper(app, appearance.splashTheme)
                val expected = appearance.palette.colors.paper.toArgb()
                assertEquals("$appearance, system night $systemNight", expected, splash.color(android.R.attr.windowBackground))
            }
        }
    }

    @Test
    fun bothDarkGroundsRunInNightModeForLightSystemBarIcons() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, Appearance.Light.nightMode)
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, Appearance.Dark.nightMode)
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, Appearance.Grey.nightMode)
    }

    @Test
    fun anActivityMakesItselfAgainOnlyBetweenDarkAndGrey() {
        // Every other change switches the night mode, and AppCompat makes the activity again;
        // making it a second time would only flicker.
        val changes = Appearance.entries.flatMap { made -> Appearance.entries.map { now -> made to now } }
        val itself = changes.filter { (made, now) -> needsRecreating(made, now) }.toSet()
        assertEquals(setOf(Appearance.Dark to Appearance.Grey, Appearance.Grey to Appearance.Dark), itself)
    }

    @Test
    fun everyAppearanceDrawsInThePaletteOfItsName() {
        for (appearance in Appearance.entries) assertEquals(appearance.name, appearance.palette.name)
    }

    private fun inNightMode(night: Boolean) = RuntimeEnvironment.setQualifiers(if (night) "+night" else "+notnight")

    private fun ContextThemeWrapper.color(@AttrRes attr: Int): Int {
        val value = TypedValue()
        assertTrue("resolves", theme.resolveAttribute(attr, value, true))
        assertTrue("a plain color", value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT)
        return value.data
    }

    /** A style the attribute names, resolved as the platform's AlertDialog does. */
    private fun ContextThemeWrapper.reference(@AttrRes attr: Int): Int {
        val value = TypedValue()
        assertTrue("resolves", theme.resolveAttribute(attr, value, true))
        return value.resourceId
    }
}
