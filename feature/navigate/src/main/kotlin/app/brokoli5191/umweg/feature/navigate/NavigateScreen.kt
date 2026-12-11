package app.brokoli5191.umweg.feature.navigate

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.umweg.core.design.component.InkButton
import app.brokoli5191.umweg.core.design.component.InkFocusShape
import app.brokoli5191.umweg.core.design.component.InkPressIndication
import app.brokoli5191.umweg.core.design.component.inkFocusRing
import app.brokoli5191.umweg.core.design.component.WebPicture
import app.brokoli5191.umweg.core.design.format.Formats
import app.brokoli5191.umweg.core.design.format.UnitSystem
import app.brokoli5191.umweg.core.design.format.rememberSystemLocale
import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.design.glyph.GlyphIcon
import app.brokoli5191.umweg.core.design.map.AttributionIconInset
import app.brokoli5191.umweg.core.design.map.AttributionTargetSize
import app.brokoli5191.umweg.core.design.map.MapOverlay
import app.brokoli5191.umweg.core.design.map.MapPosition
import app.brokoli5191.umweg.core.design.map.MapStop
import app.brokoli5191.umweg.core.design.map.UmwegMap
import app.brokoli5191.umweg.core.design.map.rememberUmwegMapState
import app.brokoli5191.umweg.core.design.stop.StopSheet
import app.brokoli5191.umweg.core.design.stop.displayLabel
import app.brokoli5191.umweg.core.design.stop.glyph
import app.brokoli5191.umweg.core.design.stop.hasOwnTitle
import app.brokoli5191.umweg.core.design.stop.title
import app.brokoli5191.umweg.core.design.text.DataText
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.text.PartsText
import app.brokoli5191.umweg.core.design.text.rememberDataText
import app.brokoli5191.umweg.core.design.text.rememberUiLocale
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.design.R as DesignR
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import java.text.BreakIterator
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop

/**
 * Flow C, "Navigate", wired to its [NavigateViewModel]: tells the walk while the screen is in
 * front, so the notifications leave the places passed to it.
 */
@Composable
fun NavigateRoute(viewModel: NavigateViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onVisibleChange(true)
        onStopOrDispose { viewModel.onVisibleChange(false) }
    }
    // "End" and "done" end the walk; the service may be gone by then (it stops at the arrival), so the
    // arrival and the places passed are taken out of the shade here.
    val context = LocalContext.current
    val actions = remember(viewModel, context) {
        object : NavigateActions by viewModel {
            override fun onEnd() {
                viewModel.onEnd()
                NavigationNotifications.cancelAlong(context)
            }
        }
    }
    NavigateScreen(state, actions, modifier)
}

/**
 * Flow C, "Navigate": the map following the walker under the maneuver banner, the progress
 * rail at the start edge, the map buttons, the "you're passing" card and the bottom bar. At the
 * destination, the arrival instead.
 */
@Composable
fun NavigateScreen(state: NavigateUiState, actions: NavigateActions, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val mapState = rememberUmwegMapState()
    // Built again only when the places or the language change, not on every position fix.
    val resources = LocalContext.current.resources
    val configuration = LocalConfiguration.current
    val mapStops = remember(state.stops, state.others, resources, configuration) {
        (state.stops.map { it.poi } + state.others).map { MapStop(it.id, it.position, it.category.glyph, it.title(resources)) }
    }
    val overlay = MapOverlay(
        route = state.route,
        destination = state.destination,
        position = state.position?.let { MapPosition(it.position, it.bearing) },
        stops = mapStops,
    )

    WalkCamera(state, showAll = mapState::showAll, center = mapState::center)
    val currentActions by rememberUpdatedState(actions)
    LaunchedEffect(mapState) {
        snapshotFlow { mapState.gestureMoves }.drop(1).collect { currentActions.onFollowChange(false) }
    }

    val walkBar = remember { WalkBar() }
    // Whether the walk places the card: written while measuring, read by the card's focus, which it gives up when not placed.
    val cardPlaced = remember { mutableStateOf(false) }
    WalkLayout(
        arrived = state.arrived,
        walkBar = walkBar,
        cardPlaced = cardPlaced,
        // A traversal group, so that screen readers read it in its own direction (see WalkLayout).
        modifier = modifier.fillMaxSize().background(colors.paper).semantics { isTraversalGroup = true },
        map = { contentPadding, attributionTarget, fit ->
            UmwegMap(
                Modifier.fillMaxSize().semantics {
                    if (attributionTarget != null) this[AttributionTargetKey] = attributionTarget
                    if (fit != null) this[WalkFitKey] = fit
                },
                state = mapState,
                overlay = overlay,
                contentPadding = contentPadding,
                onStopClick = actions::onStopClick,
                attributionTarget = attributionTarget,
            )
        },
        banner = { Banner(state, Modifier.testTag(BannerTag)) },
        room = {
            Box(Modifier.testTag(MapRoomTag)) {
                ProgressRail(
                    stops = state.stops,
                    walked = state.walked,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                        .padding(start = RailMargin, top = 12.dp, bottom = 12.dp)
                        .fillMaxHeight(),
                )
            }
        },
        buttons = {
            if (!state.following) RecenterButton(onClick = { actions.onFollowChange(true) })
            OthersToggle(shown = state.showOthers, onChange = actions::onShowOthersChange)
        },
        card = {
            AnimatedContent(
                targetState = state.passing.takeUnless { state.arrived },
                modifier = Modifier.testTag(PassingTag),
                transitionSpec = {
                    val rise = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow, IntOffset.VisibilityThreshold)
                    (slideInVertically(rise) { it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut()) using SizeTransform(clip = false)
                },
                contentKey = { it?.id },
                label = "passing",
            ) { stop ->
                if (stop != null) PassingCard(stop, placed = { cardPlaced.value }, onClick = { actions.onStopClick(stop.id) })
            }
        },
        bar = {
            if (state.arrived) {
                ArrivedPanel(state.reachedCount, onDone = actions::onEnd, modifier = Modifier.testTag(BarTag))
            } else {
                BottomBar(state, onEnd = actions::onEnd, walkBar = walkBar, modifier = Modifier.testTag(BarTag))
            }
        },
    )
    state.selected?.let { StopSheet(it, onDismiss = actions::onStopDismiss, loading = state.selectedLoading) }
}

/**
 * The walk's camera: the whole walk until the first position, then the walker, until the map is
 * moved by hand; at the destination, the whole walk again. The whole walk is shown once the state
 * has it, not only if the first state does: the first state a screen gets is the view model's
 * last, from before the walk began when no screen was collecting it, without a route, or from an
 * earlier walk, also one to the same destination, with its walker.
 */
@Composable
internal fun WalkCamera(state: NavigateUiState, showAll: (List<LatLon>) -> Unit, center: (LatLon, Double) -> Unit) {
    // Once per walk: its destination is null until the walk is known, and the walk and its destination stay through
    // re-routing. A new walk to the same destination is another walk.
    LaunchedEffect(state.walk, state.destination) {
        if (state.destination != null && state.position == null && state.route.isNotEmpty()) showAll(state.route)
    }
    val position = state.position?.position
    LaunchedEffect(state.following, position) {
        if (state.following && position != null) center(position, FOLLOW_ZOOM)
    }
    LaunchedEffect(state.arrived) {
        if (state.arrived && state.route.isNotEmpty()) showAll(state.route)
    }
}

