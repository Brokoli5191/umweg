package app.brokoli5191.umweg.core.design.map

import androidx.compose.runtime.Immutable
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.wander.geo.LatLon

/**
 * What Umweg draws over the basemap. [UmwegMap] renders it as MapLibre layers, not as Compose
 * overlays, so it stays put while the map pans (docs/SPEC.md, section 3).
 *
 * @property route the walking route. A new route is drawn in like a pen line.
 * @property baseline the direct walk, a thin dashed line under [route] while that is a detour.
 * @property start the start marker, for a walk that does not start at [position].
 * @property stops places drawn with their category glyph; new ones pop in one after another.
 */
@Immutable
data class MapOverlay(
    val route: List<LatLon> = emptyList(),
    val baseline: List<LatLon> = emptyList(),
    val start: LatLon? = null,
    val destination: LatLon? = null,
    val position: MapPosition? = null,
    val stops: List<MapStop> = emptyList(),
)

/**
 * A place on the map. [id] comes back when it is tapped. [label] names it for screen readers,
 * which open it through an action on the map instead of a tap.
 */
@Immutable
data class MapStop(val id: String, val position: LatLon, val glyph: Glyph, val label: String)

/** The current position and the direction of travel, in degrees clockwise from north. */
@Immutable
data class MapPosition(val point: LatLon, val bearing: Float? = null)

/** Where the camera came to rest. */
@Immutable
data class MapCamera(val center: LatLon, val zoom: Double)
