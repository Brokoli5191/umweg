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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.min
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.design.component.InkButton
import app.brokoli5191.umweg.core.design.component.InkFocusRingOutset
import app.brokoli5191.umweg.core.design.component.InkTextField
import app.brokoli5191.umweg.core.design.component.SkeletonBlock
import app.brokoli5191.umweg.core.design.component.SkeletonLine
import app.brokoli5191.umweg.core.design.component.rememberSkeletonShown
import app.brokoli5191.umweg.core.design.component.skeletonStatus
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
import app.brokoli5191.umweg.core.design.text.DataText
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.text.PartsText
import app.brokoli5191.umweg.core.design.text.Wordmark
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Poi
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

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
    // Where the fields begin in the header of the column at the side, in px.
    var destinationTop by remember { mutableIntStateOf(0) }
    var startTop by remember { mutableIntStateOf(0) }
    val panelShown = state.destination != null && state.editing == null
    val ready = state.route as? RouteState.Ready
    val resources = LocalResources.current
    val overlay = planOverlay(state) { it.title(resources) }

    // The camera follows the plan: the destination when it is picked, the whole route each time
    // one comes (the pen then draws it, once the camera is at rest), and the position once, when
    // the screen opens without a plan.
    LaunchedEffect(state.routeRevision) {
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
    val layoutDirection = LocalLayoutDirection.current
    // A traversal group: screen readers go by where things are, each row from the start edge, but at
    // the window's root Compose takes the left edge for the start, whatever the language. A group it
    // sorts in the screen's own direction.
    BoxWithConstraints(modifier.fillMaxSize().background(colors.paper).semantics { isTraversalGroup = true }) {
        // A window on its side is too short for the header and the panel one above the other:
        // they stand in one column at the start side, and the map keeps the rest.
        val compact = maxWidth > maxHeight && maxHeight < CompactHeight
        val startInset = WindowInsets.safeDrawing.asPaddingValues().calculateStartPadding(layoutDirection)
        // The column's width is also the map's start padding: the camera and the attribution keep to the rest.
        val columnWidth = sideColumnWidth(maxWidth, startInset)
        val contentPadding = when {
            compact -> PaddingValues(start = columnWidth)
            else -> with(density) { PaddingValues(top = headerHeight.toDp(), bottom = if (panelShown) panelHeight.toDp() else 0.dp) }
        }
        UmwegMap(
            Modifier.fillMaxSize(),
            state = mapState,
            overlay = overlay,
            contentPadding = contentPadding,
            onStopClick = actions::onStopClick,
        )
        // The suggestions end above the keyboard while it is open (the layout does not resize
        // for it: the window only reports the keyboard as an inset), else above the map's
        // attribution, which stays readable (docs/SPEC.md, section 3).
        // The attribution sits under the keyboard while that is open. The keyboard's inset
        // includes the navigation bar's height. In the column at the side the attribution is
        // beside the suggestions, not under them, and the status bar above them: the column
        // starts below it, the header there does not hold it.
        val bottomBar = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()
        val keyboard = with(density) { WindowInsets.ime.getBottom(density).toDp() }
        val bottomReserve = suggestionsBottomReserve(keyboard, bottomBar + if (compact) 0.dp else AttributionClearance)
        val top = if (compact) WindowInsets.safeDrawing.getTop(density) else 0
        // With the keyboard open, or opening, over the column at the side, the column scrolls the
        // field being edited to its top, and what is above that field leaves its room to the
        // suggestions (see Suggestions), until the keyboard is down again.
        val keyboardTarget = WindowInsets.imeAnimationTarget.getBottom(density)
        val overKeyboard = compact && state.editing != null && (keyboardTarget > 0 || keyboard > 0.dp)
        val editedFieldTop = if (state.editing == PlanField.Start) startTop else destinationTop
        val scrolledAway = if (overKeyboard) editedFieldTop else 0
        val suggestionsRoom = max(maxHeight - with(density) { (top + headerHeight - scrolledAway).toDp() } - bottomReserve, MinSuggestionsHeight)
        val onPick = { place: Place ->
            actions.onPlacePicked(place)
            focusManager.clearFocus()
        }
        if (compact) {
            val summaryShown = panelShown && state.editing == null
            val hairline = colors.hairline
            Column(
                Modifier
                    .align(Alignment.TopStart)
                    .testTag(PlanColumnTag)
                    .width(columnWidth)
                    .fillMaxHeight()
                    .background(colors.paper)
                    // Over what the column draws, so that the fades at its top and bottom do not cover it.
                    .drawWithContent {
                        drawContent()
                        // At the column's end, beside the map, in either direction.
                        val stroke = 1.dp.toPx()
                        val x = if (layoutDirection == LayoutDirection.Ltr) size.width - stroke / 2 else stroke / 2
                        drawLine(hairline, Offset(x, 0f), Offset(x, size.height), stroke)
                    }
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start + WindowInsetsSides.Bottom)),
            ) {
                // The header scrolls with the rest, so that the summary at the bottom keeps its room at a large font.
                // While a field is edited the column may scroll on its own (see Suggestions): after that it starts at the top again.
                // That scroll is not kept for a screen that comes back: it comes back with no field edited.
                val scroll = if (state.editing != null) remember { ScrollState(0) } else rememberScrollState()
                // As the keyboard goes down, the column follows it back to its top, rather than jump there at once.
                val keyboardInsets = WindowInsets.ime
                val closing = state.editing != null && keyboardTarget == 0
                LaunchedEffect(scroll, closing) {
                    val opened = keyboardInsets.getBottom(density)
                    if (!closing || opened == 0) return@LaunchedEffect
                    val from = scroll.value
                    snapshotFlow { keyboardInsets.getBottom(density) }.collect { scroll.scrollTo(from * it / opened) }
                }
                // Only the panel's body ends with the room; the suggestions end at the last row.
                val endRoom = if (state.editing == null && panelShown) PanelEndRoom else 0.dp
                Column(Modifier.weight(1f).scrollEdgeFade(scroll, colors.paper, colors.hairline, endRoom).verticalScroll(scroll).holdingScroll(scroll, overKeyboard)) {
                    PlanHeader(
                        state, actions, onSettings, Modifier.onSizeChanged { headerHeight = it.height }, compact = true,
                        onFieldTop = { field, y -> if (field == PlanField.Start) startTop = y else destinationTop = y },
                    )
                    if (state.editing != null) {
                        // Into view once the keyboard is where it goes: while it slides in, the column is still taller.
                        val keyboardSettled = WindowInsets.ime.getBottom(density) == keyboardTarget
                        Suggestions(
                            state, onPick, maxHeight = suggestionsRoom, modifier = Modifier.padding(horizontal = 12.dp),
                            fill = overKeyboard,
                            inViewAbove = if (overKeyboard && keyboardTarget > 0) headerHeight - editedFieldTop else null,
                            keyboardSettled = keyboardSettled,
                        )
                    } else if (panelShown) {
                        PanelBody(state, actions, Modifier.testTag(PanelTag).padding(start = PanelPadding, end = PanelPadding, bottom = PanelEndRoom))
                    }
                }
                if (summaryShown) {
                    PanelSummary(state, actions, onStart, Modifier.padding(start = PanelPadding, end = PanelPadding, top = 8.dp, bottom = 12.dp))
                }
            }
        } else {
            Column(Modifier.align(Alignment.TopStart).fillMaxWidth()) {
                PlanHeader(state, actions, onSettings, Modifier.onSizeChanged { headerHeight = it.height })
                if (state.editing != null) {
                    Suggestions(
                        state = state,
                        onPick = onPick,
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
                PlanPanel(
                    state, actions, onStart, Modifier.testTag(PanelTag).onSizeChanged { panelHeight = it.height },
                    maxHeight = planPanelMaxHeight(maxHeight, state),
                    room = maxHeight - with(density) { headerHeight.toDp() } - AttributionUnderHeader,
                )
            }
        }
    }
    state.selected?.let { StopSheet(it, onDismiss = actions::onStopDismiss, loading = state.selectedLoading) }
}

