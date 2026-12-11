package app.brokoli5191.umweg.feature.plan

import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.route.Route

/** The two place fields of the plan screen. */
enum class PlanField { Destination, Start }

/**
 * Whether the app may read the position. Unknown until the screen has checked.
 * [Approximate] is the coarse permission without the fine one: positions then are good for
 * biasing a search, not for starting a walk.
 */
enum class LocationAccess { Unknown, Granted, Approximate, NotGranted }

enum class SearchStatus { Idle, Searching, NoResults, Failed }

/** Why there is no route. */
enum class RouteFailure {
    /** No start: no position, and none typed in. */
    NoStart,

    /** Only a rough position (approximate permission, or a poor fix): not a start, one can be typed in. */
    RoughStart,

    /** The router found no walkable way. */
    NoRoute,

    /** Too far apart for a walk. */
    TooFar,

    /** The router did not answer. Worth retrying. */
    Unavailable,

    /** Start and destination are the same spot: nothing to walk. */
    AlreadyThere,
}

/** Why a detour has no stops. */
enum class RouteNote {
    /** The places could not be loaded: worth trying again. */
    PlacesFailed,

    /** The walk is too long for the places to be searched. */
    TooLong,

    /** The places were searched and none was worth the detour. */
    NoPlaces,
}

sealed interface RouteState {
    data object Idle : RouteState

    /** Waiting for the position (or for the permission to read it). */
    data object Locating : RouteState

    data object Planning : RouteState

    /**
     * @property baselineSeconds the walking time of the direct way, for the extra minutes.
     * @property note why a detour was asked for and the walk has no stops, if so.
     */
    data class Ready(val route: Route, val baselineSeconds: Double, val note: RouteNote? = null) : RouteState {
        val extraSeconds: Double get() = (route.durationSeconds - baselineSeconds).coerceAtLeast(0.0)
    }

    data class Failed(val reason: RouteFailure) : RouteState
}

/**
 * Everything the plan screen shows (flow A in docs/SPEC.md).
 *
 * @property editing the field that has focus; its suggestions are shown.
 * @property queryRevision counts the times the view model set the queries itself (a picked
 *   place, a cleared field), as opposed to the user typing; the fields then take them over.
 * @property suggestionsFor the (trimmed) query the [suggestions] were found for; they are stale
 *   while the field says something else.
 * @property start null: the walk starts at the current position.
 * @property askForLocation the screen should ask for the location permission now.
 * @property detourStop index into the detour levels of the detour control.
 * @property baseline the direct walk, drawn as a thin dashed line while the route takes a
 *   detour or is being planned, also planned again.
 * @property replanning a new walk is on its way for the same start and destination: the detour
 *   changed, a category was switched, or the walk or its places are tried again. True from the
 *   change on, the slider's rest included; [route] is the last walk until then, for its numbers:
 *   the map no longer shows it, nor its [stops] (there are none meanwhile) or [stones], only the
 *   [baseline]. It turns false in the same update that brings the new route (or the failure,
 *   or the end of the plan). After a failed walk there are no numbers: [route] is
 *   [RouteState.Planning] instead, with the [baseline], and this stays false.
 * @property routeRevision counts the routes put into [route], the first walk of a plan and
 *   every one planned again, also when a new route is the same as the one before: a new
 *   value says a route has come. A new plan does not count it back.
 * @property routeToken whose count [routeRevision] is: random, made with the view model and
 *   never saved. The map tells this view model's routes from those it drew for one before it.
 * @property stops the stops on the route in walking order, drawn with their glyphs.
 * @property stones the stumbling stones on the shown route (within 15 m of it), drawn with
 *   their glyph and opening their sheet like the stops; never stops themselves. Found just after
 *   their route, so a moment later than it.
 * @property selected the stop whose sheet is open, as complete as its details are so far.
 * @property selectedLoading the details of [selected] are still being looked up.
 */
data class PlanUiState(
    val destinationQuery: String = "",
    val startQuery: String = "",
    val queryRevision: Int = 0,
    val editing: PlanField? = null,
    val suggestions: List<Place> = emptyList(),
    val suggestionsFor: String = "",
    val search: SearchStatus = SearchStatus.Idle,
    val startFieldShown: Boolean = false,
    val start: Place? = null,
    val destination: Place? = null,
    val position: Fix? = null,
    val locationAccess: LocationAccess = LocationAccess.Unknown,
    val askForLocation: Boolean = false,
    val route: RouteState = RouteState.Idle,
    val detourStop: Int = DEFAULT_DETOUR_STOP,
    val baseline: List<LatLon> = emptyList(),
    val replanning: Boolean = false,
    val routeRevision: Int = 0,
    val routeToken: Long = 0L,
    val stops: List<Poi> = emptyList(),
    val stones: List<Poi> = emptyList(),
    val selected: Poi? = null,
    val selectedLoading: Boolean = false,
) {
    fun query(field: PlanField): String = when (field) {
        PlanField.Destination -> destinationQuery
        PlanField.Start -> startQuery
    }

    /** The place picked for [field], if any. */
    fun picked(field: PlanField): Place? = when (field) {
        PlanField.Destination -> destination
        PlanField.Start -> start
    }

    companion object {
        /** +30 %: a detour worth taking, not yet a hike. */
        const val DEFAULT_DETOUR_STOP = 2
    }
}

/** What the user can do on the plan screen. [PlanViewModel] implements it; previews stub it. */
interface PlanActions {
    fun onQueryChange(field: PlanField, text: String)

    /** A field gained focus, or [field] is null: focus left both. */
    fun onEditingChange(field: PlanField?)

    fun onPlacePicked(place: Place)

    /** The keyboard's search action: takes the first suggestion. */
    fun onSubmit(field: PlanField)

    fun onShowStartField()

    /** Empties [field]. For the start, that means the current position again. */
    fun onClearField(field: PlanField)

    /** The "+" button: forget this plan. */
    fun onNewPlan()

    fun onDetourChange(stop: Int)

    fun onRetry()

    /** The map came to rest; a center far enough in biases the search when there is no position. */
    fun onMapMoved(center: LatLon, zoom: Double)

    /** A stop's glyph, or a stumbling stone's, was tapped: its sheet opens. */
    fun onStopClick(id: String)

    /** The stop sheet was closed. */
    fun onStopDismiss()
}
