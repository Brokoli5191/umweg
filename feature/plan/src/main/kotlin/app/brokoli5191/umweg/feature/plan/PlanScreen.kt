package app.brokoli5191.umweg.feature.plan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.design.component.InkButton
import app.brokoli5191.umweg.core.design.component.InkTextField
import app.brokoli5191.umweg.core.design.format.Formats
import app.brokoli5191.umweg.core.design.format.UnitSystem
import app.brokoli5191.umweg.core.design.format.rememberSystemLocale
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.glyph.GlyphIcon
import app.brokoli5191.umweg.core.design.map.MapOverlay
import app.brokoli5191.umweg.core.design.map.MapPosition
import app.brokoli5191.umweg.core.design.map.MapStop
import app.brokoli5191.umweg.core.design.map.UmwegMap
import app.brokoli5191.umweg.core.design.map.rememberUmwegMapState
import app.brokoli5191.umweg.core.design.stop.StopSheet
import app.brokoli5191.umweg.core.design.stop.glyph
import app.brokoli5191.umweg.core.design.stop.title
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.text.Wordmark
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import kotlinx.coroutines.flow.drop

/**
 * Flow A, "Plan", wired to its [PlanViewModel]: asks for the location permission when a
 * route needs the position, and checks it again whenever the screen comes back.
 *
 * @param onStart the start button was tapped: sets off on the planned walk.
 * @param onSettings the gear was tapped: opens the settings.
 */
@Composable
fun PlanRoute(viewModel: PlanViewModel, onStart: (Walk) -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        // The real state, not the answer: an interrupted request answers with nothing while a grant still holds.
        viewModel.onLocationPermissionResult(context.locationAccess())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onLocationAccessChecked(context.locationAccess())
    }
    LaunchedEffect(state.askForLocation) {
        if (state.askForLocation) {
            viewModel.onLocationAskShown()
            permission.launch(LocationPermissions)
        }
    }
    PlanScreen(state, viewModel, onStart = { viewModel.walk?.let(onStart) }, onSettings = onSettings, modifier = modifier)
}

/**
 * Flow A, "Plan": the full-screen map with the wordmark, the "+" and settings buttons and the
 * search field on top; once there is a destination, the detour control, the route summary and
 * the start button below.
 */
@Composable
fun PlanScreen(state: PlanUiState, actions: PlanActions, onStart: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val mapState = rememberUmwegMapState()
    var headerHeight by remember { mutableIntStateOf(0) }
    var panelHeight by remember { mutableIntStateOf(0) }
    val panelShown = state.destination != null && state.editing == null
    val ready = state.route as? RouteState.Ready
    val stops = state.stops.map { MapStop(it.id, it.position, it.category.glyph, it.title()) }
    val overlay = MapOverlay(
        route = ready?.route?.path.orEmpty(),
        baseline = state.baseline,
        start = state.start?.position,
        destination = state.destination?.position,
        position = state.position?.let { MapPosition(it.position, it.bearing) },
        stops = stops,
    )

    // The camera follows the plan: the destination when it is picked, the whole route when it
    // arrives, and the position once, when the screen opens without a plan.
    LaunchedEffect(ready?.route) {
        ready?.route?.path?.let(mapState::showAll)
    }
    LaunchedEffect(state.destination) {
        if (state.route !is RouteState.Ready) state.destination?.let { mapState.center(it.position) }
    }
    var centeredOnPosition by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.position != null) {
        val fix = state.position ?: return@LaunchedEffect
        if (!centeredOnPosition && state.destination == null) mapState.center(fix.position)
        centeredOnPosition = true
    }
    LaunchedEffect(mapState.camera) {
        mapState.camera?.let { actions.onMapMoved(it.center, it.zoom) }
    }

    val focusManager = LocalFocusManager.current
    BackHandler(enabled = state.editing != null) {
        focusManager.clearFocus()
        actions.onEditingChange(null)
    }

    val density = LocalDensity.current
    val contentPadding = with(density) {
        PaddingValues(top = headerHeight.toDp(), bottom = if (panelShown) panelHeight.toDp() else 0.dp)
    }
    BoxWithConstraints(modifier.fillMaxSize().background(colors.paper)) {
        UmwegMap(
            Modifier.fillMaxSize(),
            state = mapState,
            overlay = overlay,
            contentPadding = contentPadding,
            onStopClick = actions::onStopClick,
        )
        // The suggestions end above the keyboard while it is open (the screen does not resize
        // for it), else above the map's attribution, which stays readable (docs/SPEC.md, section 3).
        // The attribution sits under the keyboard while that is open. The keyboard's inset
        // includes the navigation bar's height.
        val bottomBar = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()
        val keyboard = with(density) { WindowInsets.ime.getBottom(density).toDp() }
        val bottomReserve = if (keyboard > 0.dp) keyboard else bottomBar + AttributionClearance
        val suggestionsRoom = max(maxHeight - with(density) { headerHeight.toDp() } - bottomReserve, MinSuggestionsHeight)
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth()) {
            PlanHeader(state, actions, onSettings, Modifier.onSizeChanged { headerHeight = it.height })
            if (state.editing != null) {
                Suggestions(
                    state = state,
                    onPick = { place ->
                        actions.onPlacePicked(place)
                        focusManager.clearFocus()
                    },
                    maxHeight = suggestionsRoom,
                    // The header's side insets, so the list clears a cutout and the navigation bar in landscape too.
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(horizontal = 12.dp),
                )
            }
        }
        AnimatedVisibility(
            visible = panelShown,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            // At most half the window: with large text the rest scrolls, and the map stays in view.
            PlanPanel(state, actions, onStart, Modifier.testTag(PanelTag).onSizeChanged { panelHeight = it.height }, maxHeight = maxHeight / 2)
        }
    }
    state.selected?.let { StopSheet(it, onDismiss = actions::onStopDismiss) }
}