/**
 * The wordmark with the "+" and settings buttons, the place fields and the "from here" link, on
 * paper that fades into the map. In the [compact] layout it is part of the column at the side,
 * which has the paper and the insets.
 *
 * @param onFieldTop where a field begins in the header, in px, each time it is placed.
 */
@Composable
internal fun PlanHeader(
    state: PlanUiState,
    actions: PlanActions,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onFieldTop: (PlanField, Int) -> Unit = { _, _ -> },
) {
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
    // The header is placed before its fields, so a field placed finds it there.
    val header = remember { object { var coordinates: LayoutCoordinates? = null } }
    fun Modifier.reportingTop(field: PlanField) = onPlaced { placed ->
        header.coordinates?.let { onFieldTop(field, it.localPositionOf(placed, Offset.Zero).y.roundToInt()) }
    }
    Column(
        modifier
            .onPlaced { header.coordinates = it }
            .fillMaxWidth()
            .then(
                if (compact) {
                    Modifier
                } else {
                    Modifier
                        .background(Brush.verticalGradient(0f to colors.paper, 0.8f to colors.paper, 1f to colors.paper.copy(alpha = 0f)))
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                },
            )
            .padding(start = 20.dp, end = 8.dp, bottom = if (compact) 8.dp else 20.dp),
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
                modifier = Modifier.reportingTop(PlanField.Destination),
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
                    modifier = Modifier.focusRequester(startFocus).reportingTop(PlanField.Start),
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

/**
 * Places for the field being edited, or what the search has to say.
 *
 * @param fill the card is [maxHeight] tall whatever it says, so that it stays put while the field changes.
 * @param inViewAbove when the card comes, when this stops being null, or when the field being edited
 *   changes, the card is scrolled into view with this many px above it, that field, once
 *   [keyboardSettled]. Not again while it stays: the column may have been scrolled away since.
 * @param keyboardSettled the keyboard is where it goes, not on its way there.
 */
@Composable
private fun Suggestions(
    state: PlanUiState,
    onPick: (Place) -> Unit,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    inViewAbove: Int? = null,
    keyboardSettled: Boolean = true,
) {
    val colors = UmwegTheme.colors
    val searching = state.search == SearchStatus.Searching && state.suggestions.isEmpty()
    // A first search draws rows to come, a little after it starts; a search with places already
    // listed keeps them until the new ones are there.
    val skeleton = rememberSkeletonShown(searching)
    val result = when (state.search) {
        SearchStatus.NoResults -> R.string.plan_search_nothing
        SearchStatus.Failed -> R.string.plan_search_failed
        SearchStatus.Searching, SearchStatus.Idle -> null
    }
    // What the last search said stays while the next one starts, until its rows to come appear:
    // the panel does not blink out between "Nothing found" and the next answer.
    var lastResult by remember { mutableStateOf<Int?>(null) }
    SideEffect { if (result != null || !searching) lastResult = result }
    val status = when {
        skeleton -> R.string.plan_searching
        result != null -> result
        searching -> lastResult
        else -> null
    }
    if (state.suggestions.isEmpty() && status == null) return
    val inView = remember { BringIntoViewRequester() }
    // Known once the card is laid out; a card that comes again starts without it.
    var size by remember { mutableStateOf(IntSize.Zero) }
    val above by rememberUpdatedState(inViewAbove)
    val settled by rememberUpdatedState(keyboardSettled)
    LaunchedEffect(inViewAbove != null, size == IntSize.Zero, state.editing) {
        if (inViewAbove == null || size == IntSize.Zero) return@LaunchedEffect
        snapshotFlow { settled }.first { it }
        val y = above?.toFloat() ?: return@LaunchedEffect
        inView.bringIntoView(Rect(0f, -y, size.width.toFloat(), size.height.toFloat()))
    }
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier
            .testTag(SuggestionsTag)
            .fillMaxWidth()
            .then(if (fill) Modifier.height(maxHeight) else Modifier.heightIn(max = maxHeight))
            .onSizeChanged { size = it }
            .bringIntoViewRequester(inView)
            .clip(shape)
            .background(colors.paperRaised)
            .border(1.dp, colors.hairline, shape),
    ) {
        if (status != null) {
            // One status node, whether it shows rows to come or a text: what it says changes in
            // place, which a screen reader announces as a change of the live region.
            val text = stringResource(status)
            Box(Modifier.fillMaxWidth().skeletonStatus(text)) {
                if (skeleton) {
                    SuggestionSkeleton()
                } else {
                    Text(
                        text = text,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        // A search that did not answer is a failure, in red ink; "nothing found" is not.
                        color = if (status == R.string.plan_search_failed) colors.error else colors.inkMuted,
                    )
                }
            }
        }
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 340.dp)) {
            items(state.suggestions, key = { it.id }) { place ->
                SuggestionRow(place, onClick = { onPick(place) })
            }
        }
    }
}

