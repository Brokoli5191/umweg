package app.brokoli5191.umweg.hero

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.AppContainer
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.data.location.LocationSource
import app.brokoli5191.umweg.core.design.BuildConfig as DesignBuildConfig
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.glyph.GlyphDefaults
import app.brokoli5191.umweg.core.design.map.LocalMapStandIn
import app.brokoli5191.umweg.core.design.stop.glyph
import app.brokoli5191.umweg.core.design.theme.DarkUmwegColors
import app.brokoli5191.umweg.core.design.theme.LightUmwegColors
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.feature.plan.LocationAccess
import app.brokoli5191.umweg.feature.plan.PlanActions
import app.brokoli5191.umweg.feature.plan.PlanField
import app.brokoli5191.umweg.feature.plan.PlanScreen
import app.brokoli5191.umweg.feature.plan.PlanUiState
import app.brokoli5191.umweg.feature.plan.PlanViewModel
import app.brokoli5191.umweg.feature.plan.RouteState
import app.brokoli5191.umweg.repoRoot
import java.io.File
import java.time.Duration
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screenshot at the top of the README: the plan screen with a real walk, the one
 * tools/hero/walk.json describes. The app's own view model plans it against the live services.
 * MapLibre Native does not run on the JVM, so MapLibre GL JS renders the map under it from the
 * app's style (tools/hero/render_map.js); the screen over the map is the app's PlanScreen.
 *
 * Runs only when asked for, as it needs the network, Node and Playwright (tools/hero/README.md):
 *
 *     ./gradlew :app:testDebugUnitTest --tests '*HeroScreenshot*' -Pumweg.hero=docs/images/hero.png
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w411dp-h914dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HeroScreenshot {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun planScreen() {
        val target = System.getProperty("umweg.hero")
        assumeTrue("Runs with -Pumweg.hero=<png>", target != null)
        val walk = HeroWalk.read(repoRoot.resolve("tools/hero/walk.json"))
        // The UI, the units and the place texts in the walk's language and region.
        RuntimeEnvironment.setQualifiers("+${walk.qualifier}")
        val state = plan(walk)

        // The map is framed like the app frames a new route: inside the room the controls leave.
        var padding = PaddingValues()
        render(state, walk.dark) { measured ->
            SideEffect { padding = measured }
            Box(Modifier.fillMaxSize())
        }
        val map = File.createTempFile("hero-map", ".png")
        val spec = File.createTempFile("hero-map", ".json")
        spec.writeText(mapSpec(state, walk, padding).toString())
        val node = ProcessBuilder("node", repoRoot.resolve("tools/hero/render_map.js").path, spec.path, map.path).inheritIO().start()
        check(node.waitFor() == 0) { "tools/hero/render_map.js failed" }

        val picture = BitmapFactory.decodeFile(map.path).asImageBitmap()
        val shot = render(state, walk.dark) {
            Image(picture, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
        val out = repoRoot.resolve(target!!)
        out.parentFile?.mkdirs()
        out.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Plans the walk with the app's view model and services, starting at a fixed position. */
    private fun plan(walk: HeroWalk): PlanUiState {
        val fix = Fix(walk.start, bearing = null, accuracyMeters = 5f)
        val language = walk.locale.language
        val container = AppContainer(app)
        val viewModel = PlanViewModel(
            geocoder = container.geocoder,
            router = container.router,
            locationSource = FixedLocation(fix),
            places = container.places,
            visits = container.visits,
            hiddenCategories = flowOf(emptySet()),
            language = { language },
        )
        var latest = viewModel.state.value
        viewModel.viewModelScope.launch { viewModel.state.collect { latest = it } }
        val destination: Place = runBlocking { container.geocoder.search(walk.destination, near = walk.start, language = language) }.first()
        viewModel.onLocationAccessChecked(LocationAccess.Granted)
        viewModel.onDetourChange(walk.detourStop)
        viewModel.onEditingChange(PlanField.Destination)
        viewModel.onPlacePicked(destination)
        val timeout = Duration.ofMinutes(5)
        return awaitMain(timeout, { "No walk with stops within $timeout: route ${latest.route::class.simpleName}, ${latest.stops.size} stops" }) {
            latest.takeIf { it.route is RouteState.Ready && !it.replanning && it.stops.isNotEmpty() }
        }
    }

    /** What render_map.js needs: the style, the screen, the camera's padding and the overlay. */
    private fun mapSpec(state: PlanUiState, walk: HeroWalk, measured: PaddingValues): JsonObject {
        val screen = app.resources.configuration
        val colors = if (walk.dark) DarkUmwegColors else LightUmwegColors
        val route = (state.route as RouteState.Ready).route.path
        val top = measured.calculateTopPadding().value
        val bottom = measured.calculateBottomPadding().value
        val left = measured.calculateLeftPadding(LayoutDirection.Ltr).value
        val right = measured.calculateRightPadding(LayoutDirection.Ltr).value
        // UmwegMapState.insets: padding that would leave the map less than a quarter is scaled down.
        val vertical = fit(top + bottom + 2 * CAMERA_MARGIN, screen.screenHeightDp.toFloat())
        val horizontal = fit(left + right + 2 * CAMERA_MARGIN, screen.screenWidthDp.toFloat())
        return buildJsonObject {
            put("style", repoRoot.resolve("app/src/main/assets/styles/${if (walk.dark) "night" else "paper"}.json").path)
            put("tilesBaseUrl", DesignBuildConfig.TILES_BASE_URL)
            put("language", walk.locale.language)
            put("width", screen.screenWidthDp)
            put("height", screen.screenHeightDp)
            put("pixelRatio", app.resources.displayMetrics.density)
            putJsonObject("padding") {
                put("top", top * vertical + CAMERA_MARGIN)
                put("bottom", bottom * vertical + CAMERA_MARGIN)
                put("left", left * horizontal + CAMERA_MARGIN)
                put("right", right * horizontal + CAMERA_MARGIN)
            }
            putJsonObject("colors") {
                put("pen", colors.pen.hex())
                put("penDim", colors.penDim.hex())
                put("paper", colors.paper.hex())
            }
            put("glyphs", repoRoot.resolve("design/glyphs").path)
            put("markerSize", GlyphDefaults.MapMarkerSize.value)
            put("markerRim", MARKER_RIM)
            putJsonArray("route") { route.forEach { point(it) } }
            putJsonArray("baseline") { state.baseline.forEach { point(it) } }
            state.start?.let { putJsonArray("start") { lonLat(it.position) } }
            state.destination?.let { putJsonArray("destination") { lonLat(it.position) } }
            state.position?.let { fix ->
                putJsonObject("position") {
                    putJsonArray("point") { lonLat(fix.position) }
                    // Standing still, a fix has no bearing; the arrow points the way the walk sets off.
                    put("bearing", fix.bearing ?: initialBearing(route))
                }
            }
            putJsonArray("stops") {
                for (stop in state.stops) {
                    addJsonObject {
                        put("glyph", stop.category.glyph.svgName())
                        putJsonArray("point") { lonLat(stop.position) }
                    }
                }
            }
        }
    }

    /** Draws [state] on the plan screen over [map], in a phone's window, and returns the pixels. */
    private fun render(state: PlanUiState, dark: Boolean, map: @Composable (PaddingValues) -> Unit): Bitmap {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        activity.enableEdgeToEdge()
        activity.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalMapStandIn provides map) {
                UmwegTheme(if (dark) Palette.Dark else Palette.Light) { PlanScreen(state, NoActions, onStart = {}, onSettings = {}) }
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        // A phone's status bar and gesture bar, empty: the screen keeps clear of them.
        val density = app.resources.displayMetrics.density
        val bars = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (STATUS_BAR * density).toInt(), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (GESTURE_BAR * density).toInt()))
            .build()
        ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, bars)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        val shot = capture(activity)
        controller.pause().stop().destroy()
        return shot
    }

    private fun capture(activity: Activity): Bitmap {
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /** Runs the main looper, at about the pace of the clock, until [value] has one. */
    private fun <T : Any> awaitMain(timeout: Duration, failure: () -> String, value: () -> T?): T {
        val looper = shadowOf(Looper.getMainLooper())
        val step = Duration.ofMillis(50)
        val deadline = System.nanoTime() + timeout.toNanos()
        while (true) {
            looper.idleFor(step)
            value()?.let { return it }
            check(System.nanoTime() < deadline, failure)
            Thread.sleep(step.toMillis())
        }
    }

    private fun fit(used: Float, size: Float): Float = if (used <= size * (1 - MIN_VISIBLE_FRACTION) || used == 0f) 1f else size * (1 - MIN_VISIBLE_FRACTION) / used

    /** design/glyphs/<name>.svg, which the glyph's drawable is made from. */
    private fun Glyph.svgName(): String = app.resources.getResourceEntryName(drawable).removePrefix("glyph_")

    /** Degrees clockwise from north, from the start of [path] to its first point some way along. */
    private fun initialBearing(path: List<LatLon>): Double {
        val from = path.first()
        val to = path.firstOrNull { distanceMeters(from, it) >= 30.0 } ?: path.last()
        val north = to.lat - from.lat
        val east = (to.lon - from.lon) * cos(Math.toRadians(from.lat))
        return (Math.toDegrees(atan2(east, north)) + 360.0) % 360.0
    }

    private fun distanceMeters(a: LatLon, b: LatLon): Double {
        val north = (b.lat - a.lat) * METERS_PER_DEGREE
        val east = (b.lon - a.lon) * METERS_PER_DEGREE * cos(Math.toRadians(a.lat))
        return hypot(north, east)
    }

    private fun JsonArrayBuilder.lonLat(point: LatLon) {
        add(point.lon)
        add(point.lat)
    }

    private fun JsonArrayBuilder.point(point: LatLon) = addJsonArray { lonLat(point) }

    private fun Color.hex(): String = "#%06X".format(toArgb() and 0xFFFFFF)

    private class FixedLocation(private val fix: Fix) : LocationSource {
        override suspend fun current(precise: Boolean): Fix = fix

        override fun updates(precise: Boolean): Flow<Fix> = flowOf(fix)
    }

    private object NoActions : PlanActions {
        override fun onQueryChange(field: PlanField, text: String) = Unit
        override fun onEditingChange(field: PlanField?) = Unit
        override fun onPlacePicked(place: Place) = Unit
        override fun onSubmit(field: PlanField) = Unit
        override fun onShowStartField() = Unit
        override fun onClearField(field: PlanField) = Unit
        override fun onNewPlan() = Unit
        override fun onDetourChange(stop: Int) = Unit
        override fun onRetry() = Unit
        override fun onMapMoved(center: LatLon, zoom: Double) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    /** tools/hero/walk.json. */
    private class HeroWalk(
        val start: LatLon,
        val destination: String,
        val locale: Locale,
        val detourStop: Int,
        val dark: Boolean,
    ) {
        /** The resource qualifier of [locale]: en-AT is en-rAT. */
        val qualifier: String get() = locale.language + locale.country.takeIf { it.isNotEmpty() }?.let { "-r$it" }.orEmpty()

        companion object {
            fun read(file: File): HeroWalk {
                val json = Json.parseToJsonElement(file.readText()).jsonObject
                val start = json.getValue("start").jsonObject
                return HeroWalk(
                    start = LatLon(start.getValue("lat").jsonPrimitive.double, start.getValue("lon").jsonPrimitive.double),
                    destination = json.getValue("destination").jsonPrimitive.content,
                    locale = Locale.forLanguageTag(json.getValue("locale").jsonPrimitive.content),
                    detourStop = json.getValue("detourStop").jsonPrimitive.int,
                    dark = json.getValue("dark").jsonPrimitive.boolean,
                )
            }
        }
    }

    private companion object {
        /** dp; UmwegMap's CameraMargin, and UmwegMapState's floor for the map's share. */
        const val CAMERA_MARGIN = 40f
        const val MIN_VISIBLE_FRACTION = 0.25f

        /** dp; OverlayLayers' MARKER_RIM. */
        const val MARKER_RIM = 1.5f

        const val METERS_PER_DEGREE = 111_320.0

        /** dp. */
        const val STATUS_BAR = 24f
        const val GESTURE_BAR = 16f
    }
}
