package app.brokoli5191.umweg.feature.plan

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.umweg.core.data.geocode.Geocoder
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.data.location.LocationReadiness
import app.brokoli5191.umweg.core.data.location.LocationSource
import app.brokoli5191.umweg.core.data.places.PlaceCatalog
import app.brokoli5191.umweg.core.data.visit.RecentVisits
import app.brokoli5191.umweg.core.data.visit.VisitLog
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.Corridor
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.boundsWidenedBy
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.nav.RouteTracker
import app.brokoli5191.umweg.core.wander.plan.Candidate
import app.brokoli5191.umweg.core.wander.plan.STOPS_MARGIN_SECONDS
import app.brokoli5191.umweg.core.wander.plan.TreeStretches
import app.brokoli5191.umweg.core.wander.plan.WanderPlanner
import app.brokoli5191.umweg.core.wander.plan.around
import app.brokoli5191.umweg.core.wander.plan.closedParks
import app.brokoli5191.umweg.core.wander.plan.ringsToAvoid
import app.brokoli5191.umweg.core.wander.plan.withoutClosedParks
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Scoring
import app.brokoli5191.umweg.core.wander.poi.bundle
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.dedupe
import app.brokoli5191.umweg.core.wander.poi.isStone
import app.brokoli5191.umweg.core.wander.poi.stonesOnRoute
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.DateTimeException
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The plan screen: search with autocomplete, the start (the position or a typed place), the
 * detour level, and the walk: the direct route first, then the wander route through the places
 * the detour allows (docs/SPEC.md, section 5), planned again when the detour changes. The stops
 * open their sheets; the planned [walk] is what the start button sets off on.
 *
 * @param visits the places walked past lately, which count for less (novelty).
 * @param hiddenCategories the kinds of places switched off in the settings: walks leave them
 *   out, and a change plans the walk again.
 * @param language the app language, for search results and place texts.
 * @param compute runs the work that takes a while: reading the places (their answers are parsed
 *   and the cache decoded on it), merging them, finding the tree-lined stretches, choosing the
 *   stops, finding the stumbling stones on the route.
 * @param saved what survives the process being ended: the places picked, the detour, the start
 *   field. A plan is made again from what it holds.
 * @param elapsedRealtime milliseconds since boot, asleep or not; tells how old a position is.
 * @param clock the time now, for the opening hours of parks; they are read in the time zone of
 *   the city pack the walk starts in, else in the clock's.
 */
