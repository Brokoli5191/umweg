package app.brokoli5191.umweg.feature.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.umweg.core.data.geocode.Geocoder
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.data.location.LocationSource
import app.brokoli5191.umweg.core.data.places.PlaceCatalog
import app.brokoli5191.umweg.core.wander.geo.Corridor
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Scoring
import app.brokoli5191.umweg.core.wander.poi.dedupe
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The plan screen: search with autocomplete, the start (the position or a typed place), the
 * direct walking route, the detour level, and the places along the way with their sheets.
 * The places are those inside the corridor the detour allows (docs/SPEC.md, section 5); the
 * wander route through them follows with the routing core.
 *
 * @param language the app language, for search results and place texts.
 */
class PlanViewModel(
    private val geocoder: Geocoder,
    private val router: Router,
    private val locationSource: LocationSource,
    private val places: PlaceCatalog,
    private val language: () -> String,
) : ViewModel(), PlanActions {
    private val local = MutableStateFlow(PlanUiState())
    private val searches = Channel<SearchCommand>(Channel.CONFLATED)
    private var planJob: Job? = null
    private var placesJob: Job? = null
    private var detailsJob: Job? = null

    /** The last route's ends and length, for the corridor. */
    private var planned: Planned? = null

    /** The language order the shown places were picked in; their details use it too. */
    private var placeLanguages: List<String> = emptyList()
    private var lastFix: Fix? = null
    private var mapCenter: LatLon? = null
    private var askedForLocation = false

    /** Positions, only while the screen is shown and the permission granted. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val positions = local.map { it.locationAccess == LocationAccess.Granted }
        .distinctUntilChanged()
        .flatMapLatest { granted -> if (granted) locationSource.updates(precise = false) else flowOf(null) }
        .onEach { fix -> if (fix != null) lastFix = fix }
        .onStart { emit(null) }

    val state: StateFlow<PlanUiState> = combine(local, positions) { state, fix -> state.copy(position = fix ?: lastFix.takeIf { state.locationAccess == LocationAccess.Granted }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PlanUiState())

    init {
        viewModelScope.launch {
            searches.receiveAsFlow().collectLatest { command ->
                if (command is SearchCommand.Query) search(command.text)
            }
        }
    }

    override fun onQueryChange(field: PlanField, text: String) {
        // A field taking over a query the view model set reports it back: not typing.
        if (text == local.value.query(field)) return
        local.update { s ->
            when (field) {
                PlanField.Destination -> s.copy(destinationQuery = text, editing = field)
                PlanField.Start -> s.copy(startQuery = text, editing = field)
            }
        }
        searches.trySend(SearchCommand.Query(text))
    }

    override fun onEditingChange(field: PlanField?) {
        val before = local.value.editing
        if (field == before) return
        local.update { it.copy(editing = field, suggestions = emptyList(), search = SearchStatus.Idle) }
        if (field == null) {
            searches.trySend(SearchCommand.Stop)
        } else {
            // Back in a field that still holds a query: offer its places again.
            searches.trySend(SearchCommand.Query(local.value.query(field)))
        }
    }

    override fun onPlacePicked(place: Place) {
        val field = local.value.editing ?: return
        searches.trySend(SearchCommand.Stop)
        local.update { s ->
            val picked = s.copy(editing = null, suggestions = emptyList(), search = SearchStatus.Idle, queryRevision = s.queryRevision + 1)
            when (field) {
                PlanField.Destination -> picked.copy(destination = place, destinationQuery = place.name)
                PlanField.Start -> picked.copy(start = place, startQuery = place.name)
            }
        }
        plan()
    }

    override fun onSubmit(field: PlanField) {
        local.value.suggestions.firstOrNull()?.let(::onPlacePicked)
    }

    override fun onShowStartField() {
        local.update { it.copy(startFieldShown = true, editing = PlanField.Start, suggestions = emptyList(), search = SearchStatus.Idle) }
    }

    override fun onClearField(field: PlanField) {
        searches.trySend(SearchCommand.Stop)
        local.update { s ->
            val cleared = s.copy(suggestions = emptyList(), search = SearchStatus.Idle, queryRevision = s.queryRevision + 1)
            when (field) {
                PlanField.Destination -> cleared.copy(destination = null, destinationQuery = "")
                PlanField.Start -> cleared.copy(start = null, startQuery = "", startFieldShown = false, editing = s.editing.takeIf { it != PlanField.Start })
            }
        }
        plan()
    }

    override fun onNewPlan() {
        planJob?.cancel()
        forgetPlaces()
        searches.trySend(SearchCommand.Stop)
        local.update { PlanUiState(locationAccess = it.locationAccess, detourStop = it.detourStop, queryRevision = it.queryRevision + 1) }
    }

    override fun onDetourChange(stop: Int) {
        val before = local.value.detourStop
        local.update { it.copy(detourStop = stop.coerceIn(DetourPercents.indices)) }
        // The direct way does not depend on the detour; the corridor does.
        if (local.value.detourStop != before) loadPlaces(debounce = true)
    }

    override fun onStopClick(id: String) {
        val stop = local.value.stops.firstOrNull { it.id == id } ?: return
        local.update { it.copy(selected = stop) }
        detailsJob?.cancel()
        detailsJob = viewModelScope.launch {
            val complete = try {
                places.details(stop, placeLanguages.ifEmpty { listOf(language()) })
            } catch (_: IOException) {
                // The sheet shows what is known.
                return@launch
            }
            local.update { s -> if (s.selected?.id == id) s.copy(selected = complete) else s }
        }
    }

    override fun onStopDismiss() {
        detailsJob?.cancel()
        local.update { it.copy(selected = null) }
    }

    override fun onRetry() = plan()

    override fun onMapMoved(center: LatLon, zoom: Double) {
        mapCenter = center.takeIf { zoom >= SEARCH_BIAS_MIN_ZOOM }
    }

    /** The screen checked the permission (on start and whenever it comes back). */
    fun onLocationAccessChecked(granted: Boolean) {
        val before = local.value.locationAccess
        local.update { it.copy(locationAccess = if (granted) LocationAccess.Granted else LocationAccess.NotGranted) }
        // Granted in the system settings meanwhile: a plan that waited for it goes on.
        if (granted && before != LocationAccess.Granted && local.value.route is RouteState.Locating) plan()
    }

    /** The screen showed the permission request. */
    fun onLocationAskShown() {
        askedForLocation = true
        local.update { it.copy(askForLocation = false) }
    }

    /** The answer to the permission request. */
    fun onLocationPermissionResult(granted: Boolean) {
        askedForLocation = true
        local.update { it.copy(locationAccess = if (granted) LocationAccess.Granted else LocationAccess.NotGranted, askForLocation = false) }
        if (local.value.route is RouteState.Locating) plan()
    }

    private suspend fun search(text: String) {
        val query = text.trim()
        if (query.length < MIN_QUERY_LENGTH) {
            local.update { it.copy(suggestions = emptyList(), search = SearchStatus.Idle) }
            return
        }
        delay(SEARCH_DEBOUNCE_MS)
        local.update { it.copy(search = SearchStatus.Searching) }
        val places = try {
            geocoder.search(query, near = lastFix?.position ?: mapCenter, language = language())
        } catch (_: IOException) {
            local.update { it.copy(suggestions = emptyList(), search = SearchStatus.Failed) }
            return
        }
        local.update { it.copy(suggestions = places, search = if (places.isEmpty()) SearchStatus.NoResults else SearchStatus.Idle) }
    }

    private fun plan() {
        planJob?.cancel()
        forgetPlaces()
        val snapshot = local.value
        val destination = snapshot.destination
        if (destination == null) {
            local.update { it.copy(route = RouteState.Idle) }
            return
        }
        planJob = viewModelScope.launch {
            val start = snapshot.start?.position ?: locate() ?: return@launch
            local.update { it.copy(route = RouteState.Planning) }
            val route = try {
                router.route(listOf(Waypoint(start), Waypoint(destination.position)))
            } catch (e: RoutingException) {
                local.update { it.copy(route = RouteState.Failed(e.reason.toFailure())) }
                return@launch
            }
            local.update { it.copy(route = RouteState.Ready(route, baselineSeconds = route.durationSeconds)) }
            planned = Planned(start, destination.position, route.lengthMeters)
            loadPlaces(debounce = false)
        }
    }

    private fun forgetPlaces() {
        placesJob?.cancel()
        detailsJob?.cancel()
        planned = null
        local.update { it.copy(stops = emptyList(), selected = null) }
    }

    /**
     * The places inside the corridor of the current detour: near-duplicates across sources
     * merged, the best [MAX_STOPS_SHOWN] kept. After a detour change, waits for the slider to
     * rest.
     */
    private fun loadPlaces(debounce: Boolean) {
        placesJob?.cancel()
        val planned = planned ?: return
        val percent = DetourPercents[local.value.detourStop]
        placesJob = viewModelScope.launch {
            if (debounce) delay(REPLAN_DEBOUNCE_MS)
            val corridor = Corridor.forBudget(planned.start, planned.end, planned.lengthMeters * (1 + percent / 100.0))
            val found = try {
                places.find(corridor.bounds(), language())
            } catch (_: IOException) {
                return@launch
            }
            placeLanguages = found.languages
            val weights = found.packs.fold(Scoring.DEFAULT_WEIGHTS) { weights, pack -> weights + pack.categoryWeights }
            val scoring = Scoring(weights, language = found.languages.first())
            val stops = dedupe(found.batch.places.filter { it.position in corridor }, scoring::score)
                .sortedByDescending(scoring::score)
                .take(MAX_STOPS_SHOWN)
            local.update { it.copy(stops = stops) }
        }
    }

    private class Planned(val start: LatLon, val end: LatLon, val lengthMeters: Double)

    /**
     * The current position as the start. Without the permission, asks for it once and returns
     * null; the answer plans again. Without a position, the start field opens.
     */
    private suspend fun locate(): LatLon? {
        if (local.value.locationAccess != LocationAccess.Granted) {
            if (askedForLocation) {
                noStart()
            } else {
                local.update { it.copy(route = RouteState.Locating, askForLocation = true) }
            }
            return null
        }
        lastFix?.let { return it.position }
        local.update { it.copy(route = RouteState.Locating) }
        val fix = withTimeoutOrNull(LOCATE_TIMEOUT_MS) { locationSource.current() }
        if (fix == null) {
            noStart()
            return null
        }
        lastFix = fix
        return fix.position
    }

    private fun noStart() {
        local.update { it.copy(route = RouteState.Failed(RouteFailure.NoStart), startFieldShown = true) }
    }

    private sealed interface SearchCommand {
        data class Query(val text: String) : SearchCommand

        data object Stop : SearchCommand
    }

    internal companion object {
        /** Typing pauses this long before a search goes out (Photon asks to be fair). */
        const val SEARCH_DEBOUNCE_MS = 300L
        const val MIN_QUERY_LENGTH = 2

        /** Below this zoom the map center says little about where the user is looking. */
        const val SEARCH_BIAS_MIN_ZOOM = 9.0
        const val LOCATE_TIMEOUT_MS = 15_000L
        const val STOP_TIMEOUT_MS = 5_000L

        /** The slider re-plans once it has rested this long (docs/SPEC.md, flow A). */
        const val REPLAN_DEBOUNCE_MS = 400L

        /** Places shown along the way until the wander route picks its stops. */
        const val MAX_STOPS_SHOWN = 30
    }
}

private fun RoutingException.Reason.toFailure(): RouteFailure = when (this) {
    RoutingException.Reason.NoRoute -> RouteFailure.NoRoute
    RoutingException.Reason.TooFar -> RouteFailure.TooFar
    RoutingException.Reason.Unavailable -> RouteFailure.Unavailable
}
