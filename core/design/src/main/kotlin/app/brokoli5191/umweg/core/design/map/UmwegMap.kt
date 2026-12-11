package app.brokoli5191.umweg.core.design.map

import android.graphics.RectF
import android.view.Gravity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.brokoli5191.umweg.core.design.BuildConfig
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.glyph.GlyphDefaults
import app.brokoli5191.umweg.core.design.text.uiLanguageCode
import app.brokoli5191.umweg.core.design.theme.SystemSans
import app.brokoli5191.umweg.core.design.theme.UmwegColors
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.design.theme.startAlign
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * The full-screen basemap: MapLibre with the paper or night style, following the theme live
 * while keeping the camera, labels in the app language, and the attribution above
 * [contentPadding]: its text over the first maps of each start of the app until they have been
 * seen for five seconds or are first touched (see [AttributionFold]), its "i" always. Draws
 * [overlay] as map layers; [state] moves the camera.
 *
 * Screen readers reach the map after the controls laid over it, and open its stops through
 * actions on it, one per stop. Its motion follows the system's animation scale: Compose's
 * animations do by themselves, the camera checks it (see [UmwegMapState]), and with animations
 * off the plan's route and its glyphs are there at once (see PenDrawIn).
 *
 * @param contentPadding the parts of the map covered by other UI. Camera moves keep their
 *   target out from under them, and the attribution sits above the bottom part and after the
 *   start part. It is at most 1.3 times larger than the default text, whatever the font scale.
 * @param onStopClick a stop of [overlay] was tapped, or opened by a screen reader; gets its id.
 * @param attributionTarget where the attribution's "i" goes, for a screen that places it among the
 *   controls it lays over the map: its touch target, [AttributionTargetSize] square with the 21 dp
 *   icon in its middle, sits in the map's bottom end corner inset by the end and the bottom of
 *   these paddings (their start and top are not used). Where its icon's top is lower than the
 *   attribution text's bottom, the text goes on to the end inset; else it ends before the icon.
 *   Null: at the bottom end, with its icon 8 dp inside the system bars and above [contentPadding];
 *   its target then reaches up to 13.5 dp further out than the icon, but not past the screen's
 *   edge.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UmwegMap(
    modifier: Modifier = Modifier,
    state: UmwegMapState = rememberUmwegMapState(),
    overlay: MapOverlay = MapOverlay(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onStopClick: (String) -> Unit = {},
    attributionTarget: PaddingValues? = null,
) {
    val colors = UmwegTheme.colors
    val description = stringResource(R.string.map_content_description)
    // The bars and the cutout, not the keyboard: with a search field focused the attribution
    // must stay at the bottom of the screen, not ride up into the middle of it.
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    val attributionBottom = max(insets.calculateBottomPadding(), contentPadding.calculateBottomPadding())
    // The "i" button's target, by its margins from the end and the bottom: where the screen puts it, else with the icon a
    // gap inside the bars at the end and above what covers the map at the bottom.
    val (attributionTargetEnd, attributionTargetBottom) = AttributionTarget.margins(
        attributionTarget,
        layoutDirection,
        endMargin = insets.calculateEndPadding(layoutDirection) + AttributionGap,
        bottomMargin = attributionBottom + AttributionGap,
    )
    // The text wraps before the "i" button at the other end where that is beside it, however large
    // the font: it keeps clear of the icon itself, not of the empty part of its 48 dp target. Below
    // the text's bottom, the button is not in its way, and the text goes on as far as it starts.
    // At the start it keeps clear of what the screen lays over the map there (the walk's rail,
    // which itself sits inside the insets).
    val attributionTextBottom = attributionBottom + 10.dp
    val iconBesideText = AttributionTarget.iconTopOfTarget(attributionTargetBottom) > attributionTextBottom
    val attributionPadding = PaddingValues(
        start = insets.calculateStartPadding(layoutDirection) + contentPadding.calculateStartPadding(layoutDirection) + 12.dp,
        end = if (iconBesideText) {
            AttributionTarget.iconInnerEdgeOfTarget(attributionTargetEnd) + AttributionGap
        } else {
            insets.calculateEndPadding(layoutDirection) + contentPadding.calculateEndPadding(layoutDirection) + 12.dp
        },
        bottom = attributionTextBottom,
    )
    val context = LocalContext.current
    if (LocalInspectionMode.current) {
        val standIn = LocalMapStandIn.current
        if (standIn == null) {
            MapPlaceholder(colors, overlay, contentPadding, modifier.semantics { contentDescription = description })
        } else {
            val style = remember(colors.palette) { MapStyles.load(context.assets, colors.palette, BuildConfig.TILES_BASE_URL) }
            Box(modifier.semantics { contentDescription = description }) {
                standIn(contentPadding)
                // Always shown here, without folding away, so its look stays reviewable in the
                // previews and the screenshot gallery.
                MapAttribution(style.attribution, Modifier.align(Alignment.BottomStart).padding(attributionPadding))
            }
        }
        return
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // The language the UI is actually shown in, not the system's: a system language without
    // a translation falls back to English, and so do the labels.
    val language = uiLanguageCode()
    val currentLanguage by rememberUpdatedState(language)
    val currentColors by rememberUpdatedState(colors)
    val style = remember(colors.palette) {
        MapStyles.load(context.assets, colors.palette, BuildConfig.TILES_BASE_URL)
    }
    val mapView = remember {
        val options = MapLibreMapOptions.createFromAttributes(context)
            .foregroundLoadColor(colors.paper.toArgb())
            .logoEnabled(false)
        UmwegMapView(context, options).also { it.onCreate(null) }
    }
    DisposableEffect(lifecycle, mapView) {
        val bridge = MapViewLifecycle(mapView)
        lifecycle.addObserver(bridge)
        onDispose {
            lifecycle.removeObserver(bridge)
            bridge.moveTo(Lifecycle.State.DESTROYED)
        }
    }
    val density = LocalDensity.current
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    LaunchedEffect(mapView, state) {
        val ready = mapView.awaitMap()
        state.attach(ready, mapView, marginPx = with(density) { CameraMargin.roundToPx() }, stillPx = with(density) { CameraStill.toPx() })
        map = ready
    }
    DisposableEffect(state) {
        onDispose { state.detach() }
    }
    SideEffect {
        with(density) {
            state.setPadding(
                contentPadding.calculateLeftPadding(layoutDirection).roundToPx(),
                contentPadding.calculateTopPadding().roundToPx(),
                contentPadding.calculateRightPadding(layoutDirection).roundToPx(),
                contentPadding.calculateBottomPadding().roundToPx(),
            )
        }
    }

    // A new style keeps the camera: the camera belongs to the map, and our styles carry none.
    // The overlay's sources and layers go with the old style and are added to the new one.
    var layers by remember { mutableStateOf<OverlayLayers?>(null) }
    LaunchedEffect(map, style) {
        val m = map ?: return@LaunchedEffect
        layers = null
        m.setStyle(Style.Builder().fromJson(style.json)) { loaded ->
            loaded.applyLabelLanguage(currentLanguage)
            layers = OverlayLayers.install(context, loaded, currentColors)
        }
    }
    LaunchedEffect(map, language) {
        map?.style?.takeIf { it.isFullyLoaded }?.applyLabelLanguage(language)
    }

    LaunchedEffect(layers, overlay.start, overlay.destination, overlay.position) {
        layers?.setMarkers(overlay)
    }
    val revision = overlay.routeRevision
    if (revision == null) WalkRoute(layers, overlay, state) else PlanRoute(layers, overlay, revision, state)
    // The attribution text counts its five seconds while it can be seen: the map drawn and
    // resumed, its window focused (no sheet or dialog over it), the keyboard closed (the text
    // stays at the bottom of the screen, under an open keyboard).
    val fold = AttributionFold.process
    val visible = layers != null && LocalWindowInfo.current.isWindowFocused && !WindowInsets.isImeVisible
    LaunchedEffect(lifecycle, visible) {
        if (!visible || fold.folded) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            fold.resume()
            try {
                while (!fold.folded) {
                    delay(fold.remainingMillis().coerceAtLeast(1L))
                    fold.check()
                }
            } finally {
                fold.pause()
            }
        }
    }
    val currentOnStopClick by rememberUpdatedState(onStopClick)
    // androidx.core has 32 resource ids for custom actions, and the other places of a walk can be
    // hundreds: the first stops in the list, the route's, get one (see MapAccessibility).
    val resources = LocalResources.current
    val stopActions = MapAccessibility.actions(
        overlay.stops.take(MapAccessibility.MAX_STOP_ACTIONS).map { it.id to it.label },
        open = { name -> resources.getString(R.string.map_open_stop, name) },
        openNumbered = { name, n -> resources.getString(R.string.map_open_stop_numbered, name, n) },
    )
    val mapAccessibility = remember(mapView) { MapAccessibility(mapView) }
    val hitRadius = with(density) { StopHitRadius.toPx() }
    DisposableEffect(map) {
        val m = map ?: return@DisposableEffect onDispose {}
        // Any touch on the map folds the attribution text away: a pan or a zoom moves the
        // camera by a gesture, a tap is a click.
        val moved = MapLibreMap.OnCameraMoveStartedListener { reason ->
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) fold.touch()
        }
        val listener = MapLibreMap.OnMapClickListener { latLng ->
            fold.touch()
            val point = m.projection.toScreenLocation(latLng)
            val area = RectF(point.x - hitRadius, point.y - hitRadius, point.x + hitRadius, point.y + hitRadius)
            val id = m.queryRenderedFeatures(area, OverlayLayers.STOPS).firstNotNullOfOrNull { it.getStringProperty(OverlayLayers.ID) }
            if (id != null) currentOnStopClick(id)
            id != null
        }
        m.addOnMapClickListener(listener)
        m.addOnCameraMoveStartedListener(moved)
        onDispose {
            m.removeOnMapClickListener(listener)
            m.removeOnCameraMoveStartedListener(moved)
        }
    }

    // MapLibre's attribution control ("i", opens the source list) sits at the bottom end. Its
    // left and right margins are start and end (the MapView takes Compose's layout direction),
    // so the safe-area insets and the target's place go by direction, not by side. The control
    // is a 48 dp target around the 21 dp icon (see AttributionTarget).
    val margin = with(density) {
        intArrayOf(
            (insets.calculateStartPadding(layoutDirection) + AttributionGap).roundToPx(),
            0,
            attributionTargetEnd.roundToPx(),
            attributionTargetBottom.roundToPx(),
        )
    }
    val attributionTint = MapAttributionColors.text(colors).toArgb()
    LaunchedEffect(map, attributionTint, margin.toList()) {
        val ui = map?.uiSettings ?: return@LaunchedEffect
        ui.setAttributionTintColor(attributionTint)
        ui.attributionGravity = Gravity.BOTTOM or Gravity.END
        ui.setAttributionMargins(margin[0], margin[1], margin[2], margin[3])
        // Every screen is north-up and flat: no way to turn or tilt the map, and no compass
        // (it would sit under the headers) to put it right again.
        ui.isRotateGesturesEnabled = false
        ui.isTiltGesturesEnabled = false
        ui.isCompassEnabled = false
    }
    Box(
        modifier.semantics {
            isTraversalGroup = true
            traversalIndex = MAP_TRAVERSAL_INDEX
        },
    ) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            // On the view itself: semantics set on this modifier do not reach TalkBack.
            update = { mapAccessibility.update(description, stopActions) { id -> currentOnStopClick(id) } },
        )
        // A short fade, which Compose skips with the system's animations off. A screen reader
        // focused on the text moves on from where it was once the text is gone.
        AnimatedVisibility(
            visible = !fold.folded,
            modifier = Modifier.align(Alignment.BottomStart).padding(attributionPadding),
            enter = EnterTransition.None,
            exit = fadeOut(tween(FoldMillis)),
        ) {
            MapAttribution(style.attribution)
        }
    }
}

