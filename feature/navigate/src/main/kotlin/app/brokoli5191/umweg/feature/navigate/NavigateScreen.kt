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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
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
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.text.PartsText
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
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

    // The whole walk until the first position, then the walker, until the map is moved by
    // hand; at the destination, the whole walk again.
    LaunchedEffect(Unit) {
        if (state.position == null && state.route.isNotEmpty()) mapState.showAll(state.route)
    }
    val position = state.position?.position
    LaunchedEffect(state.following, position) {
        if (state.following && position != null) mapState.center(position, FOLLOW_ZOOM)
    }
    LaunchedEffect(state.arrived) {
        if (state.arrived && state.route.isNotEmpty()) mapState.showAll(state.route)
    }
    val currentActions by rememberUpdatedState(actions)
    LaunchedEffect(mapState) {
        snapshotFlow { mapState.gestureMoves }.drop(1).collect { currentActions.onFollowChange(false) }
    }

    WalkLayout(
        arrived = state.arrived,
        modifier = modifier.fillMaxSize().background(colors.paper),
        map = { contentPadding, attributionEndInset ->
            UmwegMap(
                Modifier.fillMaxSize().semantics { this[AttributionEndInsetKey] = attributionEndInset },
                state = mapState,
                overlay = overlay,
                contentPadding = contentPadding,
                onStopClick = actions::onStopClick,
                attributionEndInset = attributionEndInset,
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
                if (stop != null) PassingCard(stop, onClick = { actions.onStopClick(stop.id) })
            }
        },
        bar = {
            if (state.arrived) {
                ArrivedPanel(state.reachedCount, onDone = actions::onEnd, modifier = Modifier.testTag(BarTag))
            } else {
                BottomBar(state, onEnd = actions::onEnd, modifier = Modifier.testTag(BarTag))
            }
        },
    )
    state.selected?.let { StopSheet(it, onDismiss = actions::onStopDismiss, loading = state.selectedLoading) }
}

/**
 * The walk screen, measured in one pass so that nothing is measured in one frame and read in the
 * next: the map fills the window, the [banner] sits at the top, the [bar] at the bottom with the
 * passing [card] above it, and the map's room between the banner and the card holds the progress
 * rail ([room]) and the map [buttons] (recenter, when shown, then the eye).
 *
 * The card and the bar take at most [BottomShare] of the window together, so the map keeps room;
 * the bar is never cut for the card. The map buttons keep their whole 48 dp target in every case
 * and cover nothing, and the card gives way to them first:
 * - The buttons sit at the bottom end of the room, [MapButtonMargin] above the card (or the bar),
 *   one above the other where the room holds both, else side by side (the eye at the end). The
 *   card gets what is left after a row of buttons, and gives up its label, its category and the
 *   second line of its title, in that order (see [PassingTexts]).
 * - Where even the least of the card (its picture and one line of the title) leaves no row of
 *   buttons above it, as on a phone on its side at large text with its system bars, the card
 *   keeps that least and is narrower, and the buttons sit side by side beside it, at the end.
 * - Where the banner and the bar leave no row of buttons between them at all, card or not (a long
 *   instruction on such a phone), the bar is narrower and the buttons sit side by side beside it.
 *
 * Which of these it is, and the inset of the map attribution's "i" that goes with it, are decided
 * here, while measuring, on the room the card leaves once it has arrived: no frame shows another
 * arrangement, the buttons do not change places while the card slides in or out, and as they are
 * only placed elsewhere, never composed again, keyboard focus on them stays where it was. The map
 * is composed last, with the padding the banner and the card and bar leave it.
 */