class PlanViewModel(
    private val geocoder: Geocoder,
    private val router: Router,
    private val locationSource: LocationSource,
    private val places: PlaceCatalog,
    private val visits: VisitLog,
    private val hiddenCategories: Flow<Set<Category>>,
    private val language: () -> String,
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel(), PlanActions {
    private val local = MutableStateFlow(Picks.from(saved).toState().copy(routeToken = Random.nextLong()))
    private val searches = Channel<SearchCommand>(Channel.CONFLATED)
    private val planner = WanderPlanner(router)
    private var planJob: Job? = null
    private var wanderJob: Job? = null
    private var detailsJob: Job? = null

    /** Counts the details lookups, so one that was replaced does not end the loading of the next. */
    private var detailsRequest = 0

    /** The ends and the direct walk of the current plan. */
    private var planned: Planned? = null

    /**
     * The walk planned for the current detour; [walk]. A plain class: each walk planned is a new
     * value, also one the same as the walk before.
     */
    private val walks = MutableStateFlow<Walk?>(null)

    /** The walk planned for the current detour, ready to start; null until there is one. */
    var walk: Walk?
        get() = walks.value
        private set(value) {
            walks.value = value
        }

    /** The language order the shown places were picked in; their details use it too. */
    private var placeLanguages: List<String> = emptyList()
    private var lastFix: Fix? = null
    private var lastFixAt = 0L
    private var mapCenter: LatLon? = null
    private var askedForLocation = false

    /** A plan restored without a start waits for the permission check to say where it starts. */
    private var planWhenAccessKnown = false

    /**
     * Positions, only while the screen is shown and some permission is granted. Keyed by the
     * access level: an upgrade to precise subscribes again, as an old request may keep coarse fixes.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val positions = local.map { it.locationAccess }
        .distinctUntilChanged()
        .flatMapLatest { access ->
            if (access == LocationAccess.Granted || access == LocationAccess.Approximate) locationSource.updates(precise = false) else flowOf(null)
        }
        .onEach { fix -> if (fix != null) remember(fix) }
        .onStart { emit(null) }

    /**
     * The stumbling [stones] found on the route of [walk], the walk they were looked for on (null:
     * none looked for yet). The walk, not its route: two walks in a row can share their route,
     * down to its path (the direct walk, planned again), and not their places.
     */
    private class RouteStones(val walk: Walk?, val stones: List<Poi>)

    /**
     * The stumbling stones on the planned route, found once per walk off the main thread among
     * the places the walk was chosen from. It starts with none, so the plan does not wait for the
     * first search, and each result says which walk it is for: the state shows it only while
     * that walk is shown. Kept while the screen is away (the settings, the app in the background):
     * when it is back, they are there at once, not looked for again.
     */
    private val stones: StateFlow<RouteStones> = walks
        .map { walk -> if (walk == null) NO_STONES else RouteStones(walk, stonesOnRoute(walk.others, walk.plan.route.path)) }
        .flowOn(compute)
        .stateIn(viewModelScope, SharingStarted.Eagerly, NO_STONES)

    // A position is shown while it is recent: the newest fix may be old by the time anything else changes.
    // Before the first collector there is only the initial value, and that is what the screen
    // builds its fields from: a restored plan's places, not an empty plan.
    val state: StateFlow<PlanUiState> = combine(local, positions, stones) { state, _, found ->
        state.copy(
            position = recentFix()?.takeIf { state.locationAccess == LocationAccess.Granted && it.isPrecise() },
            // The walk is set just before its route comes into the state, in the same turn of the main thread.
            stones = if (!state.replanning && state.route is RouteState.Ready && found.walk != null && found.walk === walk) found.stones else emptyList(),
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), local.value)

    init {
        viewModelScope.launch {
            searches.receiveAsFlow().collectLatest { command ->
                when (command) {
                    is SearchCommand.Query -> search(command.text)
                    is SearchCommand.Submit -> search(command.text, submitFor = command.field)
                    SearchCommand.Stop -> Unit
                }
            }
        }
        viewModelScope.launch {
            // The first value is what any plan is made with; a later one changes the walk.
            hiddenCategories.distinctUntilChanged().drop(1).collect { wander(debounce = false, replanning = true) }
        }
        viewModelScope.launch {
            local.map(Picks::of).distinctUntilChanged().collect { it.saveTo(saved) }
        }
        // Restored: plan again. From the position, that waits until the permission is known.
        val restored = local.value
        if (restored.destination != null) {
            if (restored.start != null) plan() else planWhenAccessKnown = true
        }
    }

    private fun remember(fix: Fix) {
        // A rough fix from the balanced subscription does not replace a recent precise one:
        // the start and the dot would flip back. Unless the precise one lies outside the rough
        // fix's accuracy circle: then the walker has moved on and the old spot is wrong.
        val kept = recentFix()
        if (kept != null && kept.isPrecise() && !fix.isPrecise() && kept.position.distanceTo(fix.position) <= (fix.accuracyMeters ?: 0f)) return
        lastFix = fix
        lastFixAt = elapsedRealtime()
    }

    /** The last position, unless it is older than [FIX_MAX_AGE_MS]: the walker may be elsewhere by now. */
    private fun recentFix(): Fix? = lastFix?.takeIf { elapsedRealtime() - lastFixAt <= FIX_MAX_AGE_MS }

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
        local.update { s ->
            val shown = s.copy(editing = field, suggestions = emptyList(), suggestionsFor = "", search = SearchStatus.Idle)
            // Moving between the fields keeps what is typed; the panel shows once editing ends.
            if (field == null) shown.restored() else shown
        }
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
            }.restored()
        }
        plan()
    }

    /**
     * The fields say what the plan goes from and to: a field left without a new pick shows its
     * place again. A start never picked says nothing (the walk starts at the position); a
     * destination never picked keeps its text.
     */
    private fun PlanUiState.restored(): PlanUiState {
        val destinationName = destination?.name ?: destinationQuery
        val startName = start?.name ?: ""
        if (destinationName == destinationQuery && startName == startQuery) return this
        return copy(destinationQuery = destinationName, startQuery = startName, queryRevision = queryRevision + 1)
    }

    override fun onSubmit(field: PlanField) {
        val state = local.value
        val text = state.query(field).trim()
        if (state.suggestionsFor == text) {
            state.suggestions.firstOrNull()?.let(::onPlacePicked)
        } else {
            // The list is for an older query: search now, without the pause, and pick from that.
            searches.trySend(SearchCommand.Submit(field, text))
        }
    }

    override fun onShowStartField() {
        local.update { it.copy(startFieldShown = true) }
        // Like focusing the field: also stops a search for the other one.
        onEditingChange(PlanField.Start)
    }

    override fun onClearField(field: PlanField) {
        searches.trySend(SearchCommand.Stop)
        local.update { s ->
            val cleared = s.copy(suggestions = emptyList(), search = SearchStatus.Idle, queryRevision = s.queryRevision + 1)
            val result = when (field) {
                PlanField.Destination -> cleared.copy(destination = null, destinationQuery = "")
                PlanField.Start -> cleared.copy(start = null, startQuery = "", startFieldShown = false, editing = s.editing.takeIf { it != PlanField.Start })
            }
            // Clearing the start field can end editing: the fields then show what is picked.
            if (result.editing == null) result.restored() else result
        }
        plan()
    }

    override fun onNewPlan() {
        planJob?.cancel()
        forgetPlan()
        searches.trySend(SearchCommand.Stop)
        local.update {
            PlanUiState(locationAccess = it.locationAccess, detourStop = it.detourStop, queryRevision = it.queryRevision + 1, routeRevision = it.routeRevision, routeToken = it.routeToken)
        }
    }

    override fun onDetourChange(stop: Int) {
        val before = local.value.detourStop
        local.update { it.copy(detourStop = stop.coerceIn(DetourPercents.indices)) }
        // The direct walk does not depend on the detour; the walk through the stops does.
        if (local.value.detourStop != before) wander(debounce = true)
    }

    override fun onStopClick(id: String) {
        // A stop, or a stumbling stone on the route.
        val stop = local.value.stops.firstOrNull { it.id == id } ?: state.value.stones.firstOrNull { it.id == id } ?: return
        local.update { it.copy(selected = stop, selectedLoading = true) }
        // Counted before the old lookup is cancelled: on the immediate main dispatcher its end
        // can run inside cancel(), and must then see that it was replaced.
        val request = ++detailsRequest
        detailsJob?.cancel()
        detailsJob = viewModelScope.launch {
            try {
                val complete = try {
                    places.details(stop, placeLanguages.ifEmpty { listOf(language()) })
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The sheet shows what is known.
                    return@launch
                }
                local.update { s -> if (s.selected?.id == id) s.copy(selected = complete) else s }
            } finally {
                if (request == detailsRequest) local.update { it.copy(selectedLoading = false) }
            }
        }
    }

    override fun onStopDismiss() {
        detailsJob?.cancel()
        local.update { it.copy(selected = null, selectedLoading = false) }
    }

    /**
     * With the direct walk there, only the walk through the stops failed, or its places did: the
     * walk is planned again, as after a slider move, the direct walk staying on the map. Any other
     * failure is planned again from the start.
     */
    override fun onRetry() {
        // A place source that failed is remembered for minutes: ask it again.
        places.forgetFailures()
        // So is the router's answer on a way around a closed park, for the whole plan: ask it again too.
        planned?.around?.clear()
        val route = local.value.route
        val walkFailed = route is RouteState.Failed || (route as? RouteState.Ready)?.note == RouteNote.PlacesFailed
        if (walkFailed && planned != null) wander(debounce = false, replanning = true) else plan()
    }

    /**
     * A walk set off from this screen has ended. At the destination, a new plan begins; ended
     * on the way, the same plan is made again, from where the walker is now if it started at
     * the position.
     */
    fun onWalkEnded(arrived: Boolean) {
        // The position from before the walk is long out of date.
        lastFix = null
        if (arrived) {
            onNewPlan()
            return
        }
        plan()
    }

    override fun onMapMoved(center: LatLon, zoom: Double) {
        mapCenter = center.takeIf { zoom >= SEARCH_BIAS_MIN_ZOOM }
    }

    /** Takes [access]; a position from under another level is forgotten: a coarse fix must not outlive an upgrade. */
    private fun changeAccess(access: LocationAccess) {
        if (access != local.value.locationAccess) lastFix = null
        local.update { it.copy(locationAccess = access) }
    }

    /** The screen checked the permission (on start and whenever it comes back). */
    fun onLocationAccessChecked(access: LocationAccess) {
        val before = local.value.locationAccess
        changeAccess(access)
        if (planWhenAccessKnown) {
            planWhenAccessKnown = false
            plan()
            return
        }
        // Granted in the system settings meanwhile: a plan that waited for it, or that found no start, goes on.
        if (access == LocationAccess.Granted && before != LocationAccess.Granted && local.value.waitsForAccess()) plan()
    }

    private fun PlanUiState.waitsForAccess(): Boolean =
        route is RouteState.Locating ||
            (route is RouteState.Failed && (route.reason == RouteFailure.NoStart || route.reason == RouteFailure.RoughStart) && start == null)

    /** The screen showed the permission request. */
    fun onLocationAskShown() {
        askedForLocation = true
        local.update { it.copy(askForLocation = false) }
    }

    /** The answer to the permission request. */
    fun onLocationPermissionResult(access: LocationAccess) {
        askedForLocation = true
        changeAccess(access)
        local.update { it.copy(askForLocation = false) }
        // The precise permission may come after the approximate one: a plan that stopped at a rough start goes on.
        if (local.value.route is RouteState.Locating || (access == LocationAccess.Granted && local.value.waitsForAccess())) plan()
    }

    private suspend fun search(text: String, submitFor: PlanField? = null) {
        val query = text.trim()
        if (query.length < MIN_QUERY_LENGTH) {
            local.update { it.copy(suggestions = emptyList(), suggestionsFor = "", search = SearchStatus.Idle) }
            return
        }
        if (submitFor == null) delay(SEARCH_DEBOUNCE_MS)
        local.update { it.copy(search = SearchStatus.Searching) }
        val places = try {
            geocoder.search(query, near = recentFix()?.position ?: mapCenter, language = language())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            local.update { it.copy(suggestions = emptyList(), suggestionsFor = "", search = SearchStatus.Failed) }
            return
        }
        local.update { it.copy(suggestions = places, suggestionsFor = query, search = if (places.isEmpty()) SearchStatus.NoResults else SearchStatus.Idle) }
        // Only into the field the key was pressed in, if it still says the same.
        if (submitFor != null && local.value.editing == submitFor && local.value.query(submitFor).trim() == query) {
            places.firstOrNull()?.let(::onPlacePicked)
        }
    }

    private fun plan() {
        planJob?.cancel()
        forgetPlan()
        val snapshot = local.value
        val destination = snapshot.destination
        if (destination == null) {
            local.update { it.copy(route = RouteState.Idle) }
            return
        }
        planJob = viewModelScope.launch {
            val start = snapshot.start?.position ?: locate() ?: return@launch
            local.update { it.copy(route = RouteState.Planning) }
            val baseline = try {
                router.route(listOf(Waypoint(start), Waypoint(destination.position)))
            } catch (e: RoutingException) {
                local.update { it.copy(route = RouteState.Failed(e.reason.toFailure())) }
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                local.update { it.copy(route = RouteState.Failed(RouteFailure.Unavailable)) }
                return@launch
            }
            if (baseline.lengthMeters <= RouteTracker.ARRIVAL_METERS) {
                // Navigation would arrive at once.
                local.update { it.copy(route = RouteState.Failed(RouteFailure.AlreadyThere)) }
                return@launch
            }
            // The direct walk shows, dashed, while the detour is planned.
            planned = Planned(start, destination.position, baseline)
            local.update { it.copy(baseline = baseline.path) }
            wander(debounce = false)
        }
    }

    private fun forgetPlan() {
        wanderJob?.cancel()
        detailsJob?.cancel()
        planned = null
        walk = null
        // The route goes with it: a re-plan's last walk would else be shown again, no longer being planned again.
        local.update { it.copy(route = RouteState.Idle, baseline = emptyList(), replanning = false, stops = emptyList(), selected = null, selectedLoading = false) }
    }

    /**
     * The walk through the stops for the current detour. After a detour change, waits for the
     * slider to rest. While [replanning], the last plan's numbers stay, and it cannot be started;
     * its route and stops leave the map, which shows the direct walk the last walk was planned on
     * ([Planned.direct]), dashed, until the new one is there. After a failed walk there are no
     * numbers to keep: the summary says the walk is being planned ([RouteState.Planning]).
     */
    private fun wander(debounce: Boolean, replanning: Boolean = debounce) {
        wanderJob?.cancel()
        val planned = planned ?: return
        if (replanning) {
            local.update {
                when (it.route) {
                    is RouteState.Ready -> it.copy(replanning = true, baseline = planned.direct.path, stops = emptyList())
                    is RouteState.Failed -> it.copy(route = RouteState.Planning, replanning = false, baseline = planned.direct.path, stops = emptyList())
                    else -> it.copy(replanning = false)
                }
            }
        }
        wanderJob = viewModelScope.launch {
            if (debounce) delay(REPLAN_DEBOUNCE_MS)
            val detour = DetourPercents[local.value.detourStop] / 100.0
            val wandered = try {
                wanderWalk(planned, detour)
            } catch (e: RoutingException) {
                // Only an unreachable router gets here; a walk it cannot find loses stops instead.
                this@PlanViewModel.walk = null
                local.update { it.copy(route = RouteState.Failed(e.reason.toFailure()), replanning = false, stops = emptyList()) }
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                this@PlanViewModel.walk = null
                local.update { it.copy(route = RouteState.Failed(RouteFailure.Unavailable), replanning = false, stops = emptyList()) }
                return@launch
            }
            this@PlanViewModel.walk = wandered.walk
            val plan = wandered.walk.plan
            planned.direct = plan.baseline
            local.update {
                it.copy(
                    route = RouteState.Ready(plan.route, baselineSeconds = plan.baseline.durationSeconds, note = wandered.note),
                    baseline = if (plan.isDetour) plan.baseline.path else emptyList(),
                    replanning = false,
                    routeRevision = it.routeRevision + 1,
                    stops = plan.stops.map { stop -> stop.poi },
                )
            }
        }
    }

    /**
     * The places the [detour] can reach, merged across sources, with the tree-lined stretches
     * among the street trees, less the categories switched off and what lies in a park that may
     * be closed while the walk takes at its longest, and the planner's walk through the best of
     * them, with what planning again on the way needs. Both the direct walk and the walk through
     * the stops keep out of such parks where the router finds a way around. Without places, the
     * direct walk, and for a detour the note that says why.
     */
    private suspend fun wanderWalk(planned: Planned, detour: Double): Wandered {
        val hidden = hiddenCategories.first()
        val baseline = planned.baseline
        val budget = baseline.lengthMeters * (1 + detour)
        // The places on the direct walk count even where it leaves the corridor.
        val near = baseline.path.boundsWidenedBy(WanderPlanner.ON_THE_WAY_METERS)
        fun area(circuity: Double): BoundingBox {
            val corridor = Corridor.forBudget(planned.start, planned.end, budget, circuity).bounds()
            return near?.let { corridor union it } ?: corridor
        }
        // At 0 % the direct walk is what was asked: no note says it has no stops.
        fun direct(note: RouteNote) = Wandered(
            Walk(WanderPlanner.onTheWay(baseline, emptyList(), { 0.0 }, planned.start, planned.end), planned.end, detour, score = { 0.0 }, languages = listOf(language())),
            note.takeIf { detour > 0.0 },
        )
        val firstArea = area(Corridor.CIRCUITY)
        if (SearchCells.count(firstArea) > SearchCells.MAX) return direct(RouteNote.TooLong)
        var found = try {
            // Parsing the answers and reading the cache take a while: off the main thread.
            val lang = language()
            withContext(compute) { places.find(firstArea, lang) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return direct(RouteNote.PlacesFailed)
        }
        // A pack whose streets run straighter widens the corridor: look again, mostly in the cache.
        // Over the cap, the first result stays.
        val circuity = found.packs.mapNotNull { it.circuity }.minOrNull() ?: Corridor.CIRCUITY
        if (circuity < Corridor.CIRCUITY && detour > 0.0) {
            val widerArea = area(circuity)
            if (SearchCells.count(widerArea) <= SearchCells.MAX) {
                found = try {
                    val lang = language()
                    withContext(compute) { places.find(widerArea, lang) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    found
                }
            }
        }
        placeLanguages = found.languages
        val weights = found.packs.fold(Scoring.DEFAULT_WEIGHTS) { weights, pack -> weights + pack.categoryWeights }
        val recent = try {
            visits.recent()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Novelty is a nicety: a full disk must not stop the plan.
            RecentVisits(emptySet())
        }
        val scoring = Scoring(weights, language = found.languages.first(), visited = { it in recent })
        // The walk at its longest, and the time at its stops, on the clocks of where it starts.
        val zone = found.packs.firstOrNull { planned.start in it.area }?.let { zoneOf(it.timezone) } ?: clock.zone
        val from = ZonedDateTime.now(clock).withZoneSameInstant(zone)
        val until = from.plusSeconds((baseline.durationSeconds * (1 + detour)).toLong() + STOPS_MARGIN_SECONDS)
        // Every park found counts, also one whose place lies outside the corridor.
        val closed = withContext(compute) { closedParks(found.batch.places, from, until) }
        val grounds = closed.mapNotNull { it.park }.distinct()
        val directRoute = directWalk(planned, grounds)
        val corridor = Corridor.forBudget(planned.start, planned.end, directRoute.lengthMeters * (1 + detour), circuity)
        val onTheWay = if (directRoute === baseline) near else directRoute.path.boundsWidenedBy(WanderPlanner.ON_THE_WAY_METERS)
        val (candidates, stones) = withContext(compute) {
            val reachable = found.batch.places.filter { it.position in corridor || (onTheWay != null && it.position in onTheWay) }
            // Merged first: the category of a place two sources know is the merged one's. Then the
            // stones of one address become one place (they are never stops, see the planner). With
            // parks switched off, no walk is led into a park for being one.
            val places = bundle(dedupe(reachable, scoring::score)).filter { it.category !in hidden }
                .map { Candidate(if (Category.Park in hidden) it.copy(park = null) else it) }
            val stretches = if (Category.Tree in hidden) emptyList() else TreeStretches.find(found.batch.trees, found::credit)
            // A stone is drawn where the walk passes it, also on the ground of a closed park the
            // walk still runs through: the stones are taken before such parks are left out.
            withoutClosedParks(places + stretches, closed) to places.map { it.poi }.filter { it.isStone }
        }
        // Measuring every place against the whole walk takes a while on a long one.
        val plan = withContext(compute) {
            planner.plan(planned.start, planned.end, directRoute, detour, candidates, scoring::score, circuity, closed = grounds)
        }
        val note = when {
            plan.stops.isNotEmpty() || detour <= 0.0 -> null
            found.failed.isNotEmpty() -> RouteNote.PlacesFailed
            else -> RouteNote.NoPlaces
        }
        val walk = Walk(
            plan = plan,
            end = planned.end,
            detour = detour,
            score = scoring::score,
            circuity = circuity,
            others = candidates.map { it.poi }.filterNot { it.isStone } + stones,
            languages = found.languages,
            closed = grounds,
        )
        return Wandered(walk, note)
    }

    /**
     * The direct walk of [planned], or where it runs through one of the [closed] parks, the
     * router's walk around them ([ringsToAvoid]). That walk is asked once for each set of parks
     * it keeps out of: moving the slider asks again only where the detour changes which parks may
     * close while the walk takes. Where the router finds none, the direct walk stays. Where it
     * cannot be reached, the direct walk stays for this walk only: the next plan, or a retry, asks
     * again.
     */
    private suspend fun directWalk(planned: Planned, closed: List<ParkArea>): Route {
        val direct = listOf(Waypoint(planned.start), Waypoint(planned.end))
        val rings = withContext(compute) { ringsToAvoid(planned.baseline, closed, direct) }
        if (rings.isEmpty()) return planned.baseline
        planned.around[rings]?.let { return it }
        val around = try {
            router.around(direct, rings) ?: planned.baseline
        } catch (_: RoutingException) {
            return planned.baseline
        }
        planned.around[rings] = around
        return around
    }

    private class Planned(val start: LatLon, val end: LatLon, val baseline: Route) {
        /** The direct walk around the rings it would run through, by those rings ([directWalk]). */
        val around = mutableMapOf<List<List<LatLon>>, Route>()

        /**
         * The direct walk the last walk was planned on: at night maybe the way around a closed
         * park. The map shows it, dashed, while the walk is planned again.
         */
        var direct: Route = baseline
    }

    /** A [walk] and, if it has no stops although a detour was asked for, why. */
    private class Wandered(val walk: Walk, val note: RouteNote?)

    /**
     * The current position as the start, if it is precise: only with the precise permission
     * and a fix within [START_ACCURACY_METERS]. Without the permission, or with the approximate
     * one, asks once (the system then offers precise) and returns null; the answer plans again.
     * With the precise permission, a balanced fix that is missing or rough is followed by one
     * precise ask, unless the balanced ask ran out of time (Play services is not answering).
     * Without a position, or with a rough one, the start field opens. If the phone's location
     * is off or Play services is missing, the start field opens at once, without asking.
     */
    private suspend fun locate(): LatLon? {
        val access = local.value.locationAccess
        if (access != LocationAccess.Granted) {
            if (askedForLocation) {
                if (access == LocationAccess.Approximate) roughStart() else noStart()
            } else {
                local.update { it.copy(route = RouteState.Locating, askForLocation = true) }
            }
            return null
        }
        // A recent rough fix is no reason to give up: a fresh one may be better.
        recentFix()?.takeIf { it.isPrecise() }?.let { return it.position }
        if (locationSource.readiness() != LocationReadiness.Ready) {
            noStart()
            return null
        }
        local.update { it.copy(route = RouteState.Locating) }
        val balancedAsk = askFor(precise = false)
        val balanced = balancedAsk.fix
        // Balanced accuracy is cell-level where no Wi-Fi is near: one GPS fix may still find the start.
        val precise = if (!balancedAsk.timedOut && (balanced == null || !balanced.isPrecise())) askFor(precise = true).fix else null
        // The better of the two: a high-accuracy ask can answer with a network fix too.
        val fix = listOfNotNull(precise, balanced).minByOrNull { it.accuracyMeters ?: 0f }
        if (fix == null) {
            noStart()
            return null
        }
        remember(fix)
        if (!fix.isPrecise()) {
            roughStart()
            return null
        }
        return fix.position
    }

    /** What [askFor] got: a fix or none, and whether the source ran out of time. */
    private class Answer(val fix: Fix?, val timedOut: Boolean = false)

    /** One position from the source within its time limit; none when there is none or the source fails. */
    private suspend fun askFor(precise: Boolean): Answer = try {
        // The block answers with a fix or null; no answer at all is the time limit.
        val answered = withTimeoutOrNull(if (precise) PRECISE_LOCATE_TIMEOUT_MS else LOCATE_TIMEOUT_MS) { Answer(locationSource.current(precise)) }
        answered ?: Answer(null, timedOut = true)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Whatever the source throws, the walker has no position from it.
        Answer(null)
    }

    /** A fix without an accuracy counts as good. */
    private fun Fix.isPrecise(): Boolean = (accuracyMeters ?: 0f) <= START_ACCURACY_METERS

    private fun noStart() {
        local.update { it.copy(route = RouteState.Failed(RouteFailure.NoStart), startFieldShown = true) }
    }

    private fun roughStart() {
        local.update { it.copy(route = RouteState.Failed(RouteFailure.RoughStart), startFieldShown = true) }
    }

    private sealed interface SearchCommand {
        data class Query(val text: String) : SearchCommand

        /** The search key in [field]: look up [text] now and pick the first place. */
        data class Submit(val field: PlanField, val text: String) : SearchCommand

        data object Stop : SearchCommand
    }

    internal companion object {
        /** Typing pauses this long before a search goes out (Photon asks to be fair). */
        const val SEARCH_DEBOUNCE_MS = 300L
        const val MIN_QUERY_LENGTH = 2

        /** Below this zoom the map center says little about where the user is looking. */
        const val SEARCH_BIAS_MIN_ZOOM = 9.0
        const val LOCATE_TIMEOUT_MS = 15_000L

        /** The one precise ask after a missing or rough balanced fix; a little over the source's own limit. */
        const val PRECISE_LOCATE_TIMEOUT_MS = 18_000L

        /** A position less accurate than this (in meters) is not where a walk should start. */
        const val START_ACCURACY_METERS = 200f

        /** A position older than this is not where the walker is: not a start, not shown. */
        const val FIX_MAX_AGE_MS = 120_000L
        const val STOP_TIMEOUT_MS = 5_000L
        private val NO_STONES = RouteStones(null, emptyList())

        /** The slider re-plans once it has rested this long (docs/SPEC.md, flow A). */
        const val REPLAN_DEBOUNCE_MS = 400L
    }
}

private fun RoutingException.Reason.toFailure(): RouteFailure = when (this) {
    RoutingException.Reason.NoRoute -> RouteFailure.NoRoute
    RoutingException.Reason.TooFar -> RouteFailure.TooFar
    RoutingException.Reason.Unavailable -> RouteFailure.Unavailable
}

/** The time zone a city pack names, or null for a name the phone does not know. */
private fun zoneOf(id: String): ZoneId? = try {
    ZoneId.of(id)
} catch (_: DateTimeException) {
    null
}