/**
 * The walk screen, measured in one pass so that nothing is measured in one frame and read in the
 * next: the map fills the window, the [banner] sits at the top, the [bar] at the bottom with the
 * passing [card] above it, and the map's room between the banner and the card holds the progress
 * rail ([room]) and the map [buttons] (recenter, when shown, then the eye).
 *
 * What gives way to what, the first the last to give way: the map buttons (whole 48 dp targets
 * inside the safe area, covering nothing and not each other), the banner, the bar's time left,
 * extra time and end button (whole, no value split), the card, the bar's distance and arrival line
 * (the distance gives way first, then the arrival part), the map's room.
 * The banner gives up lines of its instruction only where the buttons would otherwise cover text
 * ([WalkFit.TooShort]). The bar may take everything below the banner and is never cut while it
 * fits there. The card and the bar take at most [BottomShare] of the window together, so the bar
 * is never cut for the card; the card keeps its least (its whole picture and one line of its
 * title) beyond that. Where the room between the banner and the bar is lower than the card's
 * least, the card takes all of it, its picture lower, down to the card's smallest: its paper a
 * whole touch target round one line of its title ([ThumbnailPolicy]). Lower than that the
 * card shows not at all: it would show no whole line of its title, and as a button lower than a
 * touch target, which screen readers read out of turn (squeezed to no height, first of all), it
 * would only be in the way. Not placed, it is neither drawn nor read, it takes no keyboard focus
 * and gives up the focus it had ([cardPlaced], [PassingCard]), and the buttons sit as without it;
 * a screen reader still opens the stop through the map's actions, and the card shows once there is
 * room for it. Asked for its height at a width, the bar says how tall it is
 * whole (its maximum intrinsic height), with only the arrival part of its distance and arrival line
 * (its maximum while [WalkBar.part] is set) and without the line (its minimum, its least; see
 * [TimeAndExtraPolicy]). The first of these that holds is taken ([WalkFit]); with a stop to pass,
 * though, the bar keeps its whole line, or the line's arrival part, only where that leaves the
 * card a place (room for its smallest and, beside the buttons, for its title's readable start),
 * else the line gives way, the distance first, as far as brings the card. Where nothing brings
 * it, the line stays, as leaving it out would be for nothing:
 * - [WalkFit.Whole]: the whole bar, as wide as the window, leaves a bare row of buttons between
 *   it and the banner. The buttons sit at the bottom end of the room, [MapButtonMargin] above the
 *   card or the bar, one above the other where the room holds both, else side by side (the eye
 *   at the end); the margin above gives way first, then the one below. With a card they sit above
 *   it where their row fits above the card's least (its picture and one line of the title), and
 *   the card gives up its label, its category and the second line of its title, in that order,
 *   for them (see [PassingTexts]); else they sit beside it, at the end, and the card is narrower
 *   (and lower than its least where the room is), but no narrower than leaves its title a
 *   readable start, its first letters ([PassingCard]): narrower, it shows not at all, as where it
 *   is too low.
 * - [WalkFit.WholeBeside]: the bar is narrower and the buttons sit side by side beside it, where
 *   it holds every value whole there and is no taller than at the window's width, so nothing in
 *   it wraps more.
 * - [WalkFit.Part], [WalkFit.PartBeside]: the same with only the line's arrival part: the bar
 *   leaves out the distance, which the time left already gives as a walker counts it, and keeps
 *   the arrival time ([TimeBlockPolicy]).
 * - [WalkFit.Least], [WalkFit.LeastBeside]: the same with the bar's least: it leaves out the
 *   line. Screen readers say the whole line after the time left, whatever the bar shows of it.
 * - [WalkFit.TooShort]: the window is too short for the banner, the bar's least and a row of
 *   buttons. The bar keeps its least, as wide as the window (no card shows here, a row being lower
 *   than the card's smallest). The buttons stay whole, at the end, in the middle of the room's
 *   height, and are drawn above the rest: what their row lacks of that height it takes from under
 *   the banner's text and from above the bar's first text alike, from the padding and the margin
 *   round the banner's surface and the bar's top padding, so it covers no text and no other target.
 *   Of that padding it leaves a sliver, at any density, so that the icon of the "i" in the row, a
 *   little inside its target, stays off the bar.
 *   Where the room is shorter than a row less those, the banner's instruction keeps only the lines
 *   that leave the room that tall, at least one, and ends the last of them with an ellipsis
 *   ([BannerTexts]); screen readers still say it whole. The bar's line and the card have given way
 *   before, so the bar then keeps its least, and the buttons sit beside it where it holds its
 *   values there ([WalkFit.LeastBeside]), else over the room's edges as above. Only where even one
 *   line leaves less (no window the tests sweep) does the row cover text: the banner's, never the
 *   bar's values or its end button. Of the windows the tests sweep, only those 320 dp tall come to
 *   this: a split screen from the normal text size, where the buttons stay over the room's edges,
 *   and a phone on its side at the largest text, under a two-line instruction and with a gesture
 *   bar, where the banner keeps one line of it and the buttons sit beside the bar.
 *
 * The map attribution's "i" (MapLibre's control, drawn under everything laid over the map) leads
 * the buttons wherever they go: its 48 dp target a gap before the first of them, beside the last
 * where they are one above the other. So it is always over the map, inside the safe area and as
 * easy to reach as they are, and neither covers the other; the bar and the card beside the buttons
 * end before it too. Only where it would leave the card beside them narrower than its title's
 * readable start does it go a gap above the end one instead, where that is below the banner, and
 * the card is wider by it; where that is not, the card has no place beside them ([CardPlace]): the
 * bar's line gives way for it, as above, or it shows not at all. (At the bottom end of a room lower
 * than its target, it would be under the banner.)
 *
 * Which of these it is, and where the "i" goes with the buttons, are decided here, while measuring,
 * on the room the card leaves once it has arrived: no frame shows another arrangement, the buttons
 * do not change places while the card slides in or out, and as they are only placed elsewhere,
 * never composed again, keyboard focus on them stays where it was. Nor is the bar composed again
 * for it: beside the buttons it leaves out the end inset by the width it is given
 * ([WalkBar.width]). Everything is placed in reading order, which is the order of keyboard focus:
 * the buttons before the card in the room, after the card beside it, after the bar beside that.
 * Screen readers follow the order Compose gives them, by where things are: row by row from the top,
 * each row from the start edge. At the window's root Compose takes the left edge for the start,
 * whatever the language, so the screen is one traversal group, which it sorts in the screen's own
 * direction. The map is composed last, with the padding the banner and the card and bar leave it.
 */