@Composable
private fun WalkLayout(
    arrived: Boolean,
    modifier: Modifier,
    map: @Composable (contentPadding: PaddingValues, attributionEndInset: Dp) -> Unit,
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
        // Composed in reading order: TalkBack and keyboard focus follow it, and the placing below.
        val bannerMeasurable = if (arrived) null else subcompose(WalkSlot.Banner, banner).firstOrNull()
        val roomMeasurable = if (arrived) null else subcompose(WalkSlot.Room, room).firstOrNull()
        val buttonMeasurables = if (arrived) emptyList() else subcompose(WalkSlot.Buttons, buttons)
        val cardMeasurable = subcompose(WalkSlot.Card, card).first()
        val barMeasurable = subcompose(WalkSlot.Bar, bar).first()

        val bannerPlaceable = bannerMeasurable?.measure(Constraints(maxWidth = width, maxHeight = height))
        val top = bannerPlaceable?.height ?: 0
        val most = min((height * BottomShare).roundToInt(), height - top).coerceAtLeast(0)

        val buttonPlaceables = buttonMeasurables.map { it.measure(Constraints()) }
        val gap = MapButtonGap.roundToPx()
        val margin = MapButtonMargin.roundToPx()
        val between = gap * (buttonPlaceables.size - 1).coerceAtLeast(0)
        val rowWidth = buttonPlaceables.sumOf { it.width } + between
        val rowHeight = buttonPlaceables.maxOfOrNull { it.height } ?: 0
        val columnWidth = buttonPlaceables.maxOfOrNull { it.width } ?: 0
        val columnHeight = buttonPlaceables.sumOf { it.height } + between
        // A row of buttons in the room needs its height and the margin below it; it gives up the margin above.
        val rowRoom = rowHeight + margin
        // Laid out from the end edge, inside the system bars there; placeRelative mirrors it.
        val endInset = if (layoutDirection == LayoutDirection.Ltr) safeDrawing.getRight(this, layoutDirection) else safeDrawing.getLeft(this, layoutDirection)
        val groupEnd = width - endInset - margin

        // No row of buttons fits between the banner and the bar at its whole width: they go beside the bar.
        val besideBar = buttonPlaceables.isNotEmpty() && height - top - min(barMeasurable.maxIntrinsicHeight(width), most) < rowRoom
        // The bar's paper reaches under the system bars: beside the buttons it ends a margin before them.
        val barWidth = if (besideBar) (groupEnd - rowWidth - margin).coerceAtLeast(0) else width
        val barPlaceable = barMeasurable.measure(Constraints(maxWidth = barWidth, maxHeight = most))
        val barTop = height - barPlaceable.height
        // What the card and the map's room share.
        val free = (barTop - top).coerceAtLeast(0)

        val cardLeast = cardMeasurable.minIntrinsicHeight(width)
        // No row of buttons fits above the card at its least: they go beside the card.
        val besideCard = !besideBar && buttonPlaceables.isNotEmpty() && cardLeast > 0 && free - cardLeast < rowRoom
        val inRoom = buttonPlaceables.isNotEmpty() && !besideBar && !besideCard
        // The card keeps the system bars outside its paper, so this leaves a margin before the buttons whatever they are.
        val cardWidth = if (besideCard) (width - rowWidth - margin).coerceAtLeast(0) else width
        // Up to the cap, at least its least: that it keeps even beyond the cap, over the map's room.
        val cardMost = max(most - barPlaceable.height, cardLeast)
        val cardRoom = when {
            besideCard -> min(cardLeast, free)
            inRoom -> min(cardMost, free - rowRoom)
            else -> min(cardMost, free)
        }.coerceAtLeast(0)
        val cardSettled = if (cardLeast == 0) 0 else min(cardMeasurable.maxIntrinsicHeight(cardWidth), cardRoom)
        val cardPlaceable = cardMeasurable.measure(Constraints(maxWidth = cardWidth, maxHeight = cardRoom))
        val stackTop = barTop - cardPlaceable.height
        val roomHeight = (stackTop - top).coerceAtLeast(0)
        val stacked = inRoom && buttonPlaceables.size > 1 && free - cardSettled >= columnHeight + margin

        val positions = when {
            // In the middle of the bar's height above the system bar.
            besideBar -> row(buttonPlaceables, groupEnd, top = barTop + (height - safeDrawing.getBottom(this) - barTop - rowHeight).coerceAtLeast(0) / 2, gap)
            // In the middle of the place the card has once it has arrived; never on the bar.
            besideCard -> row(buttonPlaceables, groupEnd, top = barTop - (max(cardRoom, rowHeight) + rowHeight) / 2, gap)
            stacked -> column(buttonPlaceables, groupEnd - columnWidth, bottom = stackTop - margin, gap)
            // The margin below gives way only should the room be a little short of a row after all.
            else -> row(buttonPlaceables, groupEnd, top = stackTop - rowHeight - min(margin, (roomHeight - rowHeight).coerceAtLeast(0)), gap)
        }
        // The map attribution's "i" sits at the bottom end of the room: beside the buttons when they are there.
        val attributionEndInset = when {
            !inRoom -> 0
            stacked -> columnWidth + margin
            else -> rowWidth + margin
        }

        val roomPlaceable = roomMeasurable?.measure(Constraints.fixed(width, roomHeight))
        val contentPadding = PaddingValues(
            start = if (arrived) 0.dp else RailWidth + RailMargin,
            top = top.toDp(),
            bottom = (height - stackTop).toDp(),
        )
        val mapPlaceable = subcompose(WalkSlot.Map) { map(contentPadding, attributionEndInset.toDp()) }.first()
            .measure(Constraints.fixed(width, height))
        layout(width, height) {
            // Placed in reading order (the map below the rest), which is also the order of keyboard focus.
            mapPlaceable.place(0, 0)
            bannerPlaceable?.placeRelative(0, 0)
            roomPlaceable?.placeRelative(0, top)
            // Above the rest: should a window ever be too short for them, the buttons stay whole and in reach.
            buttonPlaceables.forEachIndexed { i, placeable -> placeable.placeRelative(positions[i], zIndex = 1f) }
            cardPlaceable.placeRelative(0, stackTop)
            barPlaceable.placeRelative(0, barTop)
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
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(shape)
            .background(surface)
            .then(if (colors.isDark) Modifier.border(1.dp, colors.ink, shape) else Modifier)
            .heightIn(min = BannerMinHeight)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(next?.maneuver?.kind?.glyph ?: Glyph.TurnGeneric, contentDescription = null, tint = content, size = BannerGlyphSize)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            if (next == null) {
                Text(
                    text = stringResource(if (state.rerouting) R.string.nav_rerouting else R.string.nav_waiting),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    // No lone last word on a line at large text, and no hyphens in a short sentence ("neu-" "en Weg").
                    style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading, hyphens = Hyphens.None),
                    color = content,
                )
            } else {
                Text(
                    text = Formats.distance(next.distanceMeters, locale, units),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = TABULAR),
                    color = content,
                    maxLines = 1,
                )
                Text(
                    text = next.maneuver.instruction,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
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
 * The walk as a thin line from the start (bottom) to the destination (top): the part walked in
 * pen, the rest dimmed, the stops as small glyphs (muted once passed), the walker as a dot.
 */
@Composable
private fun ProgressRail(stops: List<RailStop>, walked: Float, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val stopGlyph = painterResource(Glyph.MarkerRailStop.drawable)
    val description = stringResource(R.string.nav_progress)
    // The places passed, not the percentage: that changes with every fix and TalkBack would keep talking.
    val passed = if (stops.isEmpty()) null else pluralStringResource(R.plurals.nav_progress_state, stops.size, stops.count { it.reached }, stops.size)
    Canvas(
        modifier
            .width(RailWidth)
            .semantics {
                contentDescription = description
                if (passed != null) stateDescription = passed
            },
    ) {
        val x = size.width / 2
        val glyph = Glyph.MarkerRailStop.size.toPx()
        val top = glyph / 2
        val bottom = size.height - glyph / 2
        if (bottom <= top) return@Canvas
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
 * title's second line ([PassingTexts]).
 */
@Composable
private fun PassingCard(stop: Poi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val category = stop.category.displayLabel()
    val label = stringResource(R.string.nav_passing)
    val shape = MaterialTheme.shapes.large
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(shape)
            .background(colors.paperRaised)
            .border(1.dp, colors.hairline, shape)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                // The label is said first, shown or not (a text that is not placed is said last).
                text = AnnotatedString(label)
            }
            .clickable(onClickLabel = stringResource(R.string.nav_open_stop), role = Role.Button, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(stop)
        Spacer(Modifier.width(14.dp))
        PassingTexts(Modifier.weight(1f)) {
            Text(label, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelMedium, color = colors.inkMuted, maxLines = 2)
            HandTitle(stop.title(), style = MaterialTheme.typography.titleLarge, maxLines = 2)
            if (stop.hasOwnTitle) {
                Text(category, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted, maxLines = 1)
            }
        }
    }
}

/**
 * The label, the title and the category of the passing card, one under the other, in the height
 * the card has. When they do not all fit, the label is left out first, then the category; the
 * title keeps what is left, at least one line (ellipsized). A text left out is still measured,
 * only not placed: it stays part of what the card says to a screen reader (the label is said by
 * the card itself). The least height, one line of the title, is the [WalkLayout]'s measure of
 * how small the card may get.
 */
@Composable
private fun PassingTexts(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier, PassingTextsPolicy)
}

private object PassingTextsPolicy : MeasurePolicy {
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
                placeable.place(0, y)
                y += placeable.height
            }
        }
    }

    /** One line of the title: at an unbounded width it takes one. */
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables[1].minIntrinsicHeight(Constraints.Infinity)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.sumOf { it.maxIntrinsicHeight(width) }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOf { it.minIntrinsicWidth(height) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOf { it.maxIntrinsicWidth(height) }
}