/** Rows shaped like suggestions, while the first ones are on their way. */
@Composable
private fun SuggestionSkeleton() {
    Column(Modifier.fillMaxWidth()) {
        for ((first, second) in SkeletonRows) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                SkeletonLine(MaterialTheme.typography.bodyLarge, first)
                SkeletonLine(MaterialTheme.typography.bodyMedium, second)
            }
        }
    }
}

/** The widths of the two lines of each skeleton row: uneven, like names and addresses. */
private val SkeletonRows = listOf(0.62f to 0.45f, 0.5f to 0.7f, 0.74f to 0.38f)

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
        DataText(place.name, style = MaterialTheme.typography.bodyLarge, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (place.address.isNotEmpty()) {
            DataText(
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
 * The bottom panel: the detour question, the detour control and the note, then, pinned under
 * them, the route summary with the start button. What it shows is at most [maxHeight] tall, and
 * the system bars' padding comes on top; what does not fit, with a large font, scrolls above the
 * summary. Where the header and the map's attribution above the panel need the room, on a short
 * window at a large font, the padding comes on top only as far as [room] goes, and at the least
 * it is inside the cap: the panel may always be [maxHeight] tall.
 */
@Composable
internal fun PlanPanel(state: PlanUiState, actions: PlanActions, onStart: () -> Unit, modifier: Modifier = Modifier, maxHeight: Dp = Dp.Infinity, room: Dp = Dp.Infinity) {
    val colors = UmwegTheme.colors
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    // The system bars' padding, not a keyboard's: while a keyboard goes down under a panel that
    // comes, it still counts against the cap, and the panel does not reach over the header.
    val bars = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(max = min(maxHeight + bars, max(maxHeight, room)))
            .clip(shape)
            .background(colors.paperRaised)
            .border(1.dp, colors.hairline, shape)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
    ) {
        val scroll = rememberScrollState()
        PanelBody(
            state,
            actions,
            Modifier.weight(1f, fill = false).scrollEdgeFade(scroll, colors.paperRaised, colors.hairline, PanelEndRoom).verticalScroll(scroll).padding(start = PanelPadding, end = PanelPadding, top = 20.dp, bottom = PanelEndRoom),
            viewport = scroll.viewportSize,
        )
        PanelSummary(state, actions, onStart, Modifier.padding(start = PanelPadding, end = PanelPadding, top = 8.dp, bottom = 12.dp))
    }
}

/**
 * A short fade into [color] and a hairline at the edge of a scrolling area that has more behind
 * it, so that a cut-off area reads as one, also where the cut falls in a gap between lines. Goes
 * before the scrolling modifier, so that it stays at the edge. [endRoom] is the empty room that
 * ends the content: it does not count as more behind.
 */
private fun Modifier.scrollEdgeFade(state: ScrollState, color: Color, line: Color, endRoom: Dp): Modifier = drawWithContent {
    drawContent()
    val fade = 24.dp.toPx().coerceAtMost(size.height / 2)
    val stroke = 1.dp.toPx()
    // The room at the end of the content is no content: with only that left, nothing is cut off, and a control's focus ring is not under the fade.
    if (state.maxValue - state.value > endRoom.toPx()) {
        drawRect(Brush.verticalGradient(listOf(color.copy(alpha = 0f), color), startY = size.height - fade, endY = size.height), Offset(0f, size.height - fade), Size(size.width, fade))
        drawLine(line, Offset(0f, size.height - stroke / 2), Offset(size.width, size.height - stroke / 2), stroke)
    }
    if (state.canScrollBackward) {
        drawRect(Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), startY = 0f, endY = fade), Offset.Zero, Size(size.width, fade))
        drawLine(line, Offset(0f, stroke / 2), Offset(size.width, stroke / 2), stroke)
    }
}