/**
 * Draws the basemap where MapLibre cannot run, given the content padding the camera keeps
 * clear; [UmwegMap] puts the attribution over it. Previews leave it null and get the bare
 * paper with the overlay sketched on it. The screenshot in the README puts a map rendered by
 * MapLibre GL JS from the same style under the real screen this way (tools/hero).
 */
val LocalMapStandIn = staticCompositionLocalOf<(@Composable (contentPadding: PaddingValues) -> Unit)?> { null }

/** How long the attribution text takes to fade away. */
private const val FoldMillis = 400

/** The longest a pen waits for the camera: a flight, and the frame its end is reported in. */
private const val CameraWaitMillis = UmwegMapState.CAMERA_MOVE_MS + 300L

/** After the controls over the map, which keep the default of 0. */
private const val MAP_TRAVERSAL_INDEX = 1f

/** Half the side of the square a tap searches for a stop in: a 48 dp target. */
private val StopHitRadius: Dp = 24.dp

/** Room around a route when the camera fits it. */
private val CameraMargin: Dp = 40.dp

/**
 * A fit that would move no point of the map by more than this is not flown, and the plan's pen
 * does not wait for it. A fifth of [CameraMargin]: left where it is, the route keeps at least
 * 32 dp of room to the edges and the panel. A flight that small is hardly seen, and the pen
 * would wait 0.7 s for it.
 */
