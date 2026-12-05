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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brokoli5191.umweg.core.design.component.InkButton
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
import app.brokoli5191.umweg.core.design.stop.glyph
import app.brokoli5191.umweg.core.design.stop.hasOwnTitle
import app.brokoli5191.umweg.core.design.stop.label
import app.brokoli5191.umweg.core.design.stop.title
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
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
    var bannerHeight by remember { mutableIntStateOf(0) }
    var bottomHeight by remember { mutableIntStateOf(0) }
    val mapStops = (state.stops.map { it.poi } + state.others).map { MapStop(it.id, it.position, it.category.glyph, it.title()) }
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

    val density = LocalDensity.current
    val contentPadding = with(density) {
        PaddingValues(
            start = if (state.arrived) 0.dp else RailWidth + RailMargin,
            top = if (state.arrived) 0.dp else bannerHeight.toDp(),
            bottom = bottomHeight.toDp(),
        )
    }
    Box(modifier.fillMaxSize().background(colors.paper)) {
        UmwegMap(
            Modifier.fillMaxSize(),
            state = mapState,
            overlay = overlay,
            contentPadding = contentPadding,
            onStopClick = actions::onStopClick,
            // The map buttons sit where the attribution's "i" would be: it goes beside them.
            attributionEndInset = if (state.arrived) 0.dp else MapButtonSize + MapButtonMargin,
        )
        Column(Modifier.fillMaxSize()) {
            if (!state.arrived) Banner(state, Modifier.onSizeChanged { bannerHeight = it.height })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!state.arrived) {
                    ProgressRail(
                        stops = state.stops,
                        walked = state.walked,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                            .padding(start = RailMargin, top = 12.dp, bottom = 12.dp)
                            .fillMaxHeight(),
                    )
                    MapButtons(
                        state = state,
                        actions = actions,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                            .padding(MapButtonMargin),
                    )
                }
            }
            Column(Modifier.onSizeChanged { bottomHeight = it.height }) {
                AnimatedContent(
                    targetState = state.passing.takeUnless { state.arrived },
                    transitionSpec = {
                        val rise = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow, IntOffset.VisibilityThreshold)
                        (slideInVertically(rise) { it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut()) using SizeTransform(clip = false)
                    },
                    contentKey = { it?.id },
                    label = "passing",
                ) { stop ->
                    if (stop != null) PassingCard(stop, onClick = { actions.onStopClick(stop.id) })
                }
                if (state.arrived) {
                    ArrivedPanel(state.reachedCount, onDone = actions::onEnd)
                } else {
                    BottomBar(state, onEnd = actions::onEnd)
                }
            }
        }
    }
    state.selected?.let { StopSheet(it, onDismiss = actions::onStopDismiss) }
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
                    style = MaterialTheme.typography.bodyLarge,
                    color = content,
                )
            } else {
                Text(
                    text = Formats.distance(next.distanceMeters, locale, units),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 28.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp,
                        fontFeatureSettings = TABULAR,
                    ),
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
    Canvas(
        modifier
            .width(RailWidth)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(walked, 0f..1f)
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

/** The eye toggle for the places off the route and, once the map was moved by hand, recenter. */
@Composable
private fun MapButtons(state: NavigateUiState, actions: NavigateActions, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!state.following) {
            val description = stringResource(R.string.nav_recenter)
            Box(
                Modifier
                    .size(MapButtonSize)
                    .clip(CircleShape)
                    .background(colors.paperRaised)
                    .border(1.dp, colors.hairline, CircleShape)
                    .clickable(role = Role.Button) { actions.onFollowChange(true) }
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon(Glyph.UiRecenter, contentDescription = null)
            }
        }
        val shown = state.showOthers
        val description = stringResource(R.string.nav_others)
        Box(
            Modifier
                .size(MapButtonSize)
                .clip(CircleShape)
                .background(if (shown) colors.pen else colors.paperRaised)
                .border(1.dp, if (shown) colors.pen else colors.hairline, CircleShape)
                .toggleable(value = shown, role = Role.Switch, onValueChange = actions::onShowOthersChange)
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
}

/** "You're passing": picture, title and category of the stop within reach; opens its sheet. */
@Composable
private fun PassingCard(stop: Poi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val category = stringResource(stop.category.label)
    val shape = MaterialTheme.shapes.large
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(shape)
            .background(colors.paperRaised)
            .border(1.dp, colors.hairline, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .clickable(onClickLabel = stringResource(R.string.nav_open_stop), role = Role.Button, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(stop)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.nav_passing), style = MaterialTheme.typography.labelMedium, color = colors.inkMuted, maxLines = 2)
            HandTitle(stop.title(), style = MaterialTheme.typography.titleLarge, maxLines = 2)
            if (stop.hasOwnTitle) {
                Text(category, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted, maxLines = 1)
            }
        }
    }
}