/**
 * While [hold], keeps what scrolls at least as long as the part scrolled past and the part in
 * sight, so that it can always stay where it is: when the suggestions under the edited field get
 * shorter, or go, the column does not move. Goes after the scrolling modifier.
 */
private fun Modifier.holdingScroll(state: ScrollState, hold: Boolean): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val height = if (hold) maxOf(placeable.height, state.value + state.viewportSize) else placeable.height
    layout(placeable.width, height) { placeable.place(0, 0) }
}

/**
 * What scrolls in the panel: the heading, the detour control and the note about the walk. When a
 * note appears, or changes, it is scrolled into view whole, its retry button included: no note is
 * left below the fold, at a large text size or between the system bars of a phone on its side.
 * The scroll is the least that shows the note, so the detour control above it stays in view where
 * both fit; in the column at the side the header gives way to them. In the bottom panel the note
 * goes into view again whenever the room the body scrolls in, [viewport] px tall, changes under
 * it: as the header above the panel takes its height, a frame after the panel's first, or as the
 * window gets shorter.
 */
@Composable
private fun PanelBody(state: PlanUiState, actions: PlanActions, modifier: Modifier = Modifier, viewport: Int = 0) {
    Column(modifier) {
        HandTitle(stringResource(R.string.plan_detour_heading))
        DetourControl(state.detourStop, actions::onDetourChange, Modifier.padding(top = 4.dp))
        val note = (state.route as? RouteState.Ready)?.note
        if (note != null) {
            val inView = remember { BringIntoViewRequester() }
            // After the first layout, when the scrolling part knows how far it can go.
            var placed by remember(note) { mutableStateOf(false) }
            LaunchedEffect(note, placed, viewport) {
                if (placed) inView.bringIntoView()
            }
            Column(Modifier.fillMaxWidth().padding(top = 4.dp).onGloballyPositioned { placed = true }.bringIntoViewRequester(inView).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    text = stringResource(note.message),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (note.isError) UmwegTheme.colors.error else UmwegTheme.colors.inkMuted,
                )
                if (note == RouteNote.PlacesFailed) {
                    InkButton(stringResource(R.string.plan_retry), onClick = actions::onRetry, seed = RETRY_SEED, modifier = Modifier.padding(top = 8.dp), enabled = !state.replanning)
                }
            }
        }
    }
}

