package app.brokoli5191.umweg

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.design.map.MapSetup
import app.brokoli5191.umweg.feature.navigate.NavigationHost
import app.brokoli5191.umweg.feature.navigate.NavigationSession
import app.brokoli5191.umweg.feature.navigate.createNotificationChannels
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class UmwegApplication : Application(), NavigationHost, SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    /** Work that outlives every screen, such as trimming the cache. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        MapSetup.init(this, container.httpClient)
        followAppearance()
        scope.launch { container.trimCache() }
    }

    // The system's language changed, or from Android 13 the app's: the channel names follow.
    // They are first made by MainActivity, once AppCompat has applied the stored app language.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        createNotificationChannels(this)
    }

    /**
     * Light or dark as set: through AppCompat's night mode, so the screens, the window, the
     * system bars and platform dialogs (the map's attribution) agree. The setting is read
     * before the first screen is made, which then needs no second start; the file is tiny.
     * Later changes recreate the screens.
     */
    private fun followAppearance() {
        val settings = container.settings.settings
        AppCompatDelegate.setDefaultNightMode(runBlocking { settings.first() }.appearance.nightMode)
        scope.launch(Dispatchers.Main.immediate) {
            settings.map { it.appearance }.distinctUntilChanged().collect { AppCompatDelegate.setDefaultNightMode(it.nightMode) }
        }
    }

    override val navigation: NavigationSession get() = container.navigation

    override fun localized(context: Context): Context = context.inAppLocales()

    /** The app as a notification opens it: back to the screen in front, or a new one. */
    override fun appIntent(context: Context, stopId: String?): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (stopId != null) putExtra(NavigationHost.EXTRA_STOP, stopId) }

    /**
     * Pictures go through the app's client, with its User-Agent and Retry-After handling. Whether
     * one fades in is up to the picture (WebPicture), which asks the system's animation setting.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.httpClient })) }
            .build()
}

private val Appearance.nightMode: Int
    get() = when (this) {
        Appearance.System -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        Appearance.Light -> AppCompatDelegate.MODE_NIGHT_NO
        Appearance.Dark -> AppCompatDelegate.MODE_NIGHT_YES
    }
