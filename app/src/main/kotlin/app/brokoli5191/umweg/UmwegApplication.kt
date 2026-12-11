package app.brokoli5191.umweg

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Dispatcher
import okhttp3.OkHttpClient

class UmwegApplication : Application(), NavigationHost, SingletonImageLoader.Factory, AppearanceHost {
    lateinit var container: AppContainer
        private set

    /** Work that outlives every screen, such as trimming the cache. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val shownAppearance = MutableStateFlow(Appearance.Light)

    /** The stored appearance, settled before the first screen, then as the settings change it. */
    override val appearance: StateFlow<Appearance> = shownAppearance.asStateFlow()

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
     * Light, dark or grey as set: through AppCompat's night mode and the activities' themes
     * ([UmwegActivity]), so the screens, the window, the system bars and platform dialogs (the
     * map's attribution) agree. The setting is read before the first screen is made, which then
     * needs no second start (the file is tiny); a new install, or one that followed the system
     * before, settles on what the system shows now (SettingsStore.settleAppearance). Later
     * changes make the screens again.
     */
    private fun followAppearance() {
        val store = container.settings
        // The system's own configuration: AppCompat's night mode never reaches it.
        val systemNight = Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        shownAppearance.show(runBlocking { store.settleAppearance(systemDark = systemNight == Configuration.UI_MODE_NIGHT_YES) })
        scope.launch(Dispatchers.Main.immediate) {
            store.settings.map { it.appearance }.distinctUntilChanged().collect(shownAppearance::show)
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
     * Pictures go through the app's client, with its User-Agent and Retry-After handling, at most
     * two at a time ([pictureLoader]). Whether one fades in is up to the picture (WebPicture),
     * which asks the system's animation setting.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader = pictureLoader(context, container.httpClient)
}

/**
 * Loads the stops' pictures through a copy of [client] that runs at most two requests at a time,
 * whatever their host. Wikimedia's robot policy asks that of media downloads, counted for all its
 * sites together (docs/DATA_SOURCES.md), and every picture comes from Wikimedia as long as the
 * city packs and the curated places name none of their own. OkHttp alone would run five at a time
 * on a host and 64 in all.
 */
internal fun pictureLoader(context: PlatformContext, client: OkHttpClient): ImageLoader {
    val pictures = client.newBuilder().dispatcher(Dispatcher().apply { maxRequests = 2 }).build()
    return ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { pictures })) }
        .build()
}
