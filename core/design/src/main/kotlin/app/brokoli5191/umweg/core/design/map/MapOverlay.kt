package app.brokoli5191.umweg.core.design.map

import androidx.compose.runtime.Immutable
import app.brokoli5191.umweg.core.wander.geo.LatLon

/**
 * What Umweg draws over the basemap. [UmwegMap] renders it as MapLibre layers, not as Compose
 * overlays, so it stays put while the map pans (docs/SPEC.md, section 3).
 *
 * @property route the walking route. A new route is drawn in like a pen line.
 * @property start the start marker, for a walk that does not start at [position].
 */
@Immutable
data class MapOverlay(
    val route: List<LatLon> = emptyList(),
    val start: LatLon? = null,
    val destination: LatLon? = null,
    val position: MapPosition? = null,
)

/** The current position and the direction of travel, in degrees clockwise from north. */
@Immutable
data class MapPosition(val point: LatLon, val bearing: Float? = null)

/** Where the camera came to rest. */
@Immutable
data class MapCamera(val center: LatLon, val zoom: Double)