@Composable
private fun WalkLayout(
    arrived: Boolean,
    walkBar: WalkBar,
    cardPlaced: MutableState<Boolean>,
    modifier: Modifier,
    map: @Composable (contentPadding: PaddingValues, attributionTarget: PaddingValues?, fit: WalkFit?) -> Unit,
    banner: @Composable () -> Unit,
    room: @Composable () -> Unit,
    buttons: @Composable () -> Unit,
    card: @Composable () -> Unit,
    bar: @Composable () -> Unit,
) {
    val safeDrawing = WindowInsets.safeDrawing
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        // Before the bar is asked anything: given less than this, it ends before the buttons and leaves out the end inset.
        walkBar.width = width
        // Composed in a fixed order, whatever the arrangement, so that nothing is composed again when it changes.
        val bannerMeasurable = if (arrived) null else subcompose(WalkSlot.Banner, banner).firstOrNull()
        val roomMeasurable = if (arrived) null else subcompose(WalkSlot.Room, room).firstOrNull()
        val buttonMeasurables = if (arrived) emptyList() else subcompose(WalkSlot.Buttons, buttons)
        val cardMeasurable = subcompose(WalkSlot.Card, card).first()
        val barMeasurable = subcompose(WalkSlot.Bar, bar).first()

        val buttonPlaceables = buttonMeasurables.map { it.measure(Constraints()) }
        val gap = MapButtonGap.roundToPx()
        val margin = MapButtonMargin.roundToPx()
        val between = gap * (buttonPlaceables.size - 1).coerceAtLeast(0)
        // The attribution's "i" leads the buttons, its target a gap before the first of them.
        val target = if (buttonPlaceables.isEmpty()) 0 else AttributionTargetSize.roundToPx()
        val rowWidth = buttonPlaceables.sumOf { it.width } + between + if (target > 0) target + gap else 0
        val rowHeight = buttonPlaceables.maxOfOrNull { it.height } ?: 0
        val columnWidth = buttonPlaceables.maxOfOrNull { it.width } ?: 0
        val columnHeight = buttonPlaceables.sumOf { it.height } + between
        // A row of buttons in the room above the card needs its height and the margin below it, which gives way last.
        val rowRoom = rowHeight + margin
        // Laid out from the end edge, inside the system bars there; placeRelative mirrors it.
        val endInset = if (layoutDirection == LayoutDirection.Ltr) safeDrawing.getRight(this, layoutDirection) else safeDrawing.getLeft(this, layoutDirection)
        val groupEnd = width - endInset - margin
        // Beside the buttons the bar ends a margin before them.
        val narrow = (groupEnd - rowWidth - margin).coerceAtLeast(0)

        // The bar's heights at a width: whole, with only its line's arrival part, and its least (see TimeAndExtraPolicy).
        fun whole(at: Int) = barMeasurable.maxIntrinsicHeight(at)
        fun part(at: Int) = walkBar.asPart { barMeasurable.maxIntrinsicHeight(at) }
        fun least(at: Int) = barMeasurable.minIntrinsicHeight(at)
        // Each asked at most once: a height at another width lays out the bar's texts anew.
        val wholeWide = lazy(LazyThreadSafetyMode.NONE) { whole(width) }
        val partWide = lazy(LazyThreadSafetyMode.NONE) { part(width) }
        val leastWide = lazy(LazyThreadSafetyMode.NONE) { least(width) }
        val wholeNarrow = lazy(LazyThreadSafetyMode.NONE) { whole(narrow) }
        val partNarrow = lazy(LazyThreadSafetyMode.NONE) { part(narrow) }
        val leastNarrow = lazy(LazyThreadSafetyMode.NONE) { least(narrow) }
        // Beside the buttons it must hold its values whole: its least width, less the end inset it leaves out there.
        val holdsValues = lazy(LazyThreadSafetyMode.NONE) { narrow >= barMeasurable.minIntrinsicWidth(Constraints.Infinity) - endInset }

        // The card's smallest, 0 without a stop to pass: its paper a touch target round one line of its title, its picture lower
        // (ThumbnailPolicy).
        val cardSmallest = cardMeasurable.minIntrinsicHeight(width)
        // Its least, with its whole picture: where the buttons go and what it keeps beyond the cap are decided on that.
        val wholePicture = ThumbnailSize.roundToPx() + 2 * (CardPadding.roundToPx() + CardMargin.roundToPx())
        val cardLeast = if (cardSmallest == 0) 0 else max(cardSmallest, wholePicture)
        // Beside the buttons its least width: its picture whole and its title a readable start (PassingTexts).
        val cardLeastWidth = lazy(LazyThreadSafetyMode.NONE) { cardMeasurable.minIntrinsicWidth(Constraints.Infinity) }
        // The buttons' row without the "i", which goes above them where in their row it would leave the card narrower than that.
        val bareRowWidth = rowWidth - if (target > 0) target + gap else 0

        /**
         * The first arrangement that holds with [avail] below the banner, of [from] and those after it: from the whole bar, from
         * the bar with only its line's arrival part ([WalkFit.Part]) or from the bar's least ([WalkFit.Least]).
         */
        fun fitBelow(avail: Int, from: WalkFit = WalkFit.Whole): WalkFit? {
            if (buttonPlaceables.isEmpty()) return null
            // Beside the buttons the bar is no taller than as wide as the window, so that nothing in it wraps more.
            fun beside(narrowHeight: Lazy<Int>, wideHeight: Lazy<Int>) = holdsValues.value && narrowHeight.value <= wideHeight.value && narrowHeight.value <= avail
            return when {
                from <= WalkFit.Whole && wholeWide.value <= avail - rowHeight -> WalkFit.Whole
                from <= WalkFit.WholeBeside && beside(wholeNarrow, wholeWide) -> WalkFit.WholeBeside
                from <= WalkFit.Part && partWide.value <= avail - rowHeight -> WalkFit.Part
                from <= WalkFit.PartBeside && beside(partNarrow, partWide) -> WalkFit.PartBeside
                leastWide.value <= avail - rowHeight -> WalkFit.Least
                beside(leastNarrow, leastWide) -> WalkFit.LeastBeside
                else -> WalkFit.TooShort
            }
        }

        /** How tall the bar is in [fit], with [avail] below the banner. */
        fun barHeight(fit: WalkFit, avail: Int): Int = when (fit) {
            WalkFit.Whole -> wholeWide.value
            WalkFit.WholeBeside -> wholeNarrow.value
            WalkFit.Part -> partWide.value
            WalkFit.PartBeside -> partNarrow.value
            WalkFit.Least -> leastWide.value
            WalkFit.LeastBeside -> leastNarrow.value
            WalkFit.TooShort -> min(leastWide.value, avail)
        }

        // Too short for a row of buttons, the room takes what the row lacks from the padding and the margin under the banner's
        // text and the bar's top padding (WalkFit.TooShort), of which the row reaches into no more than keeps the icon of the
        // "i" in it off the bar, in whole px: at least this tall, the room has room for a row that covers no text.
        val rowReach = min(PanelTopPadding.roundToPx(), AttributionIconInset.toPx().toInt())
        val leastRoom = rowHeight - (BannerPadding + BannerMargin).roundToPx() - rowReach
        val bannerWhole = bannerMeasurable?.maxIntrinsicHeight(width) ?: 0
        // Shorter, the banner's instruction keeps only the lines that leave the room that tall, at least one (BannerTexts).
        val shortened = bannerMeasurable != null && fitBelow(height - bannerWhole) == WalkFit.TooShort &&
            height - bannerWhole - leastWide.value < leastRoom
        val bannerRoom = if (shortened) max(height - leastWide.value - leastRoom, bannerMeasurable.minIntrinsicHeight(width)) else height
        val bannerPlaceable = bannerMeasurable?.measure(Constraints(maxWidth = width, maxHeight = bannerRoom))
        val top = bannerPlaceable?.height ?: 0
        // Everything below the banner: the most the bar may take.
        val avail = (height - top).coerceAtLeast(0)
        // The most the card and the bar take together, for the card's sake.
        val most = min((height * BottomShare).roundToInt(), avail)

        /** Where the card goes with the bar [barHeight] tall in [fit] (see [CardPlace]). */
        fun cardPlace(fit: WalkFit?, barHeight: Int): CardPlace {
            val free = (avail - barHeight).coerceAtLeast(0)
            // Down to its smallest or not at all: below it the card has no room for a line of its title, and as a button lower
            // than a touch target, read out of turn, it would only be in the way (see the KDoc above).
            if (shortened || cardSmallest == 0 || free < cardSmallest) return CardPlace.None
            // A bare row of buttons fits above the card at its least, or the buttons are beside the bar.
            if ((fit != WalkFit.Whole && fit != WalkFit.Part && fit != WalkFit.Least) || free - cardLeast >= rowHeight) return CardPlace.Wide
            // Beside the buttons, at least its least width: with the "i" leading them...
            if (width - rowWidth - margin >= cardLeastWidth.value) return CardPlace.Beside
            // ...else with the "i" a gap above the end one, where that is below the banner: they are in the middle of its height.
            val wider = width - bareRowWidth - margin
            if (target == 0 || wider < cardLeastWidth.value) return CardPlace.None
            val settled = min(cardMeasurable.maxIntrinsicHeight(wider), min(max(most - barHeight, cardLeast), free))
            val rowTop = height - barHeight - (max(settled, rowHeight) + rowHeight) / 2
            return if (rowTop - gap - target >= top) CardPlace.BesideIAbove else CardPlace.None
        }

        /** Whether the card shows with the bar in [fit]. */
        fun cardFits(fit: WalkFit) = cardPlace(fit, barHeight(fit, avail)) != CardPlace.None
        // The bar's line has given way before the banner: with lines left out of the banner, the bar keeps its least. The card
        // outranks the line: where the bar with all of it, or with its arrival part, leaves the card no place, the line gives
        // way, the distance first, as far as brings the card. Where nothing does, the line stays: leaving it out would not bring
        // the card.
        val first = fitBelow(avail, from = if (shortened) WalkFit.Least else WalkFit.Whole)
        val fit = if (first == null || cardSmallest == 0 || first >= WalkFit.Least || cardFits(first)) {
            first
        } else {
            listOf(WalkFit.Part, WalkFit.Least).filter { it > first }
                .firstNotNullOfOrNull { from -> fitBelow(avail, from)?.takeIf { it != WalkFit.TooShort && cardFits(it) } } ?: first
        }
        val besideBar = fit == WalkFit.WholeBeside || fit == WalkFit.PartBeside || fit == WalkFit.LeastBeside
        val barPlaceable = barMeasurable.measure(
            when (fit) {
                // At the destination: the cap is for the panel's content, the system bars' padding below it comes on top.
                null -> Constraints(maxWidth = width, maxHeight = min(most + safeDrawing.getBottom(this), avail))
                WalkFit.Whole -> Constraints(minWidth = width, maxWidth = width, maxHeight = avail)
                WalkFit.Part -> Constraints(minWidth = width, maxWidth = width, maxHeight = partWide.value)
                WalkFit.Least -> Constraints(minWidth = width, maxWidth = width, maxHeight = leastWide.value)
                WalkFit.TooShort -> Constraints(minWidth = width, maxWidth = width, maxHeight = min(leastWide.value, avail))
                // No minimum width: so the constraints differ from those of a window that is as wide, and the bar is measured anew.
                WalkFit.WholeBeside -> Constraints(maxWidth = narrow, maxHeight = avail)
                WalkFit.PartBeside -> Constraints(maxWidth = narrow, maxHeight = partNarrow.value)
                WalkFit.LeastBeside -> Constraints(maxWidth = narrow, maxHeight = leastNarrow.value)
            },
        )
        val barTop = height - barPlaceable.height
        // What the card and the map's room share.
        val free = (barTop - top).coerceAtLeast(0)

        val place = cardPlace(fit, barPlaceable.height)
        val cardShown = place != CardPlace.None
        // Not placed, the card gives up the keyboard focus (PassingCard): it is written only when it changes, so this asks for
        // no other pass.
        cardPlaced.value = cardShown
        // No bare row of buttons fits above the card at its least: they go beside the card.
        val besideCard = place == CardPlace.Beside || place == CardPlace.BesideIAbove
        val inRoom = fit != null && !besideBar && !besideCard
        // The card keeps the system bars outside its paper, so this leaves a margin before the buttons whatever they are.
        val cardWidth = when (place) {
            CardPlace.Beside -> (width - rowWidth - margin).coerceAtLeast(0)
            CardPlace.BesideIAbove -> (width - bareRowWidth - margin).coerceAtLeast(0)
            else -> width
        }
        // Up to the cap, at least its least: that it keeps even beyond the cap, over the map's room.
        val cardMost = max(most - barPlaceable.height, cardLeast)
        val cardRoom = when {
            !cardShown -> 0
            // At least its least, for which the margin below the buttons gives way.
            inRoom && fit != WalkFit.TooShort -> min(cardMost, max(free - rowRoom, cardLeast))
            else -> min(cardMost, free)
        }.coerceAtLeast(0)
        val cardSettled = if (cardShown) min(cardMeasurable.maxIntrinsicHeight(cardWidth), cardRoom) else 0
        // A card not shown is measured all the same, with no room, so that it never waits to be measured, which would have
        // the walk measured again frame after frame; only it is not placed, so it is neither drawn nor read, and it has given
        // up the keyboard focus (cardPlaced).
        val cardPlaceable = cardMeasurable.measure(Constraints(maxWidth = cardWidth, maxHeight = cardRoom))
        val cardHeight = if (cardShown) cardPlaceable.height else 0
        val stackTop = barTop - cardHeight
        val roomHeight = (stackTop - top).coerceAtLeast(0)
        val stacked = inRoom && fit != WalkFit.TooShort && buttonPlaceables.size > 1 && free - cardSettled >= columnHeight + margin

        val positions = when {
            // In the middle of the bar's height above the system bar.
            besideBar -> row(buttonPlaceables, groupEnd, top = barTop + (height - safeDrawing.getBottom(this) - barTop - rowHeight).coerceAtLeast(0) / 2, gap)
            // In the middle of the card's height once it has arrived; never on the bar.
            besideCard -> row(buttonPlaceables, groupEnd, top = barTop - (max(cardSettled, rowHeight) + rowHeight) / 2, gap)
            stacked -> column(buttonPlaceables, groupEnd - columnWidth, bottom = stackTop - margin, gap)
            fit == WalkFit.TooShort -> {
                // In the middle of the room, which no card takes here: what the row lacks of its height it takes from under the
                // banner's text and from above the bar's first text alike. Never lower than the "i"'s icon allows, above that
                // text, should the room be shorter than leastRoom after all: then it covers the banner's text, not the bar's values.
                val lowest = barTop + rowReach - rowHeight
                val rowTop = min(top + (barTop - top - rowHeight) / 2, lowest)
                row(buttonPlaceables, groupEnd, top = rowTop.coerceIn(safeDrawing.getTop(this), (height - safeDrawing.getBottom(this) - rowHeight).coerceAtLeast(0)), gap)
            }
            // The margin below gives way only should the room be a little short of a row after all.
            else -> row(buttonPlaceables, groupEnd, top = stackTop - rowHeight - min(margin, (roomHeight - rowHeight).coerceAtLeast(0)), gap)
        }
        // The "i" a gap before the first button, beside the last where they are one above the other, or a gap above the end one
        // beside a card it would leave too narrow; for the map, its target's end and bottom from the window's edges, which are
        // the map's.
        val attributionTarget = if (target == 0) null else {
            val (x, y) = if (place == CardPlace.BesideIAbove) {
                val end = buttonPlaceables.lastIndex
                positions[end].x + (buttonPlaceables[end].width - target) / 2 to positions[end].y - gap - target
            } else {
                val beside = if (stacked) buttonPlaceables.lastIndex else 0
                positions[beside].x - gap - target to positions[beside].y + (buttonPlaceables[beside].height - target) / 2
            }
            PaddingValues(end = (width - x - target).toDp(), bottom = (height - y - target).toDp())
        }

        val roomPlaceable = roomMeasurable?.measure(Constraints.fixed(width, roomHeight))
        val contentPadding = PaddingValues(
            start = if (arrived) 0.dp else RailWidth + RailMargin,
            top = top.toDp(),
            bottom = (height - stackTop).toDp(),
        )
        val mapPlaceable = subcompose(WalkSlot.Map) { map(contentPadding, attributionTarget, fit) }.first()
            .measure(Constraints.fixed(width, height))
        layout(width, height) {
            // Placed in reading order, the map below the rest: keyboard focus follows the order things are placed in.
            mapPlaceable.place(0, 0)
            bannerPlaceable?.placeRelative(0, 0)
            roomPlaceable?.placeRelative(0, top)
            // Above the rest: where the window is too short for them, the buttons stay whole and in reach.
            fun placeButtons() = buttonPlaceables.forEachIndexed { i, placeable -> placeable.placeRelative(positions[i], zIndex = 1f) }
            if (inRoom) placeButtons()
            if (cardShown) cardPlaceable.placeRelative(0, stackTop)
            if (besideCard) placeButtons()
            barPlaceable.placeRelative(0, barTop)
            if (besideBar) placeButtons()
        }
    }
}

