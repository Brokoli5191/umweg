package app.brokoli5191.umweg.feature.navigate

import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.poi.Poi

/** A stop on the progress rail, [fraction] of the way along the route. */
data class RailStop(val poi: Poi, val fraction: Float, val reached: Boolean)

/**
 * Everything the navigation screen shows (flow C in docs/SPEC.md).
 *
 * @property next the maneuver the banner shows (the next one, or the start instruction at the start,
 *   see `shownOn`); null before the first position.
 * @property rerouting off the route: a new one is being planned.
 * @property walked how much of the route lies behind, from 0 to 1, for the rail.
 * @property arrivalMillis when the walk ends at this pace, as wall-clock time.
 * @property extra what the detours still ahead add.
 * @property passing the stop within reach, for the card; as complete as its details are.
 * @property others the places drawn besides the stops: the stumbling stones on the route, always,
 *   and the other places off the route while [showOthers] (never a stone off the route).
 * @property following the map keeps the walker in the middle.
 * @property selected the stop whose sheet is open.
 * @property selectedLoading the details of [selected] are still being looked up.
 * @property reachedCount how many stops the walk went past, for the arrival.
 * @property walk the walk this is the screen of, by its identity: a new walk is another one, also
 *   to the same destination, and re-routing keeps it. Null before the walk is known.
 */
data class NavigateUiState(
    val route: List<LatLon> = emptyList(),
    val destination: LatLon? = null,
    val position: Fix? = null,
    val next: UpcomingManeuver? = null,
    val rerouting: Boolean = false,
    val stops: List<RailStop> = emptyList(),
    val walked: Float = 0f,
    val remainingMeters: Double = 0.0,
    val remainingSeconds: Double = 0.0,
    val arrivalMillis: Long = 0L,
    val extra: ExtraTime = ExtraTime.Direct,
    val passing: Poi? = null,
    val others: List<Poi> = emptyList(),
    val showOthers: Boolean = false,
    val following: Boolean = true,
    val selected: Poi? = null,
    val selectedLoading: Boolean = false,
    val arrived: Boolean = false,
    val reachedCount: Int = 0,
    val walk: Walk? = null,
)

/** The extra time in the bottom bar: it counts down as the detours are walked. */
sealed interface ExtraTime {
    /** The walk takes no detour. */
    data object Direct : ExtraTime

    /** The detours are walked; the rest is the direct way. */
    data object Done : ExtraTime

    /** The detours still ahead add [seconds]. */
    data class Left(val seconds: Double) : ExtraTime
}

/** What the user can do on the navigation screen. [NavigateViewModel] implements it; previews stub it. */
interface NavigateActions {
    /** The end button, or "done" after arriving. */
    fun onEnd()

    /** The eye toggle: the places off the route on the map, or not. */
    fun onShowOthersChange(show: Boolean)

    /** The recenter button (true), or the map moved by hand (false). */
    fun onFollowChange(follow: Boolean)

    /** A stop's glyph or the passing card was tapped: its sheet opens. */
    fun onStopClick(id: String)

    fun onStopDismiss()
}