/** The stop's picture once its license is known, else its category glyph. */
@Composable
private fun Thumbnail(stop: Poi) {
    val colors = UmwegTheme.colors
    // A picture that fails to load gives way to the category glyph, as a place without one has.
    var failedUrl by remember(stop.id) { mutableStateOf<String?>(null) }
    val image = stop.image?.takeIf { it.license != null && it.url != failedUrl }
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
}

/**
 * Time and distance left, the arrival time, the extra time of the detours ahead, and the end button.
 * Every value is joined by no-break spaces and has no hyphens, so a value is never split: when the
 * extra time does not fit whole beside the time left, it moves under it, at the end.
 */
@Composable
private fun BottomBar(state: NavigateUiState, onEnd: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val system = rememberSystemLocale()
    val arrival = Formats.timeOfDay(state.arrivalMillis, locale, is24Hour = Formats.is24Hour(LocalContext.current, system))
    val type = MaterialTheme.typography
    fun numbers(style: TextStyle) = style.copy(fontFeatureSettings = TABULAR, hyphens = Hyphens.None)
    Panel(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimeAndExtra(Modifier.weight(1f)) {
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Text(
                        text = Formats.duration(state.remainingSeconds, locale),
                        style = numbers(type.titleLarge).copy(fontWeight = FontWeight.Medium),
                        color = colors.ink,
                        maxLines = 1,
                    )
                    PartsText(
                        parts = listOf(Formats.distance(state.remainingMeters, locale, UnitSystem.forDevice(locale, system)), stringResource(R.string.nav_arrival, arrival)),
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
                        Text(extra, style = numbers(type.bodyLarge), color = colors.ink, maxLines = 2)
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
 * Two blocks, the time left and the extra time: side by side (the extra one at the end) when both
 * fit whole in the width, else the second under the first, at the end. So no value is ever
 * squeezed, split or cut to make them share a line. (A FlowRow does not do this, and a text's
 * minimum intrinsic width breaks at no-break spaces, so it cannot tell what fits.)
 */
@Composable
private fun TimeAndExtra(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val (time, extra) = measurables
        val width = constraints.maxWidth
        val extraWidth = extra.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(width)
        val beside = time.maxIntrinsicWidth(Constraints.Infinity) + extraWidth <= width
        val extraPlaceable = extra.measure(Constraints(maxWidth = extraWidth))
        val timePlaceable = time.measure(Constraints(maxWidth = if (beside) width - extraWidth else width))
        if (beside) {
            val height = maxOf(timePlaceable.height, extraPlaceable.height)
            layout(width, height) {
                timePlaceable.place(0, (height - timePlaceable.height) / 2)
                extraPlaceable.place(width - extraWidth, (height - extraPlaceable.height) / 2)
            }
        } else {
            layout(width, timePlaceable.height + extraPlaceable.height) {
                timePlaceable.place(0, 0)
                extraPlaceable.place(width - extraWidth, timePlaceable.height)
            }
        }
    }
}

/**
 * At the destination: a word, the stops passed, and the way back to planning. Where the panel's
 * room runs out (large text on a small phone), the words scroll: the button is measured first
 * and keeps its size, so its outline cuts no letter.
 */
@Composable
private fun ArrivedPanel(reachedCount: Int, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    Panel(modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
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

/** The bottom panel: raised paper with a 28 dp top radius and an ink hairline instead of a shadow. */
@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = UmwegTheme.colors
    val shape = RoundedCornerShape(topStart = PanelRadius, topEnd = PanelRadius)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.paperRaised)
            .border(1.dp, colors.hairline, shape)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
        content = content,
    )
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

/** For tests: the room the map keeps free for its attribution's "i" at the end edge, beside the map buttons. */
internal val AttributionEndInsetKey = SemanticsPropertyKey<Dp>("AttributionEndInset")

private val RailWidth = 24.dp
private val RailMargin = 8.dp
private val BannerMinHeight = 72.dp
private val BannerGlyphSize = 40.dp
private val MapButtonSize = 48.dp
private val MapButtonMargin = 12.dp
private val MapButtonGap = 12.dp
private val ThumbnailSize = 56.dp
private val PanelRadius = 28.dp

/**
 * The most of the window the card and the bar may take together, so the map keeps room; only the
 * least of the card goes beyond it ([WalkLayout]).
 */
private const val BottomShare = 0.5f