/**
 * How [WalkLayout] fits the bar and the map buttons below the banner: the first of these that
 * holds. Also for tests, as [WalkFitKey] on the map.
 */
internal enum class WalkFit {
    /** The whole bar as wide as the window; the buttons in the room, or beside the card. */
    Whole,

    /** The whole bar, narrower; the buttons beside it. */
    WholeBeside,

    /** The bar with only the arrival part of its distance and arrival line, as wide as the window; the buttons in the room, or beside the card. */
    Part,

    /** The bar with only the arrival part of its line, narrower; the buttons beside it. */
    PartBeside,

    /** The bar without its distance and arrival line, as wide as the window; the buttons in the room, or beside the card. */
    Least,

    /** The bar without its line, narrower; the buttons beside it. */
    LeastBeside,

    /** No room for the banner, the bar's least and a row of buttons: the buttons over the room's edges, the one case they cover something. */
    TooShort,
}

/** Where [WalkLayout] puts the passing card. */
private enum class CardPlace {
    /** Not at all: lower than its smallest, or beside the buttons narrower than its least width. */
    None,

    /** As wide as the window: below a row of buttons, or with the buttons beside the bar. */
    Wide,

    /** Beside the buttons, which the attribution's "i" leads. */
    Beside,

    /** Beside the buttons, the "i" a gap above the end one: in their row it would leave the card narrower than its least width. */
    BesideIAbove,
}

/**
 * What [WalkLayout] tells the bottom bar while measuring. Not state: it is written and read only
 * while measuring and changes nothing that is composed, so the bar is not composed again when the
 * buttons move or it leaves out some of its line.
 */
private class WalkBar {
    /**
     * The walk screen's width, as [WalkLayout] last measured it. The bar given less ends a margin
     * before the map buttons, which sit inside the safe area, so it leaves out the end inset of the
     * system bars ([panelInsets]). 0 until the walk screen is measured: then no bar is narrower, and
     * each keeps its end inset.
     */
    var width = 0

    /**
     * While set, the bar asked for its maximum intrinsic height says how tall it is with only the
     * arrival part of its distance and arrival line ([TimeBlockPolicy]): a third height, between
     * its maximum and its minimum, which intrinsics have no name for. Set only by [asPart].
     */
    var part = false

    /** [block], with [part] set while it runs. */
    fun <T> asPart(block: () -> T): T {
        val before = part
        part = true
        try {
            return block()
        } finally {
            part = before
        }
    }
}

private enum class WalkSlot { Map, Banner, Room, Buttons, Card, Bar }

/** Side by side, [gap] apart, the last one ending at [end]. */
private fun row(placeables: List<Placeable>, end: Int, top: Int, gap: Int): List<IntOffset> {
    var x = end
    return placeables.asReversed().map { x -= it.width; IntOffset(x, top).also { x -= gap } }.asReversed()
}

/** One above the other, [gap] apart, the last one ending at [bottom]. */
private fun column(placeables: List<Placeable>, left: Int, bottom: Int, gap: Int): List<IntOffset> {
    var y = bottom
    return placeables.asReversed().map { y -= it.height; IntOffset(left, y).also { y -= gap } }.asReversed()
}

/**
 * The next maneuver: arrow, distance and instruction on an ink surface; at night on raised
 * paper with an ink outline (docs/SPEC.md, section 2). The instruction is read out by screen
 * readers when it changes, the distance is not.
 */
