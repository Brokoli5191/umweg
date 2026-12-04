package app.brokoli5191.umweg

import android.app.Application
import app.brokoli5191.umweg.core.design.map.MapSetup
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class UmwegApplication : Application(), SingletonImageLoader.Factory {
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

    /** Pictures go through the app's client, with its User-Agent and Retry-After handling. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.httpClient })) }
            .crossfade(true)
            .build()
}
