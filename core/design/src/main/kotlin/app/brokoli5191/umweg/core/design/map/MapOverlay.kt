package app.brokoli5191.umweg.core.design.map

import androidx.compose.runtime.Immutable
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.wander.geo.LatLon

/**
 * What Umweg draws over the basemap. [UmwegMap] renders it as MapLibre layers, not as Compose
 * overlays, so it stays put while the map pans (docs/SPEC.md, section 3).
 *
 * @property route the walking route. A new route is drawn in like a pen line.
 * @property routeRevision counts the routes put into [route] (the plan's), so that each one that
 *   comes is drawn in once, also one that is the same as the route before it: once the camera has
 *   come to rest, a pen draws it from the start to the destination and [stops] pop in as it
 *   reaches them (stops that change while it draws join in); the dashed [baseline] it replaces
 *   stays until the pen has drawn over it. A map
 *   made again for a revision it has drawn in (the screen came back, the device turned, the theme
 *   changed) shows it at once. Null (the walk): a new [route] is drawn in at once, and new [stops]
 *   pop in one after another.
 * @property routeToken tells whose count [routeRevision] is: each view model that counts has its
 *   own. One made again (the process ended, or the activity was made again without it) counts
 *   from the start, and its routes are drawn in, whatever this map drew under another token.
 * @property baseline the direct walk, a thin dashed line under [route] while that is a detour.
 * @property start the start marker, for a walk that does not start at [position].
 * @property stops places drawn with their category glyph; new ones pop in one after another.
 */
@Immutable
data class MapOverlay(
    val route: List<LatLon> = emptyList(),
    val routeRevision: Int? = null,
    val routeToken: Long = 0L,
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