/**
 * The wordmark with the "+" and settings buttons, the place fields and the "from here" link, on
 * paper that fades into the map.
 */
@Composable
internal fun PlanHeader(state: PlanUiState, actions: PlanActions, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val focusManager = LocalFocusManager.current
    val startFocus = remember { FocusRequester() }
    LaunchedEffect(state.startFieldShown, state.editing) {
        if (state.startFieldShown && state.editing == PlanField.Start) startFocus.requestFocus()
    }
    // The fields own what is being typed; the view model hears every change and, when it sets
    // a query itself (a picked place, a cleared field), bumps the revision for the fields.
    val destinationText = rememberTextFieldState(state.destinationQuery)
    val startText = rememberTextFieldState(state.startQuery)
    LaunchedEffect(state.queryRevision) {
        if (destinationText.text.toString() != state.destinationQuery) destinationText.setTextAndPlaceCursorAtEnd(state.destinationQuery)
        if (startText.text.toString() != state.startQuery) startText.setTextAndPlaceCursorAtEnd(state.startQuery)
    }
    ReportTyping(destinationText, PlanField.Destination, actions)
    ReportTyping(startText, PlanField.Start, actions)
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to colors.paper, 0.8f to colors.paper, 1f to colors.paper.copy(alpha = 0f)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 20.dp, end = 8.dp, bottom = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wordmark(Modifier.padding(vertical = 8.dp))
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = {
                    focusManager.clearFocus()
                    actions.onNewPlan()
                },
            ) {
                GlyphIcon(Glyph.UiPlus, contentDescription = stringResource(R.string.plan_new))
            }
            IconButton(
                onClick = {
                    focusManager.clearFocus()
                    // The suggestions would be left without a field to belong to when the screen comes back.
                    actions.onEditingChange(null)
                    onSettings()
                },
            ) {
                GlyphIcon(Glyph.UiSettings, contentDescription = stringResource(R.string.plan_settings))
            }
        }
        Column(Modifier.padding(end = 12.dp)) {
            PlaceField(
                field = PlanField.Destination,
                text = destinationText,
                placeholder = stringResource(R.string.plan_where_to),
                glyph = Glyph.MarkerDestination,
                actions = actions,
                onSubmit = {
                    if (state.suggestions.isNotEmpty()) {
                        actions.onSubmit(PlanField.Destination)
                        focusManager.clearFocus()
                    }
                },
            )
            if (state.startFieldShown) {
                PlaceField(
                    field = PlanField.Start,
                    text = startText,
                    placeholder = stringResource(R.string.plan_from_my_location),
                    glyph = Glyph.MarkerStart,
                    actions = actions,
                    onSubmit = {
                        if (state.suggestions.isNotEmpty()) {
                            actions.onSubmit(PlanField.Start)
                            focusManager.clearFocus()
                        }
                    },
                    alwaysClearable = true,
                    modifier = Modifier.focusRequester(startFocus),
                )
            } else {
                Text(
                    text = stringResource(R.string.plan_from_here),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClickLabel = stringResource(R.string.plan_change_start), role = Role.Button) { actions.onShowStartField() }
                        .padding(vertical = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.pen,
                )
            }
        }
    }
}

