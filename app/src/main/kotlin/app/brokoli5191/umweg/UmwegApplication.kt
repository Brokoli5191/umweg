package app.brokoli5191.umweg

import android.app.Application
import android.content.Context
import android.content.Intent
import app.brokoli5191.umweg.core.design.map.MapSetup
import app.brokoli5191.umweg.feature.navigate.NavigationHost
import app.brokoli5191.umweg.feature.navigate.NavigationSession
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class UmwegApplication : Application(), NavigationHost, SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    /** Work that outlives every screen, such as trimming the cache. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        MapSetup.init(this, container.httpClient)
        scope.launch { container.trimCache() }
    }

    override val navigation: NavigationSession get() = container.navigation

    /** The app as a notification opens it: back to the screen in front, or a new one. */
    override fun appIntent(context: Context, stopId: String?): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (stopId != null) putExtra(NavigationHost.EXTRA_STOP, stopId) }

    /** Pictures go through the app's client, with its User-Agent and Retry-After handling. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.httpClient })) }
            .crossfade(true)
            .build()
}