@Composable
private fun Banner(state: NavigateUiState, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val units = UnitSystem.forDevice(locale, rememberSystemLocale())
    val shape = MaterialTheme.shapes.large
    val surface = if (colors.isDark) colors.paperRaised else colors.ink
    val content = if (colors.isDark) colors.ink else colors.paper
    val next = state.next.takeUnless { state.rerouting }
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 12.dp, vertical = BannerMargin)
            .clip(shape)
            .background(surface)
            .then(if (colors.isDark) Modifier.border(1.dp, colors.ink, shape) else Modifier)
            .heightIn(min = BannerMinHeight)
            .padding(horizontal = 16.dp, vertical = BannerPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(next?.maneuver?.kind?.glyph ?: Glyph.TurnGeneric, contentDescription = null, tint = content, size = BannerGlyphSize)
        Spacer(Modifier.width(16.dp))
        if (next == null) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(if (state.rerouting) R.string.nav_rerouting else R.string.nav_waiting),
                    // As wide as the column, for the same reason as the instruction below.
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    // No lone last word on a line at large text, and no hyphens in a short sentence ("neu-" "en Weg").
                    style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading, hyphens = Hyphens.None),
                    color = content,
                )
            }
        } else {
            BannerTexts(Modifier.weight(1f)) {
                // Written for the phone's locale, which can be in a script the hand font lacks.
                DataText(
                    text = Formats.distance(next.distanceMeters, locale, units),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = TABULAR),
                    color = content,
                    maxLines = 1,
                )
                DataText(
                    text = next.maneuver.instruction,
                    // As wide as the column, not just as wide as it measures: explored by touch, it answers across the column, and
                    // a screen reader gets each character's place from the text laid out again as wide as the column (right to
                    // left, the line stands at the column's right, outside a box only as wide as the text).
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyLarge,
                    color = content,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * The banner's distance over its instruction. Given less height than the instruction takes, as in a
 * window too short for the walk's bar and a row of map buttons under the whole banner
 * ([WalkLayout]), the instruction keeps the lines that fit, at least one, and ends the last of them
 * with an ellipsis; screen readers still say it whole, as it is one text. So its least height is
 * the distance's and one line's of the instruction ([BannerTextsPolicy]).
 */
@Composable
private fun BannerTexts(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier, BannerTextsPolicy)
}

/** One under the other, as a column; the instruction is given the height the distance leaves. */
private object BannerTextsPolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val (distanceMeasurable, instructionMeasurable) = measurables
        val distance = distanceMeasurable.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight))
        val room = if (constraints.hasBoundedHeight) (constraints.maxHeight - distance.height).coerceAtLeast(0) else Constraints.Infinity
        val instruction = instructionMeasurable.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = room))
        val width = max(distance.width, instruction.width)
        return layout(constraints.constrainWidth(width), constraints.constrainHeight(distance.height + instruction.height)) {
            distance.placeRelative(0, 0)
            instruction.placeRelative(0, distance.height)
        }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables[0].maxIntrinsicHeight(width) + measurables[1].maxIntrinsicHeight(width)

    /** With one line of the instruction: given all the width it wants, it takes one. */
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables[0].maxIntrinsicHeight(width) + measurables[1].maxIntrinsicHeight(Constraints.Infinity)

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOf { it.minIntrinsicWidth(height) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOf { it.maxIntrinsicWidth(height) }
}

/**
 * The walk as a thin line from the start (bottom) to the destination (top): the part walked in
 * pen, the rest dimmed, the stops as small glyphs (muted once passed), the walker as a dot.
 * Where it gets no more height than a stop's glyph, it is not placed: neither drawn nor read.
 */
@Composable
private fun ProgressRail(stops: List<RailStop>, walked: Float, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val stopGlyph = painterResource(Glyph.MarkerRailStop.drawable)
    val description = stringResource(R.string.nav_progress)
    // The places passed, not the percentage: that changes with every fix and TalkBack would keep talking.
    val passed = if (stops.isEmpty()) null else pluralStringResource(R.plurals.nav_progress_state, stops.size, stops.count { it.reached }, stops.size)
    Layout(
        content = {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .semantics {
                        contentDescription = description
                        if (passed != null) stateDescription = passed
                    },
            ) {
                val x = size.width / 2
                val glyph = Glyph.MarkerRailStop.size.toPx()
                val top = glyph / 2
                val bottom = size.height - glyph / 2
                fun y(fraction: Float) = bottom - fraction * (bottom - top)
                val here = Offset(x, y(walked))
                // A paper halo keeps the line readable over any part of the map.
                drawLine(colors.paper.copy(alpha = HALO_ALPHA), Offset(x, top), Offset(x, bottom), strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
                drawLine(colors.penDim, Offset(x, top), here, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                drawLine(colors.pen, here, Offset(x, bottom), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                for (stop in stops) {
                    translate(left = x - glyph / 2, top = y(stop.fraction) - glyph / 2) {
                        with(stopGlyph) {
                            draw(Size(glyph, glyph), colorFilter = ColorFilter.tint(if (stop.reached) colors.inkMuted else colors.pen))
                        }
                    }
                }
                drawCircle(colors.paper, radius = 8.dp.toPx(), center = here)
                drawCircle(colors.pen, radius = 5.dp.toPx(), center = here)
            }
        },
        modifier = modifier.width(RailWidth),
    ) { measurables, constraints ->
        val placeable = measurables.single().measure(constraints)
        layout(placeable.width, placeable.height) {
            // Not placed, it is neither drawn nor read: a screen reader says only what can be seen.
            if (placeable.height > Glyph.MarkerRailStop.size.toPx()) placeable.place(0, 0)
        }
    }
}

/** Back to following the walker, once the map was moved by hand: a whole [MapButtonSize] target. */
@Composable
private fun RecenterButton(onClick: () -> Unit) {
    val colors = UmwegTheme.colors
    val description = stringResource(R.string.nav_recenter)
    val interactions = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(MapButtonSize)
            .inkFocusRing(interactions, colors.ink, InkFocusShape.Circle)
            .clip(CircleShape)
            .background(colors.paperRaised)
            .border(1.dp, colors.hairline, CircleShape)
            .clickable(interactionSource = interactions, indication = InkPressIndication, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(Glyph.UiRecenter, contentDescription = null)
    }
}

/** The eye toggle for the places off the route: a whole [MapButtonSize] target. */
@Composable
private fun OthersToggle(shown: Boolean, onChange: (Boolean) -> Unit) {
    val colors = UmwegTheme.colors
    val description = stringResource(R.string.nav_others)
    val interactions = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(MapButtonSize)
            .inkFocusRing(interactions, colors.ink, InkFocusShape.Circle)
            .clip(CircleShape)
            .background(if (shown) colors.pen else colors.paperRaised)
            .border(1.dp, if (shown) colors.pen else colors.hairline, CircleShape)
            .toggleable(
                value = shown,
                interactionSource = interactions,
                indication = InkPressIndication,
                role = Role.Switch,
                onValueChange = onChange,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(
            glyph = if (shown) Glyph.UiEye else Glyph.UiEyeOff,
            contentDescription = null,
            tint = if (shown) colors.paperRaised else colors.pen,
        )
    }
}

/**
 * "You're passing": picture, title and category of the stop within reach; opens its sheet. With
 * little room (large text) the card gives up its label first, then the category, then the
 * title's second line ([PassingTexts]), then the height of its picture, down to its smallest: its
 * paper a whole touch target with one line of the title ([ThumbnailPolicy]). Beside the map
 * buttons it is no narrower than leaves its title a readable start ([rememberTitleStart]). Screen
 * readers get the label, the whole title and the category all the same, as a heading. It takes the
 * keyboard focus only while the walk [placed] it.
 */
@Composable
private fun PassingCard(stop: Poi, placed: () -> Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val title = stop.title()
    // As the title below draws it: lowercase, in its style.
    val titleStart = rememberTitleStart(title.lowercase(rememberUiLocale()), MaterialTheme.typography.titleLarge)
    val category = stop.category.displayLabel()
    val label = stringResource(R.string.nav_passing)
    // Said as one text, in this order, whatever the card shows of it: a text that is not placed is not said.
    val said = listOfNotNull(label, title, category.takeIf { stop.hasOwnTitle }).joinToString(stringResource(DesignR.string.parts_separator))
    val shape = MaterialTheme.shapes.large
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 12.dp, vertical = CardMargin)
            .clip(shape)
            .background(colors.paperRaised)
            .border(1.dp, colors.hairline, shape)
            // Only while the walk places it: a card that stops being placed gives up the keyboard focus, which Enter would
            // otherwise open a stop no longer shown with.
            .focusProperties { canFocus = placed() }
            .clickable(onClickLabel = stringResource(R.string.nav_open_stop), role = Role.Button, onClick = onClick)
            // Inside the click: it clears only what lies inside, the texts' own semantics, not the click's action, label and role.
            .clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                text = AnnotatedString(said)
                // A heading, as the title is on its own: this clears the title's semantics with the rest.
                heading()
            }
            .padding(CardPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(stop)
        Spacer(Modifier.width(14.dp))
        PassingTexts(Modifier.weight(1f), titleStart) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.inkMuted, maxLines = 2)
            HandTitle(title, style = MaterialTheme.typography.titleLarge, maxLines = 2)
            if (stop.hasOwnTitle) {
                Text(category, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted, maxLines = 1)
            }
        }
    }
}

