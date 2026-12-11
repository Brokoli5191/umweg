package app.brokoli5191.umweg.feature.navigate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brokoli5191.umweg.core.data.places.PlaceCatalog
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.wander.nav.shownOn
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.isStone
import app.brokoli5191.umweg.core.wander.poi.stonesOnRoute
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The navigation screen over the app's [NavigationSession]: the session walks, this adds what
 * only the screen needs (the map following the walker, the eye toggle, the open sheet) and
 * fills in the details of the stop being passed, so the card has its picture.
 *
 * @param wallClock the time of day, for the arrival time.
 * @param compute runs the work that takes a while: finding the stumbling stones on the route.
 */
class NavigateViewModel(
    private val session: NavigationSession,
    private val places: PlaceCatalog,
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel(), NavigateActions {
    private data class Local(
        val showOthers: Boolean = false,
        val following: Boolean = true,
        val selected: Poi? = null,
        /** The details of [selected] are being looked up. */
        val selectedLoading: Boolean = false,
        /** Stops with their details looked up, by id. */
        val complete: Map<String, Poi> = emptyMap(),
    )

    private val local = MutableStateFlow(Local())
    private var detailsJob: Job? = null

    /** Counts the details lookups, so one that was replaced does not end the loading of the next. */
    private var detailsRequest = 0

    /** The stumbling [stones] found on [route], the path they were looked for on (null: none looked for yet). */
    private class RouteStones(val route: List<LatLon>?, val stones: List<Poi>)

    /**
     * The stumbling stones on the route, found once per route (a re-route is another one) off the
     * main thread. It starts with none, so the screen does not wait for the first search, and
     * each result says which route it is for: the screen uses it only while that route is the
     * current one.
     */
    private val stones: Flow<RouteStones> = session.state
        .map { (it as? NavigationState.Walking)?.let { walking -> walking.walk.others to walking.route.path } }
        .distinctUntilChanged { a, b -> a?.first === b?.first && a?.second === b?.second }
        .map { found -> if (found == null) NO_STONES else RouteStones(found.second, stonesOnRoute(found.first, found.second)) }
        .flowOn(compute)
        .onStart { emit(NO_STONES) }

    val state: StateFlow<NavigateUiState> = combine(session.state, local, stones, ::uiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), uiState(session.state.value, local.value, NO_STONES))

    init {
        // A new walk starts with a clean screen.
        viewModelScope.launch {
            session.state.map { it.walk }.distinctUntilChanged().collect { local.value = Local() }
        }
        // The card shows a picture only with its license known: look up the stop being passed.
        viewModelScope.launch {
            session.state.map { (it as? NavigationState.Walking)?.near?.firstOrNull()?.poi }.distinctUntilChanged().collect { poi ->
                if (poi != null && poi.id !in local.value.complete) {
                    launch { complete(poi)?.let { done -> local.update { it.copy(complete = it.complete + (done.id to done)) } } }
                }
            }
        }
    }

    /** Whether the screen is in front; the session then leaves the passing places to it. */
    fun onVisibleChange(visible: Boolean) {
        session.uiVisible.value = visible
    }

    override fun onEnd() = session.end()

    override fun onShowOthersChange(show: Boolean) = local.update { it.copy(showOthers = show) }

    override fun onFollowChange(follow: Boolean) = local.update { it.copy(following = follow) }

    override fun onStopClick(id: String) {
        val walk = session.state.value.walk ?: return
        // The map and the rail draw the stops of this route, the ones left behind by re-routing, and the
        // places off the route; a stop the new plan dropped is among the last.
        val walking = session.state.value as? NavigationState.Walking
        val known = walking?.stops.orEmpty() + walking?.behind.orEmpty() + walk.plan.stops
        val poi = (known.map { it.poi } + walk.others).firstOrNull { it.id == id } ?: return
        local.update { it.copy(selected = it.complete[id] ?: poi, selectedLoading = id !in it.complete) }
        // Counted before the old lookup is cancelled: on the immediate main dispatcher its end
        // can run inside cancel(), and must then see that it was replaced.
        val request = ++detailsRequest
        if (id in local.value.complete) return
        detailsJob?.cancel()
        detailsJob = viewModelScope.launch {
            try {
                val done = complete(poi) ?: return@launch
                local.update { it.copy(complete = it.complete + (id to done), selected = if (it.selected?.id == id) done else it.selected) }
            } finally {
                if (request == detailsRequest) local.update { it.copy(selectedLoading = false) }
            }
        }
    }

    override fun onStopDismiss() {
        detailsJob?.cancel()
        local.update { it.copy(selected = null, selectedLoading = false) }
    }

    private suspend fun complete(poi: Poi): Poi? {
        val walk = session.state.value.walk ?: return null
        return try {
            places.details(poi, walk.languages)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The card and the sheet show what is known.
            null
        }
    }

    private fun uiState(navigation: NavigationState, local: Local, found: RouteStones): NavigateUiState = when (navigation) {
        NavigationState.Idle -> NavigateUiState(selected = local.selected, selectedLoading = local.selectedLoading)
        is NavigationState.Arrived -> NavigateUiState(
            route = navigation.walk.plan.route.path,
            destination = navigation.walk.end,
            arrived = true,
            reachedCount = navigation.reached.size,
            following = local.following,
            selected = local.selected,
            selectedLoading = local.selectedLoading,
            walk = navigation.walk,
        )
        is NavigationState.Walking -> {
            val progress = navigation.progress
            val stonesOnRoute = if (found.route === navigation.route.path) found.stones else emptyList()
            val remainingSeconds = progress?.remainingSeconds ?: navigation.route.durationSeconds
            // Stops already on the rail, from this route or one left behind, are not "others".
            val onRoute = (navigation.stops + navigation.behind).map { it.poi.id }.toSet()
            // The rail is the whole walk: the routes left by re-routing, then this one.
            val behind = navigation.behindMeters
            val total = behind + navigation.pathMeters
            NavigateUiState(
                route = navigation.route.path,
                destination = navigation.walk.end,
                position = navigation.fix,
                next = progress?.shownOn(navigation.route),
                rerouting = navigation.rerouting,
                stops = navigation.behind.map { RailStop(it.poi, share(it.alongMeters, total), reached = true) } +
                    navigation.stops.map { RailStop(it.poi, share(behind + it.alongMeters, total), it.poi.id in navigation.reached) },
                walked = share(behind + (progress?.alongMeters ?: 0.0), total),
                remainingMeters = progress?.remainingMeters ?: navigation.route.lengthMeters,
                remainingSeconds = remainingSeconds,
                arrivalMillis = wallClock() + (remainingSeconds * 1_000).roundToLong(),
                extra = when {
                    navigation.walk.plan.extraSeconds < DIRECT_BELOW_SECONDS -> ExtraTime.Direct
                    navigation.extraSeconds >= DIRECT_BELOW_SECONDS -> ExtraTime.Left(navigation.extraSeconds)
                    // Walked only when every stop was: a re-route may have dropped the ones left.
                    navigation.walk.plan.stops.all { it.poi.id in navigation.reached } -> ExtraTime.Done
                    else -> ExtraTime.Direct
                },
                passing = navigation.near.firstOrNull()?.poi?.let { local.complete[it.id] ?: it },
                // The stones on the route are always drawn; the eye adds the other places, never a stone off the route.
                others = (stonesOnRoute + if (local.showOthers) navigation.walk.others.filter { !it.isStone } else emptyList())
                    .filter { it.id !in onRoute },
                showOthers = local.showOthers,
                following = local.following,
                selected = local.selected,
                selectedLoading = local.selectedLoading,
                reachedCount = navigation.reached.size,
                walk = navigation.walk,
            )
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        private val NO_STONES = RouteStones(null, emptyList())

        /** Less extra time than this is no detour, as on the plan screen. */
        const val DIRECT_BELOW_SECONDS = 30.0

        fun share(meters: Double, of: Double): Float = if (of <= 0.0) 0f else (meters / of).toFloat().coerceIn(0f, 1f)
    }
}

/** The walk a state belongs to, if any. */
internal val NavigationState.walk: Walk?
    get() = when (this) {
        NavigationState.Idle -> null
        is NavigationState.Walking -> walk
        is NavigationState.Arrived -> walk
    }