/** Tells [actions] about every change to [text] after the first composition. */
@Composable
private fun ReportTyping(text: TextFieldState, field: PlanField, actions: PlanActions) {
    LaunchedEffect(text, actions) {
        snapshotFlow { text.text.toString() }.drop(1).collect { actions.onQueryChange(field, it) }
    }
}

/** A place field: glyph, ink rule, clear button. Reports focus to [actions]. */
@Composable
private fun PlaceField(
    field: PlanField,
    text: TextFieldState,
    placeholder: String,
    glyph: Glyph,
    actions: PlanActions,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    alwaysClearable: Boolean = false,
) {
    InkTextField(
        state = text,
        placeholder = placeholder,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focus ->
                if (focus.isFocused) actions.onEditingChange(field)
            },
        leading = { GlyphIcon(glyph, contentDescription = null, size = FieldGlyphSize) },
        trailing = if (text.text.isNotEmpty() || alwaysClearable) {
            {
                IconButton(onClick = { actions.onClearField(field) }) {
                    GlyphIcon(Glyph.UiClose, contentDescription = stringResource(R.string.plan_clear), tint = UmwegTheme.colors.inkMuted)
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = KeyboardActionHandler { onSubmit() },
    )
}

/** Places for the field being edited, or what the search has to say. */
@Composable
private fun Suggestions(state: PlanUiState, onPick: (Place) -> Unit, maxHeight: Dp, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val status = when (state.search) {
        SearchStatus.Searching -> R.string.plan_searching.takeIf { state.suggestions.isEmpty() }
        SearchStatus.NoResults -> R.string.plan_search_nothing
        SearchStatus.Failed -> R.string.plan_search_failed
        SearchStatus.Idle -> null
    }
    if (state.suggestions.isEmpty() && status == null) return
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier
            .testTag(SuggestionsTag)
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .clip(shape)
            .background(colors.paperRaised)
            .border(1.dp, colors.hairline, shape),
    ) {
        if (status != null) {
            Text(
                text = stringResource(status),
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkMuted,
            )
        }
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 340.dp)) {
            items(state.suggestions, key = { it.id }) { place ->
                SuggestionRow(place, onClick = { onPick(place) })
            }
        }
    }
}