/**
 * How wide the passing card's title has to be to show a readable start: the first
 * [TitleStartLetters] letters of [lowercase], the title as [HandTitle] writes it, and the ellipsis
 * after them, set as HandTitle draws them in [style]; a title no longer than that, whole. Narrower,
 * it shows a letter or two, or the ellipsis alone. In px. Internal for tests.
 */
@Composable
internal fun rememberTitleStart(lowercase: String, style: TextStyle): Int {
    val measurer = rememberTextMeasurer()
    val locale = rememberUiLocale()
    // As HandTitle sets the title (DataText): letters the hand font lacks, a Greek name's, at the fallback font's own size.
    val text = rememberDataText(lowercase, style)
    return remember(text, style, locale, measurer) {
        // Letters as a reader counts them, a base letter with its marks as one.
        val letters = BreakIterator.getCharacterInstance(locale).apply { setText(text.text) }
        var end = 0
        repeat(TitleStartLetters) { letters.next().let { if (it != BreakIterator.DONE) end = it } }
        // The letters as the whole title sets them, and the ellipsis in the title's own style: the text stack makes room for
        // an ellipsis in the style of the text it ends, whatever size the letters before it are set at.
        val start = if (end < text.length) text.subSequence(0, end) + AnnotatedString(ELLIPSIS) else text
        measurer.measure(start, style, maxLines = 1, softWrap = false).size.width
    }
}

/**
 * The label, the title and the category of the passing card, one under the other at its start
 * edge, in the height the card has. When they do not all fit, the label is left out first, then
 * the category; the title keeps what is left, at least one line (ellipsized). A text left out is
 * still measured, only not placed, and so not said by a screen reader: the card says all three
 * itself ([PassingCard]). The least height, one line of the title, and the picture's least
 * ([ThumbnailPolicy]) make the card's smallest: how small [WalkLayout] lets the card get. The
 * least width is [titleStart], the title's readable start: how narrow it lets the card get beside
 * the map buttons.
 */
@Composable
private fun PassingTexts(modifier: Modifier, titleStart: Int, content: @Composable () -> Unit) {
    val policy = remember(titleStart) { PassingTextsPolicy(titleStart) }
    Layout(content, modifier, policy)
}

private class PassingTextsPolicy(private val titleStart: Int) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val label = measurables[0]
        val title = measurables[1]
        val category = measurables.getOrNull(2)
        val width = constraints.maxWidth
        val room = constraints.maxHeight
        val loose = Constraints(maxWidth = width)
        val labelPlaceable = label.measure(loose)
        val categoryPlaceable = category?.measure(loose)
        val categoryHeight = categoryPlaceable?.height ?: 0
        val titleHeight = title.minIntrinsicHeight(width)
        val withLabel = room == Constraints.Infinity || labelPlaceable.height + titleHeight + categoryHeight <= room
        val withCategory = withLabel || titleHeight + categoryHeight <= room
        val titleRoom = when (room) {
            Constraints.Infinity -> room
            else -> room - (if (withLabel) labelPlaceable.height else 0) - (if (withCategory) categoryHeight else 0)
        }
        val titlePlaceable = title.measure(Constraints(maxWidth = width, maxHeight = titleRoom.coerceAtLeast(0)))
        val placeables = listOfNotNull(labelPlaceable.takeIf { withLabel }, titlePlaceable, categoryPlaceable?.takeIf { withCategory })
        return layout(width, placeables.sumOf { it.height }.coerceIn(constraints.minHeight, room)) {
            var y = 0
            for (placeable in placeables) {
                placeable.placeRelative(0, y)
                y += placeable.height
            }
        }
    }

    /** One line of the title: at an unbounded width it takes one. */
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables[1].minIntrinsicHeight(Constraints.Infinity)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.sumOf { it.maxIntrinsicHeight(width) }

    /** The title's readable start: narrower, it would show a letter or two, or the ellipsis alone. */
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int = titleStart

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOf { it.maxIntrinsicWidth(height) }
}

/**
 * The stop's picture once its license is known, else its category glyph. Given less height than
 * its own, it is as wide and that much lower: it shows the middle of the picture, and the glyph
 * smaller where it is lower than the glyph ([ThumbnailPolicy]).
 */
@Composable
private fun Thumbnail(stop: Poi) {
    val colors = UmwegTheme.colors
    // A picture that fails to load gives way to the category glyph, as a place without one has.
    var failedUrl by remember(stop.id) { mutableStateOf<String?>(null) }
    val image = stop.image?.takeIf { it.license != null && it.url != failedUrl }
    Layout(
        content = {
            Box(
                Modifier
                    .size(ThumbnailSize)
                    .clip(MaterialTheme.shapes.small)
                    .background(colors.paper),
                contentAlignment = Alignment.Center,
            ) {
                if (image != null && !LocalInspectionMode.current) {
                    WebPicture(image.url, contentDescription = null, modifier = Modifier.size(ThumbnailSize), onFailed = { failedUrl = image.url })
                } else {
                    GlyphIcon(stop.category.glyph, contentDescription = null)
                }
            }
        },
        measurePolicy = ThumbnailPolicy,
    )
}

/**
 * The picture in the height it is given, up to its own. Asked how low it can be (its minimum
 * intrinsic height), it says as low as leaves the card's paper round it a whole [TouchTarget]:
 * with one line of the title beside it, that is the card's smallest, below which [WalkLayout] does
 * not show the card. Its other measures are the picture's own.
 */