/** The stop's picture once its license is known, else its category glyph. */
@Composable
private fun Thumbnail(stop: Poi) {
    val colors = UmwegTheme.colors
    val image = stop.image?.takeIf { it.license != null }
    Box(
        Modifier
            .size(ThumbnailSize)
            .clip(MaterialTheme.shapes.small)
            .background(colors.paper),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null && !LocalInspectionMode.current) {
            WebPicture(image.url, contentDescription = null, modifier = Modifier.size(ThumbnailSize))
        } else {
            GlyphIcon(stop.category.glyph, contentDescription = null)
        }
    }
}

/** Time and distance left, the arrival time, the extra time of the detours ahead, and the end button. */
@Composable
private fun BottomBar(state: NavigateUiState, onEnd: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val system = rememberSystemLocale()
    val arrival = Formats.timeOfDay(state.arrivalMillis, locale, is24Hour = Formats.is24Hour(LocalContext.current, system))
    val numbers = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = TABULAR)
    Panel(modifier) {
        Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(
                    text = Formats.duration(state.remainingSeconds, locale),
                    style = numbers.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
                    color = colors.ink,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.nav_remaining, Formats.distance(state.remainingMeters, locale, UnitSystem.forDevice(locale, system)), stringResource(R.string.nav_arrival, arrival)),
                    style = numbers.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = colors.inkMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // A hairline between the two: side by side, "41 min" and "walked" would read as one phrase.
            Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).width(1.dp).fillMaxHeight().background(colors.hairline))
            Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.End) {
                val extra = when (val extra = state.extra) {
                    ExtraTime.Direct -> stringResource(R.string.nav_extra_direct)
                    ExtraTime.Done -> stringResource(R.string.nav_extra_done)
                    is ExtraTime.Left -> stringResource(R.string.nav_extra, Formats.duration(extra.seconds, locale))
                }
                Text(extra, style = numbers.copy(fontSize = 18.sp, lineHeight = 24.sp), color = colors.ink, maxLines = 2)
                // "no detour" reads on its own; under "detour" it would say "direct detour".
                if (state.extra != ExtraTime.Direct) {
                    Text(stringResource(R.string.nav_detour), style = MaterialTheme.typography.labelMedium, color = colors.inkMuted, maxLines = 1)
                }
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onEnd) {
                GlyphIcon(Glyph.UiEnd, contentDescription = stringResource(R.string.nav_end))
            }
        }
    }
}

/** At the destination: a word, the stops passed, and the way back to planning. */
@Composable
private fun ArrivedPanel(reachedCount: Int, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val colors = UmwegTheme.colors
    Panel(modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        HandTitle(stringResource(R.string.nav_arrived), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.headlineSmall)
        if (reachedCount > 0) {
            Text(
                text = pluralStringResource(R.plurals.nav_arrived_stops, reachedCount, reachedCount),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.inkMuted,
            )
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

/** Tabular figures, so the numbers do not jitter as they count. */
private const val TABULAR = "tnum"

private val RailWidth = 24.dp
private val RailMargin = 8.dp
private val BannerMinHeight = 72.dp
private val BannerGlyphSize = 40.dp
private val MapButtonSize = 48.dp
private val MapButtonMargin = 12.dp
private val ThumbnailSize = 56.dp
private val PanelRadius = 28.dp