/**
 * What the plan's map shows (flow A in docs/SPEC.md): the route with its stops and the stumbling
 * stones on it, drawn in once per [PlanUiState.routeRevision]; while a new walk is planned, only
 * the direct walk, dashed, and never stops without their route. [label] names a place.
 */
internal fun planOverlay(state: PlanUiState, label: (Poi) -> String): MapOverlay {
    val shown = (state.route as? RouteState.Ready)?.takeUnless { state.replanning }
    val places = if (shown == null) emptyList() else state.stops + state.stones
    return MapOverlay(
        route = shown?.route?.path.orEmpty(),
        routeRevision = state.routeRevision,
        routeToken = state.routeToken,
        baseline = state.baseline,
        start = state.start?.position,
        destination = state.destination?.position,
        position = state.position?.let { MapPosition(it.position, it.bearing) },
        stops = places.map { MapStop(it.id, it.position, it.category.glyph, label(it)) },
    )
}

/** The route summary and its button, always whole: the panel's scrolling part gives way to it. */
@Composable
private fun PanelSummary(state: PlanUiState, actions: PlanActions, onStart: () -> Unit, modifier: Modifier = Modifier) {
    // The walk being planned again is not the one the start button would start.
    RouteSummary(state.route, state.replanning, canRetry(state), actions::onRetry, onStart, modifier)
}