private object ThumbnailPolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val picture = measurables.single().measure(constraints)
        return layout(picture.width, picture.height) { picture.placeRelative(0, 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        TouchTarget.roundToPx() - 2 * CardPadding.roundToPx()

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.single().maxIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.single().minIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.single().maxIntrinsicWidth(height)
}

/**
 * Time and distance left, the arrival time, the extra time of the detours ahead, and the end button.
 * Every value is joined by no-break spaces and has no hyphens, so a value is never split: when the
 * extra time does not fit whole beside the time left, it moves under it, at the end, and where the
 * bar's room is short it leaves out the distance and keeps the arrival time, then leaves out the
 * arrival time too ([TimeAndExtraPolicy]).
 */
@Composable
private fun BottomBar(state: NavigateUiState, onEnd: () -> Unit, walkBar: WalkBar, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val system = rememberSystemLocale()
    val arrival = Formats.timeOfDay(state.arrivalMillis, locale, is24Hour = Formats.is24Hour(LocalContext.current, system))
    val type = MaterialTheme.typography
    fun numbers(style: TextStyle) = style.copy(fontFeatureSettings = TABULAR, hyphens = Hyphens.None)
    val timeLeft = Formats.duration(state.remainingSeconds, locale)
    val arrivalPart = stringResource(R.string.nav_arrival, arrival)
    val line = listOf(Formats.distance(state.remainingMeters, locale, UnitSystem.forDevice(locale, system)), arrivalPart)
    // Said as one text, as the line's parts are, whether the line is shown whole, in part or not: a text that is not placed is not said.
    val said = (listOf(timeLeft) + line).filter { it.isNotBlank() }.joinToString(stringResource(DesignR.string.parts_separator))
    Panel(modifier, walkBar) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimeAndExtra(walkBar, Modifier.weight(1f)) {
                TimeBlock(walkBar, Modifier.clearAndSetSemantics { text = AnnotatedString(said) }) {
                    DataText(
                        text = timeLeft,
                        style = numbers(type.titleLarge).copy(fontWeight = FontWeight.Medium),
                        color = colors.ink,
                        maxLines = 1,
                    )
                    PartsText(
                        parts = line,
                        style = numbers(type.bodyMedium),
                        color = colors.inkMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // The line's arrival part alone, for where the whole line does not fit.
                    PartsText(
                        parts = listOf(arrivalPart),
                        style = numbers(type.bodyMedium),
                        color = colors.inkMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    // A hairline between the two: side by side, "41 min" and "walked" would read as one phrase.
                    Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).width(1.dp).fillMaxHeight().background(colors.hairline))
                    Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.End) {
                        val extra = when (val extra = state.extra) {
                            ExtraTime.Direct -> stringResource(R.string.nav_extra_direct)
                            ExtraTime.Done -> stringResource(R.string.nav_extra_done)
                            is ExtraTime.Left -> stringResource(R.string.nav_extra, Formats.duration(extra.seconds, locale))
                        }
                        DataText(extra, style = numbers(type.bodyLarge), color = colors.ink, maxLines = 2)
                        // "no detour" reads on its own; under "detour" it would say "direct detour".
                        if (state.extra != ExtraTime.Direct) {
                            Text(stringResource(R.string.nav_detour), style = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.None), color = colors.inkMuted, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onEnd) {
                GlyphIcon(Glyph.UiEnd, contentDescription = stringResource(R.string.nav_end))
            }
        }
    }
}

/**
 * The time left with the distance and arrival line under it; where the height it is given is short
 * of that, with the line's arrival part alone; short of that too, the time left alone. What is left
 * out is still measured, only not placed. Its least height and width are those of the time left
 * alone, which is never split ([TimeBlockPolicy]).
 */
@Composable
private fun TimeBlock(walkBar: WalkBar, modifier: Modifier, content: @Composable () -> Unit) {
    val policy = remember(walkBar) { TimeBlockPolicy(walkBar) }
    Layout(content, modifier, policy)
}

/**
 * Of the line, the arrival part is kept the longest: the time left already says how far there is
 * to go, as a walker counts it, while the arrival time answers what the time left does not without
 * the clock and a sum: whether the walk ends in time for what comes after it. Asked for its maximum
 * height while [WalkBar.part] is set, it says how tall it is with the arrival part alone, or with
 * the whole line where that is no taller.
 */
private class TimeBlockPolicy(private val walkBar: WalkBar) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val time = measurables[0].measure(loose)
        val line = measurables[1].measure(loose)
        val arrival = measurables[2].measure(loose)
        val room = if (constraints.hasBoundedHeight) constraints.maxHeight - time.height else Constraints.Infinity
        val under = listOf(line, arrival).firstOrNull { it.height <= room }
        val width = max(time.width, under?.width ?: 0)
        val height = time.height + (under?.height ?: 0)
        return layout(constraints.constrainWidth(width), constraints.constrainHeight(height)) {
            time.placeRelative(0, 0)
            under?.placeRelative(0, time.height)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables[0].minIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        val line = measurables[1].maxIntrinsicHeight(width)
        val under = if (walkBar.part) min(line, measurables[2].maxIntrinsicHeight(width)) else line
        return measurables[0].maxIntrinsicHeight(width) + under
    }

    /** The time left on its one line: narrower, it would be cut. The line can wrap, or be left out. */
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables[0].maxIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        max(measurables[0].maxIntrinsicWidth(height), measurables[if (walkBar.part) 2 else 1].maxIntrinsicWidth(height))
}

/**
 * Two blocks, the time left ([TimeBlock]) and the extra time, in the first of these that fits the
 * height the bar is given: whole, side by side (the extra one at the end) where both fit whole in
 * the width; whole, the extra one under the time left, at the end; then the same two with only the
 * line's arrival part, then without the line. Where none fits, the least of them, and the bar is
 * cut. So no value is ever squeezed, split or cut to make them share a line. (A FlowRow does not do
 * this, and a text's minimum intrinsic width breaks at no-break spaces, so it cannot tell what
 * fits.)
 */
@Composable
private fun TimeAndExtra(walkBar: WalkBar, modifier: Modifier, content: @Composable () -> Unit) {
    val policy = remember(walkBar) { TimeAndExtraPolicy(walkBar) }
    Layout(content, modifier, policy)
}

/**
 * The bar's heights come from here: its maximum intrinsic height at a width is the first whole
 * arrangement (asked while [WalkBar.part] is set, the first with the arrival part), its minimum the
 * first without the line, its least. Its minimum intrinsic width holds the time left and the extra
 * time whole, one under the other; its maximum, everything side by side.
 */
private class TimeAndExtraPolicy(private val walkBar: WalkBar) : MeasurePolicy {
    /** How much of the time block's line shows: all of it, its arrival part, none. */
    private enum class Level { Whole, Part, Least }

    /** How the two blocks lie: at a [level], [beside] each other, the time block [timeWidth] wide; [height] in all. */
    private class Arrangement(val level: Level, val beside: Boolean, val timeWidth: Int, val height: Int)

    /** Those of a [level], in the order they are tried. */
    private fun arrangements(time: IntrinsicMeasurable, extraWidth: Int, extraHeight: Int, width: Int, level: Level): List<Arrangement> {
        // The time block answers for the arrival part while it is asked so: Whole asked then is the arrival part.
        if (level == Level.Part && !walkBar.part) return walkBar.asPart { arrangements(time, extraWidth, extraHeight, width, level) }
        val least = level == Level.Least
        // Asked at an unbounded width (how tall it is given all the width it wants), it has that width beside the extra time.
        val besideWidth = if (width == Constraints.Infinity) width else width - extraWidth
        val fitsBeside = (if (least) time.minIntrinsicWidth(Constraints.Infinity) else time.maxIntrinsicWidth(Constraints.Infinity)) <= besideWidth
        fun timeHeight(at: Int) = if (least) time.minIntrinsicHeight(at) else time.maxIntrinsicHeight(at)
        return listOfNotNull(
            if (fitsBeside) Arrangement(level, true, besideWidth, max(timeHeight(besideWidth), extraHeight)) else null,
            Arrangement(level, false, width, timeHeight(width) + extraHeight),
        )
    }

    private fun IntrinsicMeasurable.wholeWidth(width: Int) = min(maxIntrinsicWidth(Constraints.Infinity), width)

    private fun arrangements(measurables: List<IntrinsicMeasurable>, width: Int, level: Level): List<Arrangement> {
        val (time, extra) = measurables
        val extraWidth = extra.wholeWidth(width)
        return arrangements(time, extraWidth, extra.maxIntrinsicHeight(extraWidth), width, level)
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val (time, extra) = measurables
        val width = constraints.maxWidth
        val all = Level.entries.flatMap { arrangements(measurables, width, it) }
        val chosen = all.firstOrNull { it.height <= constraints.maxHeight } ?: all.first { it.level == Level.Least }
        val extraWidth = extra.wholeWidth(width)
        val extraPlaceable = extra.measure(Constraints(maxWidth = extraWidth))
        // Whole, the time block keeps its line where it fits; else it is given the height of what it keeps, and leaves the rest out.
        val timeRoom = when {
            chosen.level == Level.Least -> time.minIntrinsicHeight(chosen.timeWidth)
            chosen.level == Level.Part -> walkBar.asPart { time.maxIntrinsicHeight(chosen.timeWidth) }
            !constraints.hasBoundedHeight -> Constraints.Infinity
            chosen.beside -> constraints.maxHeight
            else -> (constraints.maxHeight - extraPlaceable.height).coerceAtLeast(0)
        }
        val timePlaceable = time.measure(Constraints(maxWidth = chosen.timeWidth, maxHeight = timeRoom))
        val height = if (chosen.beside) max(timePlaceable.height, extraPlaceable.height) else timePlaceable.height + extraPlaceable.height
        // Taller than its room only where nothing fits: then what does not fit is cut at the bottom, the time left stays.
        return layout(width, constraints.constrainHeight(height)) {
            if (chosen.beside) {
                timePlaceable.placeRelative(0, (height - timePlaceable.height) / 2)
                extraPlaceable.placeRelative(width - extraPlaceable.width, (height - extraPlaceable.height) / 2)
            } else {
                timePlaceable.placeRelative(0, 0)
                extraPlaceable.placeRelative(width - extraPlaceable.width, timePlaceable.height)
            }
        }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        arrangements(measurables, width, Level.Whole).first().height

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        arrangements(measurables, width, Level.Least).first().height

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        max(measurables[0].minIntrinsicWidth(height), measurables[1].maxIntrinsicWidth(height))

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables[0].maxIntrinsicWidth(height) + measurables[1].maxIntrinsicWidth(height)
}

/**
 * At the destination: a word, the stops passed, and the way back to planning. The panel's content
 * may take half the window, the system bars' padding below it on top ([BottomShare]). Where that
 * runs out (large text in a small or short window), the words scroll, and where they are cut they
 * end under a fade ([scrollEdgeFade]), never in a hard cut through their letters: the button is
 * measured first and keeps its size, so its outline cuts no letter.
 */
@Composable
private fun ArrivedPanel(reachedCount: Int, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val scroll = rememberScrollState()
    Panel(modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().scrollEdgeFade(scroll, colors.paperRaised, colors.hairline).verticalScroll(scroll),
        ) {
            HandTitle(stringResource(R.string.nav_arrived), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.headlineSmall)
            if (reachedCount > 0) {
                Text(
                    text = pluralStringResource(R.plurals.nav_arrived_stops, reachedCount, reachedCount),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.inkMuted,
                )
            }
        }
        InkButton(
            text = stringResource(R.string.nav_done),
            onClick = onDone,
            seed = DONE_SEED,
            modifier = Modifier.align(Alignment.End).padding(top = 12.dp, end = 8.dp, bottom = 4.dp),
        )
    }
}