@Composable
private fun SuggestionRow(place: Place, onClick: () -> Unit) {
    val colors = UmwegTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        // Two lines: with a large font the first words alone may be the same for several places.
        Text(place.name, style = MaterialTheme.typography.bodyLarge, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (place.address.isNotEmpty()) {
            Text(
                text = place.address.joinToString(", "),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The bottom panel: the detour question, the detour control, the route summary and the start
 * button. It is at most [maxHeight] tall; what does not fit, with a large font, scrolls.
 */
@Composable
internal fun PlanPanel(state: PlanUiState, actions: PlanActions, onStart: () -> Unit, modifier: Modifier = Modifier, maxHeight: Dp = Dp.Infinity) {
    val colors = UmwegTheme.colors
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .clip(shape)
            .background(colors.paperRaised)
            .border(1.dp, colors.hairline, shape)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)) {
            HandTitle(stringResource(R.string.plan_detour_heading))
            DetourControl(state.detourStop, actions::onDetourChange, Modifier.padding(top = 4.dp))
            // The walk being planned again is not the one the start button would start.
            RouteSummary(state.route, state.replanning, canRetry(state), actions::onRetry, onStart, Modifier.padding(top = 8.dp))
        }
    }
}

/** A failure the same request may get past: a router that did not answer, a position that did not come. */
internal fun canRetry(state: PlanUiState): Boolean {
    val reason = (state.route as? RouteState.Failed)?.reason
    val granted = state.locationAccess == LocationAccess.Granted
    return reason == RouteFailure.Unavailable || (granted && (reason == RouteFailure.NoStart || reason == RouteFailure.RoughStart))
}

/**
 * "3,4 km · 41 Min. · direkt" and the start button, with a note below, in the full width, when a
 * detour has no stops, or what keeps the route from being there. While [replanning], the last
 * plan's numbers stay, faded.
 */
@Composable
private fun RouteSummary(
    route: RouteState,
    replanning: Boolean,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = UmwegTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val units = UnitSystem.forDevice(locale, rememberSystemLocale())
    val style = MaterialTheme.typography.bodyLarge
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (route) {
                    RouteState.Idle -> Unit
                    RouteState.Locating -> Text(stringResource(R.string.plan_locating), style = style, color = colors.inkMuted)
                    RouteState.Planning -> Text(stringResource(R.string.plan_planning), style = style, color = colors.inkMuted)
                    is RouteState.Ready -> {
                        val extra = if (route.extraSeconds < DIRECT_BELOW_SECONDS) {
                            stringResource(R.string.detour_direct)
                        } else {
                            stringResource(R.string.plan_extra, Formats.duration(route.extraSeconds, locale))
                        }
                        Text(
                            text = stringResource(
                                R.string.plan_summary,
                                Formats.distance(route.route.lengthMeters, locale, units),
                                Formats.duration(route.route.durationSeconds, locale),
                                extra,
                            ),
                            modifier = Modifier.padding(vertical = 4.dp),
                            style = style,
                            color = if (replanning) colors.inkMuted else colors.ink,
                        )
                    }
                    is RouteState.Failed -> {
                        Text(stringResource(route.reason.message), Modifier.weight(1f), style = style, color = colors.ink)
                        if (canRetry) {
                            Spacer(Modifier.width(12.dp))
                            InkButton(stringResource(R.string.plan_retry), onClick = onRetry, seed = RETRY_SEED)
                        }
                    }
                }
            }
            if (route is RouteState.Ready) {
                Spacer(Modifier.width(12.dp))
                InkButton(stringResource(R.string.plan_start), onClick = onStart, seed = START_SEED, enabled = !replanning)
            }
        }
        val note = (route as? RouteState.Ready)?.note
        if (note != null) {
            Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(stringResource(note.message), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
                if (note == RouteNote.PlacesFailed) {
                    InkButton(stringResource(R.string.plan_retry), onClick = onRetry, seed = RETRY_SEED, modifier = Modifier.padding(top = 8.dp), enabled = !replanning)
                }
            }
        }
    }
}

private val RouteFailure.message: Int
    get() = when (this) {
        RouteFailure.NoStart -> R.string.plan_failed_no_start
        RouteFailure.RoughStart -> R.string.plan_failed_rough_start
        RouteFailure.NoRoute -> R.string.plan_failed_no_route
        RouteFailure.TooFar -> R.string.plan_failed_too_far
        RouteFailure.Unavailable -> R.string.plan_failed_unavailable
        RouteFailure.AlreadyThere -> R.string.plan_failed_already_there
    }

private val RouteNote.message: Int
    get() = when (this) {
        RouteNote.PlacesFailed -> R.string.plan_note_places_failed
        RouteNote.TooLong -> R.string.plan_note_too_long
        RouteNote.NoPlaces -> R.string.plan_note_no_places
    }

/** Less extra time than this reads as "direct". */
private const val DIRECT_BELOW_SECONDS = 30.0
private const val RETRY_SEED = 11
private const val START_SEED = 5
private val FieldGlyphSize = 24.dp

/**
 * What the suggestions leave free at the bottom for the map's attribution: two lines at the largest
 * size it takes, the gap it keeps from the edge, and some air. The navigation bar comes on top.
 */
private val AttributionClearance = 64.dp

/** Test tags of the suggestions' card and of the bottom panel. */
internal const val SuggestionsTag = "plan-suggestions"
internal const val PanelTag = "plan-panel"

/** The suggestions are at least this tall, even where the screen leaves them less. */
private val MinSuggestionsHeight = 56.dp

private val LocationPermissions = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/** The precise permission is Granted; the coarse one alone, which the user may choose on Android 12 and up, is Approximate. */
internal fun accessOf(fine: Boolean, coarse: Boolean): LocationAccess = when {
    fine -> LocationAccess.Granted
    coarse -> LocationAccess.Approximate
    else -> LocationAccess.NotGranted
}

private fun Context.locationAccess(): LocationAccess = accessOf(
    fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED,
    coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED,
)