/** A failure the same request may get past: a router that did not answer, a position that did not come. */
internal fun canRetry(state: PlanUiState): Boolean {
    val reason = (state.route as? RouteState.Failed)?.reason
    val granted = state.locationAccess == LocationAccess.Granted
    return reason == RouteFailure.Unavailable || (granted && (reason == RouteFailure.NoStart || reason == RouteFailure.RoughStart))
}

/**
 * "3,4 km · 41 Min. · direkt" and the start button, or what keeps the route from being there.
 * The button sits beside the text when both fit and under it when they do not. While
 * [replanning], the last plan's numbers stay, faded.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    // The live region is on each text, not on the row around it: when only the text changes (a
    // slider move keeps the state Ready), the change is announced by the text itself.
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    // A flow row wraps by the minimum width of the weighted text, its longest word, which is
    // short for a summary of small words: so the text has a minimum of eight letters' width,
    // and the button goes under it when it would squeeze the text to a word a line.
    val minTextWidth = with(LocalDensity.current) { (SummaryMinEms * style.fontSize.toPx()).toDp() }
    val planningSkeleton = rememberSkeletonShown(route == RouteState.Planning)
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .widthIn(min = minTextWidth)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (route) {
                RouteState.Idle -> Unit
                // Finding the position can take many seconds: the walker reads what the app waits for.
                RouteState.Locating -> Text(stringResource(R.string.plan_locating), live, style = style, color = colors.inkMuted)
                RouteState.Planning -> if (planningSkeleton) {
                    SkeletonLine(style, SummarySkeletonWidth, Modifier.skeletonStatus(stringResource(R.string.plan_planning)))
                }
                is RouteState.Ready -> {
                    val extra = if (route.extraSeconds < DIRECT_BELOW_SECONDS) {
                        stringResource(R.string.detour_direct)
                    } else {
                        stringResource(R.string.plan_extra, Formats.duration(route.extraSeconds, locale))
                    }
                    PartsText(
                        parts = listOf(
                            Formats.distance(route.route.lengthMeters, locale, units),
                            Formats.duration(route.route.durationSeconds, locale),
                            extra,
                        ),
                        modifier = live.padding(vertical = 4.dp),
                        // Short numbers and words: a break at a space is always there, so no hyphens ("Um-weg").
                        style = style.copy(hyphens = Hyphens.None),
                        color = if (replanning) colors.inkMuted else colors.ink,
                    )
                }
                is RouteState.Failed -> Text(
                    text = stringResource(route.reason.message),
                    modifier = live.padding(vertical = 4.dp),
                    style = style,
                    color = if (route.reason.isError) colors.error else colors.ink,
                )
            }
        }
        if (route is RouteState.Ready) {
            InkButton(stringResource(R.string.plan_start), onClick = onStart, seed = START_SEED, enabled = !replanning)
        } else if (planningSkeleton) {
            // Where the start button comes, as large as it will be, so nothing moves when the plan
            // is there: the button itself, unseen and silent, sizes it.
            Box(Modifier.clearAndSetSemantics {}) {
                InkButton(stringResource(R.string.plan_start), onClick = {}, seed = START_SEED, modifier = Modifier.alpha(0f), enabled = false)
                SkeletonBlock(Modifier.matchParentSize(), CircleShape)
            }
        } else if (route is RouteState.Failed && canRetry) {
            InkButton(stringResource(R.string.plan_retry), onClick = onRetry, seed = RETRY_SEED)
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

/**
 * Whether the walk is missing because something failed: the position, a service, the way. That
 * line is in red ink (docs/SPEC.md, section 2). Being there already is no failure.
 */
