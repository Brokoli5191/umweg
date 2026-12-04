package app.brokoli5191.umweg.core.design.map

import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.brokoli5191.umweg.core.design.BuildConfig
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.theme.UmwegColors
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * The full-screen basemap: MapLibre with the paper or night style, following the theme
 * live while keeping the camera, labels in the app language, and the attribution visible.
 */
@Composable
fun UmwegMap(
    modifier: Modifier = Modifier,
    onMapReady: (MapLibreMap) -> Unit = {},
) {
    val colors = UmwegTheme.colors
    val description = stringResource(R.string.map_content_description)
    if (LocalInspectionMode.current) {
        MapPlaceholder(colors, modifier.semantics { contentDescription = description })
        return
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val language = LocalConfiguration.current.locales[0].language
    val style = remember(colors.isDark) {
        MapStyles.load(context.assets, colors.isDark, BuildConfig.TILES_BASE_URL)
    }
    val mapView = remember {
        val options = MapLibreMapOptions.createFromAttributes(context)
            .foregroundLoadColor(colors.paper.toArgb())
            .logoEnabled(false)
        MapView(context, options).also { it.onCreate(null) }
    }
    DisposableEffect(lifecycle, mapView) {
        val bridge = MapViewLifecycle(mapView)
        lifecycle.addObserver(bridge)
        onDispose {
            lifecycle.removeObserver(bridge)
            bridge.moveTo(Lifecycle.State.DESTROYED)
        }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    val currentOnMapReady by rememberUpdatedState(onMapReady)
    LaunchedEffect(mapView) {
        map = mapView.awaitMap().also { currentOnMapReady(it) }
    }
    // A new style keeps the camera: the camera belongs to the map, and our styles carry none.
    LaunchedEffect(map, style) {
        map?.setStyle(Style.Builder().fromJson(style.json)) { it.applyLabelLanguage(language) }
    }
    LaunchedEffect(map, language) {
        map?.style?.takeIf { it.isFullyLoaded }?.applyLabelLanguage(language)
    }
    // MapLibre's attribution control ("i", opens the source list) sits at the bottom end.
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val margin = with(LocalDensity.current) {
        val gap = 8.dp
        intArrayOf(
            (insets.calculateLeftPadding(LayoutDirection.Ltr) + gap).roundToPx(),
            0,
            (insets.calculateRightPadding(LayoutDirection.Ltr) + gap).roundToPx(),
            (insets.calculateBottomPadding() + gap).roundToPx(),
        )
    }
    val attributionTint = colors.inkMuted.toArgb()
    LaunchedEffect(map, attributionTint, margin.toList()) {
        val ui = map?.uiSettings ?: return@LaunchedEffect
        ui.setAttributionTintColor(attributionTint)
        ui.attributionGravity = Gravity.BOTTOM or Gravity.END
        ui.setAttributionMargins(margin[0], margin[1], margin[2], margin[3])
    }
    Box(modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = description },
        )
        MapAttribution(
            text = style.attribution,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

/** The basemap attribution, always visible (docs/SPEC.md, section 3). */
@Composable
private fun MapAttribution(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = UmwegTheme.colors.inkMuted,
    )
}

/** Previews cannot run MapLibre; they get the bare paper. */
@Composable
private fun MapPlaceholder(colors: UmwegColors, modifier: Modifier) {
    Box(modifier.background(colors.paper))
}

private suspend fun MapView.awaitMap(): MapLibreMap = suspendCancellableCoroutine { continuation ->
    getMapAsync { continuation.resume(it) }
}