private val CameraStill: Dp = 8.dp
private val AttributionGap: Dp = 8.dp

/**
 * The basemap attribution text (docs/SPEC.md, section 3). Over a real map it folds away after
 * its first seconds ([AttributionFold]); MapLibre's "i" lists the sources from then on. It is
 * the map's credits, on the map, so it is in the system sans, not the hand font
 * ([SystemSans.mapCredits]; docs/SPEC.md, section 2, "Typography").
 */
@Composable
internal fun MapAttribution(text: String, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val density = LocalDensity.current
    // The text follows the font scale only up to 1.3: the attribution must stay a line or two
    // (docs/SPEC.md, section 3), not a block over the map.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MaxAttributionFontScale))) {
        Text(
            // A "©" at the end of a line is no use: it goes with the word after it.
            text = text.replace("© ", "©\u00A0"),
            modifier = modifier.background(MapAttributionColors.backdrop(colors), MaterialTheme.shapes.extraSmall).padding(horizontal = 4.dp, vertical = 2.dp),
            // A second line stands at the same edge as the first, the layout's start, as the box does.
            style = SystemSans.mapCredits.copy(textAlign = LocalLayoutDirection.current.startAlign()),
            color = MapAttributionColors.text(colors),
        )
    }
}

/** How much larger than the default the attribution text gets at most with the system's font scale. */
private const val MaxAttributionFontScale = 1.3f