private val RouteFailure.isError: Boolean
    get() = when (this) {
        RouteFailure.NoStart, RouteFailure.RoughStart, RouteFailure.NoRoute, RouteFailure.TooFar, RouteFailure.Unavailable -> true
        RouteFailure.AlreadyThere -> false
    }

/** Whether the note says that something failed, in red ink, rather than how the walk is. */
private val RouteNote.isError: Boolean
    get() = when (this) {
        RouteNote.PlacesFailed -> true
        RouteNote.TooLong, RouteNote.NoPlaces -> false
    }

/** Less extra time than this reads as "direct". */
private const val DIRECT_BELOW_SECONDS = 30.0
private const val RETRY_SEED = 11
private const val START_SEED = 5
private val FieldGlyphSize = 24.dp
private val PanelPadding = 20.dp

/** Room after what scrolls in the panel, for the focus ring of a button that ends it ("try again"), which a scrolling part clips. */
private val PanelEndRoom = InkFocusRingOutset + 4.dp
private const val SummaryMinEms = 8f
private const val SummarySkeletonWidth = 0.6f

/** A window on its side, wider than tall, shorter than this, puts the header and the panel in a column at its start. */
private val CompactHeight = 480.dp

/**
 * What the panel shows takes at most half the window, and the system bars' padding comes on top
 * (see [PlanPanel]): with large text the rest scrolls, and the map stays in view. A failure note
 * takes a little more, so that it and its retry button show whole at the largest text size.
 */
internal fun planPanelMaxHeight(windowHeight: Dp, state: PlanUiState): Dp {
    val failed = (state.route as? RouteState.Ready)?.note?.isError == true
    return windowHeight * if (failed) 0.6f else 0.5f
}

/** The width of the column at the side: half the window, at most 440 dp, and the start insets on top. */
internal fun sideColumnWidth(window: Dp, startInset: Dp): Dp = min(window / 2, 440.dp) + startInset

/**
 * What the suggestions leave free at the bottom for the map's attribution: two lines at the largest
 * size it takes, the gap it keeps from the edge, and some air. The navigation bar comes on top.
 */
private val AttributionClearance = 64.dp

/**
 * What the bottom panel leaves free under the header for the map's attribution, which sits above
 * the panel: two lines at the largest size it takes and its gap from the panel, 52 dp, and a little
 * air, less the 20 dp at the header's bottom where the header fades into the map.
 */
private val AttributionUnderHeader = 36.dp

/** Test tags of the suggestions' card, of the bottom panel and of the column at the side. */
internal const val SuggestionsTag = "plan-suggestions"
internal const val PanelTag = "plan-panel"
internal const val PlanColumnTag = "plan-column"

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

/**
 * How much room the suggestions leave at the bottom: the keyboard's inset or the [closed] reserve,
 * whichever is larger. While the keyboard animates in or out its inset is small at the ends, and
 * the list would otherwise grow for a frame and shrink again.
 */
internal fun suggestionsBottomReserve(keyboard: Dp, closed: Dp): Dp = max(keyboard, closed)
