package app.brokoli5191.umweg

import android.content.Context
import android.os.SystemClock
import app.brokoli5191.umweg.core.data.cache.PoiDatabase
import app.brokoli5191.umweg.core.data.cache.PoiRepository
import app.brokoli5191.umweg.core.data.city.citySource
import app.brokoli5191.umweg.core.data.geocode.Geocoder
import app.brokoli5191.umweg.core.data.geocode.PhotonGeocoder
import app.brokoli5191.umweg.core.data.location.FusedLocationSource
import app.brokoli5191.umweg.core.data.location.LocationSource
import app.brokoli5191.umweg.core.data.net.RefererInterceptor
import app.brokoli5191.umweg.core.data.net.RetryAfterInterceptor
import app.brokoli5191.umweg.core.data.net.UserAgentInterceptor
import app.brokoli5191.umweg.core.data.net.userAgent
import app.brokoli5191.umweg.core.data.places.CityAssets
import app.brokoli5191.umweg.core.data.places.PlaceCatalog
import app.brokoli5191.umweg.core.data.places.Places
import app.brokoli5191.umweg.core.data.poi.OVERPASS_READ_TIMEOUT_SECONDS
import app.brokoli5191.umweg.core.data.poi.OverpassPoiSource
import app.brokoli5191.umweg.core.data.poi.OverpassTreeSource
import app.brokoli5191.umweg.core.data.poi.WikimediaPacer
import app.brokoli5191.umweg.core.data.poi.WikipediaDetails
import app.brokoli5191.umweg.core.data.poi.WikipediaPoiSource
import app.brokoli5191.umweg.core.data.route.ValhallaRouter
import app.brokoli5191.umweg.core.data.settings.DeviceSettings
import app.brokoli5191.umweg.core.data.settings.SettingsStore
import app.brokoli5191.umweg.core.data.visit.VisitDatabase
import app.brokoli5191.umweg.core.data.visit.VisitLog
import app.brokoli5191.umweg.core.data.visit.Visits
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.feature.navigate.NavigationHost
import app.brokoli5191.umweg.feature.navigate.NavigationSession
import app.brokoli5191.umweg.feature.navigate.createNotificationChannels
import app.brokoli5191.umweg.feature.settings.LicenseNotice
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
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

    /**
     * Shared by every network client, including MapLibre's tiles; Coil's pictures go through a
     * copy of it that runs at most two requests at a time (pictureLoader).
     */
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(UserAgentInterceptor(userAgent))
        // FOSSGIS asks for a Referer where an app can send one (docs/DATA_SOURCES.md).
        .addInterceptor(RefererInterceptor(BuildConfig.REPO_URL))
        // A host that answered 429 or 503 with Retry-After is left alone until then.
        .addInterceptor(RetryAfterInterceptor())
        .build()

    /** For the APIs: FOSSGIS allows at most two parallel connections per service. */
    private val apiClient: OkHttpClient = httpClient.newBuilder()
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = 2 })
        .build()

    /** Overpass answers only once a query is done, which can take longer than other APIs. */
    private val overpassClient: OkHttpClient = apiClient.newBuilder()
        .readTimeout(OVERPASS_READ_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
        .build()

    val appLanguage = AppLanguage(context)

    /** Appearance and categories; the per-app language and the launcher icon Android keeps. */
    val settings: SettingsStore = DeviceSettings.open(context)

    /** A language chosen renames the notification channels at once; a walk need not start first. */
    val appLocales = AppCompatLocales(
        onSelected = { (context.applicationContext as? NavigationHost)?.createNotificationChannels(context.applicationContext) },
    )

    val launcherIcons = AppIconSwitcher(context)

    val geocoder: Geocoder = PhotonGeocoder(apiClient, BuildConfig.PHOTON_BASE_URL)

    val router: Router = ValhallaRouter(apiClient, BuildConfig.VALHALLA_BASE_URL, language = appLanguage::current)

    val locationSource: LocationSource = FusedLocationSource(context)

    private val poiRepository = PoiRepository(PoiDatabase.open(context))

    /**
     * Wikimedia's robot policy counts a client's action API requests on all its sites together:
     * the place search and the detail sheet take turns through this one.
     */
    private val wikimedia = WikimediaPacer()

    private val wikipediaDetails = WikipediaDetails(
        client = apiClient,
        apiUrl = BuildConfig.WIKIPEDIA_API_URL,
        wikidataUrl = BuildConfig.WIKIDATA_API_URL,
        commonsUrl = BuildConfig.COMMONS_API_URL,
        pacer = wikimedia,
    )

    val places: PlaceCatalog = context.assets.let { assets ->
        Places(
            cities = { withContext(Dispatchers.IO) { CityAssets.load(assets) } },
            repository = poiRepository,
            global = listOf(
                OverpassPoiSource(overpassClient, BuildConfig.OVERPASS_BASE_URL),
                WikipediaPoiSource(apiClient, BuildConfig.WIKIPEDIA_API_URL, pacer = wikimedia),
            ),
            fallbackTrees = OverpassTreeSource(overpassClient, BuildConfig.OVERPASS_BASE_URL),
            citySource = { pack, spec -> citySource(pack, spec, apiClient) },
            complete = wikipediaDetails::complete,
        )
    }

    /** The places walked past lately; the planner prefers others. */
    val visits: VisitLog = Visits(VisitDatabase.open(context))

    /**
     * The walk in progress, for the whole process: the screens come and go, the foreground
     * service keeps it going. It runs on the main thread, as its state is all in one place.
     */
    val navigation = NavigationSession(
        locationSource = locationSource,
        router = router,
        visits = visits,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        elapsedMillis = SystemClock::elapsedRealtime,
    )

    /** Drops cached places nobody asked for in a long time; younger ones still serve offline. */
    suspend fun trimCache() = poiRepository.purge(olderThan = CACHE_KEPT)

    private val resources = context.resources

    /** The open-source licenses page, as the build collected it. */
    suspend fun openSourceNotices(): List<LicenseNotice> = OpenSourceNotices.read(resources)

    private companion object {
        val CACHE_KEPT = 60.days
    }
}