/**
 * Previews cannot run MapLibre. They get the bare paper with the route sketched on it, fitted
 * into the area [contentPadding] leaves free, so screen previews show where it would be.
 */
@Composable
private fun MapPlaceholder(colors: UmwegColors, overlay: MapOverlay, contentPadding: PaddingValues, modifier: Modifier) {
    Box(modifier.background(colors.paper)) {
        val box = BoundingBox.around(overlay.route + overlay.baseline + overlay.stops.map { it.position }) ?: return@Box
        val glyphs = overlay.stops.map { it.glyph }.distinct().associateWith { painterResource(it.drawable) }
        val glyphSize = GlyphDefaults.MapMarkerSize
        Canvas(Modifier.fillMaxSize().padding(contentPadding).padding(CameraMargin)) {
            // Equirectangular around the middle latitude: good enough for a sketch of a walk.
            val squeeze = cos(Math.toRadians((box.north + box.south) / 2))
            val spanX = ((box.east - box.west) * squeeze).coerceAtLeast(1e-9)
            val spanY = (box.north - box.south).coerceAtLeast(1e-9)
            val scale = minOf(size.width / spanX, size.height / spanY)
            val left = (size.width - spanX * scale) / 2
            val top = (size.height - spanY * scale) / 2
            fun place(p: LatLon) = Offset((left + (p.lon - box.west) * squeeze * scale).toFloat(), (top + (box.north - p.lat) * scale).toFloat())
            fun path(points: List<LatLon>) = Path().apply {
                points.forEachIndexed { i, p -> place(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            }
            val dash = 2.dp.toPx()
            drawPath(
                path(overlay.baseline),
                colors.penDim,
                style = Stroke(dash, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * dash, 2.5f * dash))),
            )
            drawPath(path(overlay.route), colors.pen, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val side = glyphSize.toPx()
            for (stop in overlay.stops) {
                val at = place(stop.position)
                translate(at.x - side / 2, at.y - side / 2) {
                    with(glyphs.getValue(stop.glyph)) { draw(Size(side, side), colorFilter = ColorFilter.tint(colors.pen)) }
                }
            }
        }
    }
}

private suspend fun MapView.awaitMap(): MapLibreMap = suspendCancellableCoroutine { continuation ->
    getMapAsync { continuation.resume(it) }
}

/**
 * The walk's route on [layers]. A new route is drawn in once; after a theme switch it is simply
 * there. The state remembers it, so a map made again for the same route (the screen came back,
 * the device turned) does not draw it in again, also while it is drawn in.
 */
@Composable
internal fun WalkRoute(layers: RouteLayers?, overlay: MapOverlay, state: UmwegMapState) {
    LaunchedEffect(layers, overlay.route) {
        val current = layers ?: return@LaunchedEffect
        current.setRoute(overlay.route)
        if (overlay.route.isEmpty() || overlay.route.hashCode() == state.revealedRoute) {
            current.setReveal(1f)
            return@LaunchedEffect
        }
        // Counted as drawn in from now on, as the plan's (see UmwegMapState.drawIn): a draw-in
        // cut short by a map made again is not started again.
        state.revealedRoute = overlay.route.hashCode()
        current.setReveal(0f)
        Animatable(0f).animateTo(1f, tween(RevealMillis, easing = EaseOut)) { current.setReveal(value) }
    }
    LaunchedEffect(layers, overlay.baseline) {
        layers?.setBaseline(overlay.baseline)
    }
    // New stops pop in one after another; the ones already shown stay as they are, also in a
    // map made again (see the route above).
    LaunchedEffect(layers, overlay.stops) {
        val current = layers ?: return@LaunchedEffect
        val stops = overlay.stops
        val fresh = stops.map { it.id }.filterNot { it in state.shownStops }
        // Counted as shown at once: interrupted by newer stops, they are simply there.
        state.shownStops = stops.map { it.id }.toSet()
        if (fresh.isEmpty()) {
            current.setStops(stops)
        } else {
            val order = fresh.withIndex().associate { (i, id) -> id to i }
            val total = PopMillis + PopStaggerMillis * (fresh.size - 1).coerceAtMost(PopStaggerLimit)
            Animatable(0f).animateTo(1f, tween(total, easing = LinearEasing)) {
                val elapsed = value * total
                current.setStops(stops) { id ->
                    val i = order[id] ?: return@setStops 1f
                    (elapsed - PopStaggerMillis * i.coerceAtMost(PopStaggerLimit)) / PopMillis
                }
            }
            current.setStops(stops)
        }
    }
}

/**
 * The plan's route on [layers]: each route that comes is drawn in by a pen, with its stops (see
 * [MapOverlay.routeRevision]). Stops that change meanwhile (the stones, found just after their
 * route) join the pen. They are not a key of the effect: starting it again would find the
 * revision drawn in, and show the route whole at once.
 */
@Composable
internal fun PlanRoute(layers: RouteLayers?, overlay: MapOverlay, revision: Int, state: UmwegMapState) {
    val dashed = remember { DashedLine() }
    val stops by rememberUpdatedState(overlay.stops)
    LaunchedEffect(layers, revision, overlay.routeToken, overlay.route, overlay.baseline) {
        val current = layers ?: return@LaunchedEffect
        drawPlanRoute(current, overlay.route, overlay.baseline, { stops }, overlay.routeToken, revision, state, dashed)
    }
}

/**
 * The plan's route (see [MapOverlay.routeRevision]). A new one is hidden until the camera has come
 * to rest, then drawn by the pen ([drawWithPen]). No route, or a revision drawn in before, is
 * shown as it is. Once it is there, the stops follow [stops] at once.
 */
private suspend fun drawPlanRoute(
    layers: RouteLayers,
    route: List<LatLon>,
    baseline: List<LatLon>,
    stops: () -> List<MapStop>,
    token: Long,
    revision: Int,
    state: UmwegMapState,
    dashed: DashedLine,
) {
    if (state.drawIn(token, revision, route)) {
        drawWithPen(layers, route, baseline, stops, state, dashed)
    } else {
        layers.setRoute(route)
        layers.setReveal(1f)
    }
    dashed.show(layers, baseline)
    snapshotFlow(stops).collect { layers.setStops(it) }
}

/**
 * Draws [route] with the pen once the camera has come to rest, its [stops] popping in as the pen
 * reaches them ([PenDrawIn]); stops that change meanwhile join in, at the time the pen has got to.
 * When the route is the direct walk shown dashed until now, the dashed line stays until the pen
 * has drawn over it.
 */
private suspend fun drawWithPen(
    layers: RouteLayers,
    route: List<LatLon>,
    baseline: List<LatLon>,
    stops: () -> List<MapStop>,
    state: UmwegMapState,
    dashed: DashedLine,
) {
    val kept = if (baseline.isEmpty() && dashed.path == route) dashed.path else baseline
    val scale = motionScale()
    var drawn = stops()
    var pen = PenDrawIn(route, drawn, animate = scale > 0f)
    layers.setRoute(route)
    fun show(elapsedMillis: Float): Boolean {
        val now = stops()
        if (now != drawn) {
            drawn = now
            pen = PenDrawIn(route, now, animate = scale > 0f)
        }
        val frame = pen.frame(elapsedMillis)
        layers.setReveal(frame.reveal)
        layers.setStops(drawn.filter { it.id in frame.pops }) { id -> frame.pops[id] ?: 1f }
        dashed.show(layers, if (frame.done) baseline else kept)
        return !frame.done
    }
    // With the system's animations off, the first frame is the whole route with its stops.
    if (!show(0f)) return
    awaitCamera(state)
    // The pen's time as a Compose animation, which follows the system's animation scale by
    // itself. Stops that join late can make the draw-in longer: it then goes on to the new end.
    val clock = Animatable(0f)
    while (clock.value < pen.totalMillis) {
        val end = pen.totalMillis
        clock.animateTo(end, tween((end - clock.value).roundToInt().coerceAtLeast(1), easing = LinearEasing)) { show(value) }
    }
}

/**
 * The dashed line a plan's map shows, so that a pen over the same walk can keep it until it has
 * drawn over it. Sent to the map only when it changes, not on every frame of a pen.
 */
private class DashedLine {
    var path: List<LatLon> = emptyList()
        private set
    private var shownOn: RouteLayers? = null

    fun show(layers: RouteLayers, path: List<LatLon>) {
        if (layers === shownOn && path == this.path) return
        layers.setBaseline(path)
        shownOn = layers
        this.path = path
    }
}

/**
 * Waits until the camera has come to rest, so that the pen sets down on screen, at most
 * [CameraWaitMillis]. The screen asks for its fit when the route comes, in an effect started in
 * the same frame: yielding lets it run first.
 */
private suspend fun awaitCamera(state: UmwegMapState) {
    yield()
    withTimeoutOrNull(CameraWaitMillis) { snapshotFlow { state.cameraBusy }.first { busy -> !busy } }
}

/** The system's animation duration scale: 0 with animations off (Compose keeps it in the effect's context). */
private suspend fun motionScale(): Float = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
