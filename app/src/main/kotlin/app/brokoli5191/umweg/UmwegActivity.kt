package app.brokoli5191.umweg

import android.os.Build
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.design.theme.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * An activity in the appearance set in the settings. Compose draws in the palette of
 * [appearance]; what Compose does not draw takes the appearance from here:
 *
 * - The night mode, through AppCompat ([UmwegApplication]): off for light, on for dark and grey,
 *   so both dark grounds get light system bar icons and the night resources.
 * - The theme, set before the window is made ([onCreate]): the window background, which shows
 *   until Compose has drawn, and platform dialogs such as the map's attribution list. Light and
 *   dark share Theme.Umweg, whose colors values-night switches. Grey cannot be told from dark by
 *   resource qualifiers (both are night mode), so it has Theme.Umweg.Grey. AppCompat makes the
 *   activity again when the night mode changes; between dark and grey it does not, so the
 *   activity makes itself again, keeping its state and view models as with any recreation. A
 *   walk goes on meanwhile: it lives in its service and the app's NavigationSession.
 * - The splash screen, which the system draws before the app runs:
 *   - Android 9 to 11 (API 28 to 30): the starting window has the window background of the
 *     manifest theme (Theme.Umweg) in the system's night mode; the app cannot change it. On a
 *     light system, dark and grey start on light paper for a moment; on a dark system, light
 *     starts on night paper, and grey on night paper rather than black. (AOSP
 *     android-11.0.0_r1, PhoneWindowManager.addSplashScreen.)
 *   - Android 12 and 12L (API 31, 32): the splash screen uses the theme the app persisted with
 *     SplashScreen.setSplashScreenTheme (added in API 31), else the manifest theme, resolved in
 *     the activity's configuration, whose night mode is the system's: AppCompat does not tell
 *     the system (UiModeManager.setApplicationNightMode would, at the price of the system
 *     restarting the activity on top of AppCompat). Its background is
 *     windowSplashScreenBackground, else the color of windowBackground. So every start persists
 *     the appearance's Theme.Umweg.Starting.*, whose colors have no night variant, and from the
 *     next start on the splash screen has the appearance's ground whatever the system shows.
 *     The first start after installing has the manifest theme's, as on Android 11. The theme
 *     is persisted once the activity has started: Android 12's first release registers an
 *     activity only after its onCreate, and setSplashScreenTheme looks it up, so a call from
 *     onCreate would be dropped there. (AOSP android-12.0.0_r1 and android-12.1.0_r1:
 *     SplashScreen.SplashScreenImpl.setSplashScreenTheme, ActivityThread.performLaunchActivity,
 *     ActivityRecord.getSplashscreenTheme, Task.getStartingWindowInfo,
 *     StartingSurfaceDrawer.addSplashScreenStartingWindow,
 *     SplashscreenContentDrawer.getWindowAttrs.)
 *   - Android 13 and later (API 33 and up): the same. Launches that show the splash screen
 *     without the icon (SplashScreen.SPLASH_SCREEN_STYLE_SOLID_COLOR, API 33) take the same
 *     background. (AOSP android-13.0.0_r1 and main, the same classes.)
 */
abstract class UmwegActivity : AppCompatActivity() {
    /** The appearance this activity was made in. */
    protected lateinit var appearance: Appearance
        private set

    private var splashThemePersisted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val host = application as AppearanceHost
        appearance = host.appearance.value
        // Before enableEdgeToEdge and super.onCreate, which make the window: it takes its
        // background from the theme of that moment.
        setTheme(appearance.theme)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            // While started; an activity in the background catches up as it comes back.
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                host.appearance.collect { if (needsRecreating(made = appearance, now = it)) recreate() }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Not in onCreate, where Android 12's first release would drop it (see above). Once per
        // activity: a new appearance makes a new one.
        if (!splashThemePersisted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setSplashScreenTheme(appearance.splashTheme)
            splashThemePersisted = true
        }
    }
}

/** What an [UmwegActivity] needs from the application: [UmwegApplication]. */
interface AppearanceHost {
    /** The appearance screens are made in; set with [show]. */
    val appearance: StateFlow<Appearance>
}

/**
 * Shows [appearance] from now on: first as the value activities read as they are made again,
 * then as AppCompat's night mode, which makes them again where it changes; where it does not,
 * between dark and grey, they make themselves again ([UmwegActivity]).
 */
internal fun MutableStateFlow<Appearance>.show(appearance: Appearance) {
    value = appearance
    AppCompatDelegate.setDefaultNightMode(appearance.nightMode)
}

/**
 * Whether an activity [made] in one appearance must make itself again to show the one set [now]:
 * when only the theme differs. A change of night mode makes AppCompat recreate it already.
 */
internal fun needsRecreating(made: Appearance, now: Appearance): Boolean = made != now && made.nightMode == now.nightMode

/** AppCompat's night mode for the appearance: on for both dark grounds. */
internal val Appearance.nightMode: Int
    get() = when (this) {
        Appearance.Light -> AppCompatDelegate.MODE_NIGHT_NO
        Appearance.Dark, Appearance.Grey -> AppCompatDelegate.MODE_NIGHT_YES
    }

/** The activity theme: the window background and platform dialogs. */
@get:StyleRes
internal val Appearance.theme: Int
    get() = when (this) {
        Appearance.Light, Appearance.Dark -> R.style.Theme_Umweg
        Appearance.Grey -> R.style.Theme_Umweg_Grey
    }

/** The splash screen's theme from Android 12 on; see [UmwegActivity]. */
@get:StyleRes
internal val Appearance.splashTheme: Int
    get() = when (this) {
        Appearance.Light -> R.style.Theme_Umweg_Starting_Light
        Appearance.Dark -> R.style.Theme_Umweg_Starting_Dark
        Appearance.Grey -> R.style.Theme_Umweg_Starting_Grey
    }

/** The palette Compose draws in. */
internal val Appearance.palette: Palette
    get() = when (this) {
        Appearance.Light -> Palette.Light
        Appearance.Dark -> Palette.Dark
        Appearance.Grey -> Palette.Grey
    }