/**
 * A short fade into [color] and a hairline at an edge of a scrolling area that has more beyond it,
 * as the plan panel's: a cut-off area reads as one, also where the cut falls between two lines, and
 * no letter ends in a hard cut. The fade reaches in as far as what lies beyond the edge, but at
 * least [ScrollEdgeFadeLeast] and at most [ScrollEdgeFade]: where only a sliver is beyond it (the
 * tails of a line at large text) it fades those tails, not whole letters, and the hairline still
 * says there is more. Goes before the scrolling modifier, so that it stays at the edge.
 */
private fun Modifier.scrollEdgeFade(state: ScrollState, color: Color, line: Color): Modifier = drawWithContent {
    drawContent()
    val stroke = 1.dp.toPx()
    fun depth(beyond: Int) = beyond.toFloat().coerceIn(ScrollEdgeFadeLeast.toPx(), ScrollEdgeFade.toPx()).coerceAtMost(size.height / 2)
    if (state.canScrollForward) {
        val fade = depth(state.maxValue - state.value)
        drawRect(Brush.verticalGradient(listOf(color.copy(alpha = 0f), color), startY = size.height - fade, endY = size.height), Offset(0f, size.height - fade), Size(size.width, fade))
        drawLine(line, Offset(0f, size.height - stroke / 2), Offset(size.width, size.height - stroke / 2), stroke)
    }
    if (state.canScrollBackward) {
        val fade = depth(state.value)
        drawRect(Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), startY = 0f, endY = fade), Offset.Zero, Size(size.width, fade))
        drawLine(line, Offset(0f, stroke / 2), Offset(size.width, stroke / 2), stroke)
    }
}

/**
 * The bottom panel: raised paper with a 28 dp top radius and an ink hairline instead of a shadow,
 * reaching under the system bars at the bottom and the sides. With [walkBar] (the walk's bar), a
 * panel given less than the walk screen's width leaves out the end inset ([panelInsets]).
 */
@Composable
private fun Panel(modifier: Modifier = Modifier, walkBar: WalkBar? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = UmwegTheme.colors
    val shape = RoundedCornerShape(topStart = PanelRadius, topEnd = PanelRadius)
    val insets = WindowInsets.safeDrawing
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.paperRaised)
            .border(1.dp, colors.hairline, shape)
            .then(
                if (walkBar == null) {
                    Modifier.windowInsetsPadding(insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                } else {
                    Modifier.panelInsets(insets, walkBar)
                },
            )
            .padding(start = 20.dp, end = 12.dp, top = PanelTopPadding, bottom = 10.dp),
        content = content,
    )
}

/**
 * The [insets] at the bottom, the start and the end as padding, but not the end where the panel is
 * given less than the walk screen's width ([WalkBar.width]): there it ends a margin before the map
 * buttons, which sit inside the safe area, and the inset would only take room from its text. The
 * width it is given is that of the panel, as nothing before this changes it. It is decided while
 * measuring, by the constraints alone, so the panel is not composed again when the buttons move,
 * and keyboard focus on its end button stays; asked for its height at a width, it follows the same
 * rule, and asked for its width, it counts the end inset.
 */
private fun Modifier.panelInsets(insets: WindowInsets, walkBar: WalkBar) = layout { measurable, constraints ->
    val ltr = layoutDirection == LayoutDirection.Ltr
    val left = insets.getLeft(this, layoutDirection)
    val right = insets.getRight(this, layoutDirection)
    val start = if (ltr) left else right
    val end = when {
        constraints.maxWidth < walkBar.width -> 0
        ltr -> right
        else -> left
    }
    val bottom = insets.getBottom(this)
    val placeable = measurable.measure(constraints.offset(horizontal = -(start + end), vertical = -bottom))
    layout(constraints.constrainWidth(placeable.width + start + end), constraints.constrainHeight(placeable.height + bottom)) {
        placeable.placeRelative(start, 0)
    }
}

/** The arrow of a maneuver; left stays left in right-to-left layouts (the glyphs are not mirrored). */
private val ManeuverKind.glyph: Glyph
    get() = when (this) {
        ManeuverKind.Depart, ManeuverKind.Straight -> Glyph.TurnStraight
        ManeuverKind.SlightLeft -> Glyph.TurnSlightLeft
        ManeuverKind.Left -> Glyph.TurnLeft
        ManeuverKind.SharpLeft -> Glyph.TurnSharpLeft
        ManeuverKind.SlightRight -> Glyph.TurnSlightRight
        ManeuverKind.Right -> Glyph.TurnRight
        ManeuverKind.SharpRight -> Glyph.TurnSharpRight
        ManeuverKind.UTurn -> Glyph.TurnUturn
        ManeuverKind.Stairs -> Glyph.TurnStairs
        ManeuverKind.Arrive -> Glyph.TurnArrive
        ManeuverKind.Other -> Glyph.TurnGeneric
    }

/** Close enough to read the street names around the walker. */
private const val FOLLOW_ZOOM = 17.0
private const val DONE_SEED = 23
private const val HALO_ALPHA = 0.85f

/**
 * Numbers that count must not jitter. The hand font's digits are proportional, like those of
 * running text; this asks for its tabular forms, of one width, and the same of a font standing in
 * for it (a script the hand font does not cover).
 */
private const val TABULAR = "tnum"

/** For tests: the banner, the room the map keeps between it and the card, the card's place and the bar. */
internal const val BannerTag = "walk-banner"
internal const val MapRoomTag = "walk-map-room"
internal const val PassingTag = "walk-passing"
internal const val BarTag = "walk-bar"

/**
 * For tests: where the walk puts the map attribution's "i", as it tells the map: its target's end
 * and bottom from the window's edges. Not set at the destination, where the map puts it itself.
 */
internal val AttributionTargetKey = SemanticsPropertyKey<PaddingValues>("AttributionTarget")

/** For tests: how the walk fits the bar and the map buttons below the banner; not set at the destination. */
internal val WalkFitKey = SemanticsPropertyKey<WalkFit>("WalkFit")

private val RailWidth = 24.dp
private val RailMargin = 8.dp
private val BannerMinHeight = 72.dp

/** Round the banner's ink surface, above and below it: the map shows there. */
private val BannerMargin = 8.dp

/** Inside the banner's ink surface, above and below its texts. */
private val BannerPadding = 12.dp
private val BannerGlyphSize = 40.dp
private val MapButtonSize = 48.dp
private val MapButtonMargin = 12.dp
private val MapButtonGap = 12.dp
private val ThumbnailSize = 56.dp

/** Above and below the passing card's paper. */
private val CardMargin = 8.dp

/** Inside the passing card's paper, round its picture and its texts. */
private val CardPadding = 12.dp

/** The least height of a touch target: the passing card's paper is never lower ([ThumbnailPolicy]). */
private val TouchTarget = 48.dp

/**
 * Beside the map buttons the passing card's title shows at least this many of its first letters,
 * and the ellipsis after them: a readable start ([rememberTitleStart]). At the largest text, that
 * is "mem…" of a "memorial".
 */
private const val TitleStartLetters = 3

/** What a text cut short ends with ([TextOverflow.Ellipsis]): the horizontal ellipsis. */
private const val ELLIPSIS = "\u2026"
private val PanelRadius = 28.dp

/** Above the bar's first text. */
private val PanelTopPadding = 14.dp

/**
 * The most of the window the card and the bar may take together, so the map keeps room; only the
 * least of the card goes beyond it ([WalkLayout]). At the destination the panel's content may take
 * as much, and the system bars' padding below it comes on top: the cap is for content
 * ([ArrivedPanel]). While walking the bar's padding counts against it: there the cap cuts no
 * letter, it only decides how far the card grows beyond its least (which of its label, category and
 * second line of its title it shows), and with that where the buttons beside the card and the "i"
 * above them go.
 */
private const val BottomShare = 0.5f

/** How far in at most the edge of a scrolling area that has more beyond it fades ([scrollEdgeFade]), as the plan panel's. */
private val ScrollEdgeFade = 24.dp

/** How far in at least it fades: about as far as the tails of body text reach below its baseline at the largest font size. */
private val ScrollEdgeFadeLeast = 8.dp
