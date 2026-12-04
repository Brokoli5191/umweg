package app.brokoli5191.umweg

import android.content.Context
import app.brokoli5191.umweg.core.data.geocode.Geocoder
import app.brokoli5191.umweg.core.data.geocode.PhotonGeocoder
import app.brokoli5191.umweg.core.data.location.FusedLocationSource
import app.brokoli5191.umweg.core.data.location.LocationSource
import app.brokoli5191.umweg.core.data.net.RefererInterceptor
import app.brokoli5191.umweg.core.data.net.UserAgentInterceptor
import app.brokoli5191.umweg.core.data.net.userAgent
import app.brokoli5191.umweg.core.data.route.ValhallaRouter
import app.brokoli5191.umweg.core.wander.route.Router
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import app.brokoli5191.umweg.core.design.R as DesignR

/** Manual dependency injection: one instance per process, owned by [UmwegApplication]. */
class AppContainer(context: Context) {
    val userAgent: String = userAgent(
        appName = context.getString(DesignR.string.app_name),
        version = BuildConfig.VERSION_NAME,
        repoUrl = BuildConfig.REPO_URL,
    )

    /** Shared by every network client, including MapLibre's tile requests. */
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(UserAgentInterceptor(userAgent))
        // FOSSGIS asks for a Referer where an app can send one (docs/DATA_SOURCES.md).
        .addInterceptor(RefererInterceptor(BuildConfig.REPO_URL))
        .build()

    /** For the APIs: FOSSGIS allows at most two parallel connections per service. */
    private val apiClient: OkHttpClient = httpClient.newBuilder()
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = 2 })
        .build()

    val appLanguage = AppLanguage(context)

    val geocoder: Geocoder = PhotonGeocoder(apiClient, BuildConfig.PHOTON_BASE_URL)

    val router: Router = ValhallaRouter(apiClient, BuildConfig.VALHALLA_BASE_URL, language = appLanguage::current)

    val locationSource: LocationSource = FusedLocationSource(context)
}
