package app.brokoli5191.umweg.feature.navigate

import android.content.res.Configuration
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.then
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.format.Formats
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.brokoli5191.umweg.core.design.R as DesignR

/**
 * The map buttons of the walk, recenter (once the map was moved by hand) and the eye for the places
 * off the route, and the bottom bar: on small and typical phones held upright, on phones on their
 * side and in a split screen, at font scales from 1.0 to 2.0, with and without the passing card,
 * and under no system bars, a status bar with a gesture bar of 16 or 24 dp, or a status bar with a
 * 3-button bar of 48 dp (at the bottom, or at either side with the phone on its side). Each button
 * keeps a whole 48 x 48 dp target inside the window and its bars, and covers nothing: not the
 * banner, the card, the bar, the rail, the other button, the map attribution or its "i". The "i"
 * leads the buttons wherever they are: its 48 dp target is inside the window and its bars too,
 * meets no button, and its icon shows over the map, not under the banner, the card or the bar, in
 * either direction. The bar keeps its time left, extra time, "detour" and end button whole, and
 * shows its distance and arrival line where that fits whole with a row of buttons, else the line's
 * arrival part where that fits, else neither; screen readers still say the whole line. The card
 * outranks the line: with a stop to pass, the bar keeps all of it, or its arrival part, only where
 * that leaves the card a place, or where leaving it out would not either. Beside the buttons the
 * card's title shows at least its readable start, its first three letters and the ellipsis: where
 * the "i" in their row would leave it narrower, the "i" goes a gap above the eye, and where that
 * is not below the banner, the card has no place there. Only where the window is too
 * short for the banner, the bar without that line and a row of buttons ([WalkFit.TooShort], in
 * the windows of [tooShort]) do the buttons go over the room's edges, and there they cover no text
 * either: where they would, the banner leaves out lines of its instruction, which screen readers
 * still say whole. The bar's values are whole everywhere. Where everything goes is known from the
 * first frame, moving the buttons keeps the keyboard focus where it is, and the keyboard focus goes
 * through the screen in reading order.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WalkMapButtonsTest {
    @get:Rule
    val compose = createComposeRule()

    /** System bars in dp: a status bar at the top, a navigation bar at the bottom or at a side. */
    private data class Bars(val name: String, val top: Int = 0, val bottom: Int = 0, val left: Int = 0, val right: Int = 0)

    private val noBars = Bars("no bars")
    private val gesture16 = Bars("a status bar and a gesture bar of 16 dp", top = 24, bottom = 16)
    private val gesture24 = Bars("a status bar and a gesture bar of 24 dp", top = 24, bottom = 24)
    private val threeButtonsAtTheBottom = Bars("a status bar and a 3-button bar at the bottom", top = 24, bottom = 48)

    /** The bars of each kind of navigation. On its side, a phone has its 3-button bar at a side, mostly the end. */
    private fun allBars(onItsSide: Boolean, direction: LayoutDirection): List<Bars> {
        val ltr = direction == LayoutDirection.Ltr
        return listOf(noBars, gesture16, gesture24) + if (onItsSide) {
            listOf(
                Bars("a status bar and a 3-button bar at the end", top = 24, left = if (ltr) 0 else 48, right = if (ltr) 48 else 0),
                Bars("a status bar and a 3-button bar at the start", top = 24, left = if (ltr) 48 else 0, right = if (ltr) 0 else 48),
            )
        } else {
            listOf(threeButtonsAtTheBottom)
        }
    }

    /**
     * A font scale: the test override's, which makes all text that much larger, or the system's
     * curve, by which large text grows less than small text, as on a phone.
     */
    private data class Scale(val value: Float, val curve: Boolean = false) {
        override fun toString() = if (curve) "font $value on the system's curve" else "font $value"
    }

    private val scales = listOf(1f, 1.15f, 1.3f, 1.5f, 1.8f, 2f).map { Scale(it) } + listOf(Scale(1.3f, curve = true), Scale(2f, curve = true))

    /** A short instruction, and one that takes two lines on a phone on its side at large text, three upright. */
    private val turns = listOf(
        Maneuver(ManeuverKind.Left, "Turn left.", 100.0, 80.0, pathIndex = 1),
        Maneuver(ManeuverKind.Left, "Turn left into Elmwyn Lane, then keep right past the fountain.", 100.0, 80.0, pathIndex = 1),
    )

    /**
     * The windows of the sweeps that are, at some font scales and bars, too short for the banner,
     * the bar without its distance and arrival line and a row of buttons ([WalkFit.TooShort]): a
     * split screen 320 dp tall, from font 1.0. No other window of them is: a phone on its side
     * 320 dp tall, at font 2.0 with a gesture bar and a long instruction, would be with the whole
     * banner, which keeps one line of the instruction there so that the buttons fit beside the bar.
     */
    private val tooShort = setOf(360 to 320)

    /**
     * The windows of the sweeps where, at some font scales and bars, the banner leaves out lines of
     * its instruction so that the buttons cover none of its text: those 320 dp tall.
     */
    private val bannerGivesWay = setOf(360 to 320, 568 to 320, 690 to 320)

    /** A long name: the card's title takes two lines where it can. */
    private val stop = Poi("p", Category.Historic, TestWalk.start, Attribution(SourceKind.OpenStreetMap), name = "Memorial to the Fallen of the Parishes of Elmwyn and Quillgate")

    private fun walking(card: Boolean, movedByHand: Boolean, turn: Maneuver = turns.last()) = NavigateUiState(
        route = listOf(TestWalk.start, TestWalk.end),
        destination = TestWalk.end,
        position = Fix(TestWalk.start, bearing = 0f, accuracyMeters = 5f),
        next = UpcomingManeuver(index = 1, maneuver = turn, distanceMeters = 120.0),
        remainingMeters = 3_080.0,
        remainingSeconds = 41 * 60.0,
        arrivalMillis = 1_780_324_500_000L,
        extra = ExtraTime.Left(372.0),
    ).copy(passing = stop.takeIf { card }, following = !movedByHand)

    /** The stops opened, by their ids. */
    private val opened = mutableListOf<String>()

    private val actions = object : NavigateActions {
        override fun onEnd() = Unit
        override fun onShowOthersChange(show: Boolean) = Unit
        override fun onFollowChange(follow: Boolean) = Unit
        override fun onStopClick(id: String) {
            opened += id
        }
        override fun onStopDismiss() = Unit
    }

    private var state by mutableStateOf(walking(card = false, movedByHand = false))
    private var bars by mutableStateOf(noBars)
    private var scale by mutableStateOf(Scale(1f))
    private lateinit var inputMode: InputModeManager
    private lateinit var focusManager: FocusManager
    private lateinit var view: View

    private val density get() = RuntimeEnvironment.getApplication().resources.displayMetrics.density
    private fun string(id: Int, vararg args: Any) = RuntimeEnvironment.getApplication().getString(id, *args)
    private val locale get() = RuntimeEnvironment.getApplication().resources.configuration.locales[0]

    /** The bar's texts for [state]. */
    private val timeLeft get() = Formats.duration(state.remainingSeconds, locale)
    private val extraTime get() = string(R.string.nav_extra, Formats.duration(372.0, locale))

    private fun insets(bars: Bars): WindowInsetsCompat {
        fun px(dp: Int) = (dp * density).roundToInt()
        return WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(bars.top), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(px(bars.left), 0, px(bars.right), px(bars.bottom)))
            .build()
    }

    /** The window's height in dp, which [show] sets and a test may change from then on. */
    private var windowHeightDp by mutableStateOf(0)

    /** Draws the walk in a window of the given size; [bars], [scale], [state] and [windowHeightDp] change it from then on. */
    private fun show(widthDp: Int, heightDp: Int, direction: LayoutDirection = LayoutDirection.Ltr) {
        windowHeightDp = heightDp
        compose.setContent {
            inputMode = LocalInputModeManager.current
            CompositionLocalProvider(LocalInspectionMode provides true) {
                // The font scale and the direction inside the insets: those draw in a view of their own.
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.WindowInsets(insets(bars)) then
                        DeviceConfigurationOverride.FontScale(if (scale.curve) 1f else scale.value) then
                        DeviceConfigurationOverride.LayoutDirection(direction),
                ) {
                    focusManager = LocalFocusManager.current
                    view = LocalView.current
                    OnTheSystemsCurve(scale) {
                        UmwegTheme { Box(Modifier.size(widthDp.dp, windowHeightDp.dp)) { NavigateScreen(state, actions) } }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun OnTheSystemsCurve(scale: Scale, content: @Composable () -> Unit) {
        if (!scale.curve) return content()
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        val curved = remember(context, configuration, scale) {
            Density(context.createConfigurationContext(Configuration(configuration).apply { fontScale = scale.value }))
        }
        CompositionLocalProvider(LocalDensity provides curved, content = content)
    }

    private fun one(matcher: SemanticsMatcher, merged: Boolean = false): SemanticsNode? {
        val nodes = compose.onAllNodes(matcher, useUnmergedTree = !merged).fetchSemanticsNodes()
        assertTrue("one node at most: ${matcher.description}", nodes.size <= 1)
        return nodes.firstOrNull()
    }

    /**
     * The attribution's "i" (MapLibre's control, which does not run here) where the walk puts it, by
     * what it tells the map: its 48 dp target, inset from the window's end and bottom edges.
     */
    private fun attributionTarget(widthDp: Int, heightDp: Int, direction: LayoutDirection): Rect {
        val place = one(SemanticsMatcher.keyIsDefined(AttributionTargetKey))!!.config[AttributionTargetKey]
        val d = density
        val end = place.calculateEndPadding(direction).value
        val bottom = heightDp - place.calculateBottomPadding().value
        val (left, right) = if (direction == LayoutDirection.Ltr) widthDp - end - TARGET to widthDp - end else end to end + TARGET
        return Rect(left * d, (bottom - TARGET) * d, right * d, bottom * d)
    }

    /** The attribution's icon: in the middle of its [target]. */
    private fun icon(target: Rect): Rect = Rect(target.center, ICON * density / 2)

    /** How the walk fits the bar and the buttons under the banner, as it tells tests on the map. */
    private fun fit(): WalkFit = one(SemanticsMatcher.keyIsDefined(WalkFitKey))!!.config[WalkFitKey]

    /** Overlap by more than rounding. */
    private infix fun Rect.meets(other: Rect) =
        left < other.right - SLACK && other.left < right - SLACK && top < other.bottom - SLACK && other.top < bottom - SLACK

    /**
     * Where the map puts its attribution text, by the rules of UmwegMap in core/design: it starts
     * 12 dp after the rail's room and ends 10 dp above the card or the bar, and 8 dp before the "i"'s
     * [icon] where that is beside it (its top above the text's bottom), else 12 dp inside the bar at
     * the end. How many lines it takes is not known here, so it is taken up to the top of the map's
     * room.
     */
    private fun attributionText(widthDp: Int, heightDp: Int, bars: Bars, direction: LayoutDirection, icon: Rect, roomTop: Float, roomBottom: Float): Rect? {
        val d = density
        val ltr = direction == LayoutDirection.Ltr
        val endBar = (if (ltr) bars.right else bars.left).toFloat()
        val startBar = (if (ltr) bars.left else bars.right).toFloat()
        val bottom = max(bars.bottom.toFloat(), heightDp - roomBottom / d)
        val textBottom = heightDp - (bottom + 10f)
        if (textBottom <= roomTop / d) return null
        val iconInner = if (ltr) widthDp - icon.left / d else icon.right / d
        val fromEnd = if (icon.top / d < textBottom) iconInner + GAP else endBar + 12f
        val fromStart = startBar + RAIL_ROOM + 12f
        return if (ltr) Rect(fromStart * d, roomTop, (widthDp - fromEnd) * d, textBottom * d) else Rect(fromEnd * d, roomTop, (widthDp - fromStart) * d, textBottom * d)
    }

    /**
     * The attribution's "i" leads the [buttons]: its target is inside the window and clear of its
     * bars, a gap before a button on that button's start side and in line with it, and meets no
     * button; its icon shows over the map, neither under the banner's surface (inside its margin)
     * nor under the card or the bar. Only beside a card whose title it would leave narrower than
     * its readable start in the buttons' row is it a gap above the end button, the eye, instead.
     * With the buttons in the room or beside the card or the bar, the target meets nothing else
     * either; over the room's edges, it covers no text.
     */
    private fun assertAttributionLeadsTheButtons(case: String, widthDp: Int, heightDp: Int, bars: Bars, direction: LayoutDirection, buttons: List<Pair<String, Rect>>, overTheEdges: Boolean) {
        val d = density
        val target = attributionTarget(widthDp, heightDp, direction)
        val safe = Rect(bars.left * d, bars.top * d, (widthDp - bars.right) * d, (heightDp - bars.bottom) * d)
        assertTrue(
            "$case: the \"i\"'s target ($target) is not inside the window and clear of its bars ($safe)",
            target.left >= safe.left - SLACK && target.top >= safe.top - SLACK && target.right <= safe.right + SLACK && target.bottom <= safe.bottom + SLACK,
        )
        for ((name, b) in buttons) assertFalse("$case: the \"i\"'s target ($target) meets $name ($b)", target meets b)
        val gapBefore = { b: Rect -> if (direction == LayoutDirection.Ltr) b.left - target.right else target.left - b.right }
        val before = buttons.any { (_, b) -> abs(b.center.y - target.center.y) <= SLACK && abs(gapBefore(b) - GAP_TO_BUTTON * d) <= SLACK }
        val eye = buttons.first { it.first == "the eye" }.second
        val above = abs(eye.center.x - target.center.x) <= SLACK && abs(eye.top - GAP_TO_BUTTON * d - target.bottom) <= SLACK
        assertTrue("$case: the \"i\"'s target ($target) is neither $GAP_TO_BUTTON dp before a button in line with it nor above the eye: $buttons", before || above)
        if (above) {
            assertNotNull("$case: the \"i\" is above the eye without a card", shownCard())
            val inRow = titleBesideTheButtons(widthDp, bars, buttons.size, withAttribution = true)
            assertTrue(
                "$case: the \"i\" is above the eye, though in the buttons' row it would leave the card's title $inRow dp, its start ${titleStart() / d} dp",
                inRow < titleStart() / d,
            )
        }
        val icon = icon(target)
        val banner = one(hasTestTag(BannerTag))!!.boundsInRoot
        val bar = one(hasTestTag(BarTag))!!.boundsInRoot
        val card = shownCard()?.boundsInRoot
        assertTrue("$case: the \"i\" ($icon) is under the banner (to ${banner.bottom}, its surface ${BANNER_MARGIN} dp less)", icon.top >= banner.bottom - BANNER_MARGIN * d - SLACK)
        assertFalse("$case: the \"i\" ($icon) is under the bar ($bar)", icon meets bar)
        if (card != null) assertFalse("$case: the \"i\" ($icon) is under the card ($card)", icon meets card)
        val rail = shownRail()?.boundsInRoot
        val others = if (overTheEdges) {
            barTexts() + bannerTexts() + listOfNotNull(rail?.let { "the rail" to it })
        } else {
            listOfNotNull("the banner" to banner, "the bar" to bar, card?.let { "the card" to it }, rail?.let { "the rail" to it })
        }
        for ((other, r) in others) assertFalse("$case: the \"i\"'s target ($target) meets $other ($r)", target meets r)
    }

    /** The map buttons shown, by name. */
    private fun buttons(movedByHand: Boolean, case: String): List<Pair<String, Rect>> {
        val eye = one(hasContentDescription(string(R.string.nav_others)))!!.boundsInRoot
        val recenter = one(hasContentDescription(string(R.string.nav_recenter)))?.boundsInRoot
        assertEquals("$case: recenter shows once the map was moved by hand", movedByHand, recenter != null)
        return listOfNotNull("the eye" to eye, recenter?.let { "recenter" to it })
    }

    /** Each button a whole 48 x 48 dp target inside the window and clear of its bars, and the two apart. */
    private fun assertButtonsWhole(case: String, buttons: List<Pair<String, Rect>>, widthDp: Int, heightDp: Int, bars: Bars) {
        val d = density
        val safe = Rect(bars.left * d, bars.top * d, (widthDp - bars.right) * d, (heightDp - bars.bottom) * d)
        for ((name, b) in buttons) {
            assertTrue("$case: $name is ${b.width / d} x ${b.height / d} dp", b.width >= 48 * d - SLACK && b.height >= 48 * d - SLACK)
            assertTrue(
                "$case: $name ($b) is not inside the window and clear of its bars ($safe)",
                b.left >= safe.left - SLACK && b.top >= safe.top - SLACK && b.right <= safe.right + SLACK && b.bottom <= safe.bottom + SLACK,
            )
        }
        if (buttons.size == 2) assertFalse("$case: the buttons overlap: ${buttons[0].second}, ${buttons[1].second}", buttons[0].second meets buttons[1].second)
    }

    private fun assertButtonsWholeAndClear(case: String, widthDp: Int, heightDp: Int, bars: Bars, direction: LayoutDirection, card: Boolean, movedByHand: Boolean) {
        val buttons = buttons(movedByHand, case)
        assertButtonsWhole(case, buttons, widthDp, heightDp, bars)
        val banner = one(hasTestTag(BannerTag))!!.boundsInRoot
        val bar = one(hasTestTag(BarTag))!!.boundsInRoot
        val rail = shownRail()?.boundsInRoot
        // The card as it is drawn: inside its place, which keeps the end bar's inset beside it.
        val cardBox = shownCard()?.boundsInRoot
        // The map's room ends where the card's place starts; where no card is placed, at the bar's top.
        val roomBottom = one(hasTestTag(PassingTag))!!.takeIf { it.layoutInfo.isPlaced }?.positionInRoot?.y ?: bar.top
        val target = attributionTarget(widthDp, heightDp, direction)
        val text = attributionText(widthDp, heightDp, bars, direction, icon(target), banner.bottom, roomBottom)
        val others = listOfNotNull(
            "the banner" to banner,
            "the bar" to bar,
            rail?.let { "the rail" to it },
            cardBox?.let { "the card" to it },
            "the attribution's \"i\"" to target,
            text?.let { "the attribution" to it },
        )
        for ((name, b) in buttons) {
            for ((other, r) in others) assertFalse("$case: $name ($b) covers $other ($r)", b meets r)
        }
        assertAttributionLeadsTheButtons(case, widthDp, heightDp, bars, direction, buttons, overTheEdges = false)
    }

    /** The rail where it is shown (placed). A rail not placed is neither drawn nor read. */
    private fun shownRail(): SemanticsNode? = one(hasContentDescription(string(R.string.nav_progress)))?.takeIf { it.layoutInfo.isPlaced }

    /**
     * The rail is read only where it is drawn: in no more height than a stop's glyph it draws
     * nothing, and with no height at all it is not read either.
     */
    private fun assertRailReadOnlyWhereDrawn(case: String) {
        val height = (shownRail() ?: return).size.height / density
        assertFalse("$case: the rail is read, but $height dp tall, no taller than a stop's glyph ($RAIL_GLYPH dp), it is not drawn", height > 0 && height <= RAIL_GLYPH)
    }

    /** The card where it is shown (placed), by the label it says first. A card not placed is neither drawn nor read. */
    private fun shownCard(): SemanticsNode? =
        one(hasText(string(R.string.nav_passing), substring = true), merged = true)?.takeIf { it.layoutInfo.isPlaced }

    /** The card's title, whether the card shows it or not: the text that draws it. */
    private fun titleNode(): SemanticsNode = one(hasText(stop.name!!.lowercase()))!!

    /**
     * The card's title's readable start, in px: its first three letters and the ellipsis after
     * them, in the style and at the size the card gives it: the letters as the title sets them, the
     * ellipsis in the title's style, as the text stack makes room for it.
     */
    private fun titleStart(): Float {
        val input = layoutOf(titleNode()).layoutInput
        return TextMeasurer(input.fontFamilyResolver, input.defaultLocaleList, input.density, input.layoutDirection)
            .measure(input.text.subSequence(0, 3) + AnnotatedString(ELLIPSIS), input.style, maxLines = 1, softWrap = false).size.width.toFloat()
    }

    /**
     * How wide the card's title is beside the [buttons] in a window [widthDp] wide, in dp: the card
     * ends a margin before their row, which the "i"'s target and its gap lead [withAttribution], and
     * keeps the side bars, its margin and padding, its picture and the space after it from its title.
     */
    private fun titleBesideTheButtons(widthDp: Int, bars: Bars, buttons: Int, withAttribution: Boolean): Float {
        val row = buttons * BUTTON + (buttons - 1) * GAP_TO_BUTTON + if (withAttribution) TARGET + GAP_TO_BUTTON else 0f
        return widthDp - row - BUTTON_MARGIN - (bars.left + bars.right) - 2 * (CARD_SIDE + CARD_PADDING) - THUMBNAIL - THUMBNAIL_GAP
    }

    /**
     * The card's smallest, in px: its paper a whole touch target round one line of its title, and its
     * margin above and below. The line is the title's laid out on one line, in the style and at the
     * font size the card gives it.
     */
    private fun cardSmallest(): Float {
        val input = layoutOf(titleNode()).layoutInput
        val line = TextMeasurer(input.fontFamilyResolver, input.defaultLocaleList, input.density, input.layoutDirection)
            .measure(input.text, input.style, maxLines = 1).size.height
        val d = density
        return 2 * CARD_MARGIN * d + max(TOUCH_TARGET * d, 2 * CARD_PADDING * d + line)
    }

    /**
     * With a stop to pass, the card shows exactly where the room between the banner and the bar
     * holds its smallest (its picture lower than its own where the room is lower than the card's
     * least), and there it is at least that tall and not cut; elsewhere it is not placed. Where the
     * room holds it but the card does not show, it would be beside the [buttons] (no bare row of them
     * fits above its least), and there, with the "i" in their row, its title would be narrower than
     * its readable start, and with the "i" a gap above the eye instead, either still narrower or the
     * "i" under the banner. Where the card does not show, the bar keeps all of its distance and
     * arrival line, or its arrival part, only where leaving it out would not bring the card either.
     */
    private fun assertCardAtItsSmallestOrNotAtAll(case: String, card: Boolean, fit: WalkFit, widthDp: Int, bars: Bars, buttons: Int) {
        val shown = shownCard()
        if (!card) {
            assertNull("$case: a card shows without a stop to pass", shown)
            return
        }
        val d = density
        val room = free()
        val smallest = cardSmallest()
        if (shown == null) assertNoLaterFitPlacesTheCard(case, fit, widthDp, bars, buttons)
        if (room >= smallest - SLACK && shown == null) {
            val least = max(smallest, (THUMBNAIL + 2 * (CARD_PADDING + CARD_MARGIN)) * d)
            assertTrue(
                "$case: the card does not show, with ${room / d} dp for its smallest of ${smallest / d} dp, and not beside the buttons",
                (fit == WalkFit.Whole || fit == WalkFit.Part || fit == WalkFit.Least) && room - least < BUTTON * d - SLACK,
            )
            val inRow = titleBesideTheButtons(widthDp, bars, buttons, withAttribution = true)
            assertTrue("$case: the card does not show, with its title $inRow dp wide beside the buttons, its start ${titleStart() / d} dp", inRow < titleStart() / d)
            val bare = titleBesideTheButtons(widthDp, bars, buttons, withAttribution = false)
            val banner = one(hasTestTag(BannerTag))!!.boundsInRoot.bottom
            val above = iAboveTheEye(widthDp, bars, buttons, barHeight = windowHeightDp * d - one(hasTestTag(BarTag))!!.boundsInRoot.top)
            assertTrue(
                "$case: the card does not show, though with the \"i\" a gap above the eye its title would be $bare dp wide beside the " +
                    "buttons, wider than its start of ${titleStart() / d} dp, and the \"i\" ${(above - banner) / d} dp below the banner",
                bare < titleStart() / d || above < banner + SLACK,
            )
            return
        }
        assertEquals(
            "$case: the card shows, with ${room / d} dp between the banner and the bar for its smallest of ${smallest / d} dp",
            room >= smallest - SLACK,
            shown != null,
        )
        if (shown != null) {
            // The node that says the card is its paper, inside its margin.
            assertTrue("$case: the card's paper is ${shown.size.height / d} dp tall, lower than its smallest", shown.size.height >= smallest - 2 * CARD_MARGIN * d - SLACK)
            assertNotCut(case, "the card", shown)
        }
    }

    /** The room between the banner and the bar, in px: what the card and the map's room share. */
    private fun free(): Float = one(hasTestTag(BarTag))!!.boundsInRoot.top - one(hasTestTag(BannerTag))!!.boundsInRoot.bottom

    /**
     * How tall the card can get beside the [buttons] with the "i" a gap above the eye, in px: its
     * label, two lines of its title and its category beside its picture, in the width it has there,
     * its paper round them and its margin, whether it shows them or not.
     */
    private fun cardTallestBesideTheButtons(widthDp: Int, bars: Bars, buttons: Int): Float {
        val d = density
        val width = (titleBesideTheButtons(widthDp, bars, buttons, withAttribution = false) * d).toInt()
        val category = string(DesignR.string.category_historic).replaceFirstChar { it.titlecase(locale) }
        val texts = listOf(one(hasText(string(R.string.nav_passing)))!! to 2, titleNode() to 2, one(hasText(category))!! to 1).sumOf { (node, lines) ->
            val input = layoutOf(node).layoutInput
            TextMeasurer(input.fontFamilyResolver, input.defaultLocaleList, input.density, input.layoutDirection)
                .measure(input.text, input.style, maxLines = lines, constraints = Constraints(maxWidth = width)).size.height
        }
        return 2 * (CARD_MARGIN + CARD_PADDING) * d + max(THUMBNAIL * d, texts.toFloat())
    }

    /**
     * Where the top of the "i"'s target would be, in px, beside a card beside the [buttons] with the
     * "i" a gap above the eye, the bar [barHeight] px tall: the buttons in the middle of the card's
     * height, the card as tall as it gets there, but no taller than leaves the card and the bar half
     * the window, nor than the room, and at least its least (whole picture and one line).
     */
    private fun iAboveTheEye(widthDp: Int, bars: Bars, buttons: Int, barHeight: Float): Float {
        val d = density
        val height = windowHeightDp * d
        val avail = height - one(hasTestTag(BannerTag))!!.boundsInRoot.bottom
        val least = max(cardSmallest(), (THUMBNAIL + 2 * (CARD_PADDING + CARD_MARGIN)) * d)
        val most = min((height * SHARE).roundToInt().toFloat(), avail)
        val settled = min(cardTallestBesideTheButtons(widthDp, bars, buttons), min(max(most - barHeight, least), avail - barHeight))
        val row = (BUTTON * d).roundToInt()
        val rowTop = height - barHeight - (max(settled.roundToInt(), row) + row) / 2
        return rowTop - (GAP_TO_BUTTON + TARGET) * d
    }

    /**
     * The bar's least height as wide as the window, in px, from its parts as drawn: its padding with
     * the bottom bar, and the time left and the extra time side by side where they fit so, else one
     * under the other, but no lower than the end button (TimeAndExtraPolicy).
     */
    private fun barLeast(widthDp: Int, bars: Bars): Float {
        val d = density
        val time = one(hasText(timeLeft))!!.size
        val extra = one(hasText(extraTime), merged = true)!!.size
        val blocks = widthDp * d - (bars.left + bars.right + PANEL_START + PANEL_END + END_GAP + BUTTON) * d
        val beside = time.width <= blocks - (extra.width + EXTRA_SEPARATOR * d)
        val height = if (beside) max(time.height, extra.height) else time.height + extra.height
        return (PANEL_TOP + PANEL_BOTTOM + bars.bottom) * d + max(BUTTON * d, height.toFloat())
    }

    /**
     * The card outranks the bar's line: where it does not show with the bar whole, or with its
     * arrival part, as wide as the window, the bar without the line, as wide, would leave it no place
     * either. That is the later fit with the most room and the lowest row of buttons, and so with the
     * "i" above the eye at its lowest: where it does not place the card, the arrival part alone does
     * not either.
     */
    private fun assertNoLaterFitPlacesTheCard(case: String, fit: WalkFit, widthDp: Int, bars: Bars, buttons: Int) {
        if (fit != WalkFit.Whole && fit != WalkFit.Part) return
        val d = density
        val bar = barLeast(widthDp, bars)
        val banner = one(hasTestTag(BannerTag))!!.boundsInRoot.bottom
        val room = windowHeightDp * d - banner - bar
        val smallest = cardSmallest()
        val least = max(smallest, (THUMBNAIL + 2 * (CARD_PADDING + CARD_MARGIN)) * d)
        val start = titleStart() / d
        val inRow = titleBesideTheButtons(widthDp, bars, buttons, withAttribution = true)
        val bare = titleBesideTheButtons(widthDp, bars, buttons, withAttribution = false)
        val above = if (bare >= start) iAboveTheEye(widthDp, bars, buttons, barHeight = bar) - banner else null
        assertFalse(
            "$case: the card does not show, though without the bar's line it would have ${room / d} dp for its smallest of " +
                "${smallest / d} dp and its least of ${least / d} dp, its title $inRow dp wide beside the buttons, $bare dp with the " +
                "\"i\" above the eye, its start $start dp, and the \"i\" ${above?.div(d)} dp below the banner",
            room >= smallest + SLACK && (room - least >= BUTTON * d + SLACK || inRow > start || above != null && above > SLACK),
        )
    }

    /**
     * The card outranks the bar's distance and arrival line, and only that: a card changes how the
     * bar and the buttons fit only where it shows, from the bar with all of its line, or with its
     * arrival part, to a bar with less of it, and only where the bar with more of it left the card no
     * place: no room for its smallest, or a place beside the [buttons] where, with the "i" in their
     * row, its title would be narrower than its readable start, and with the "i" a gap above the eye
     * instead, either still narrower or the "i" under the banner. [without] is the fit without a
     * card, and the room between the banner and the bar then.
     */
    private fun assertTheCardTakesOnlyTheBarsLine(case: String, fit: WalkFit, without: Pair<WalkFit, Float>, widthDp: Int, bars: Bars, buttons: Int) {
        val (fitWithout, freeWithout) = without
        if (fit == fitWithout) return
        val d = density
        assertNotNull("$case: the card changes the fit from $fitWithout to $fit, and does not show", shownCard())
        assertTrue(
            "$case: the card changes the fit from $fitWithout to $fit, not to a bar with less of its line",
            fitWithout != WalkFit.TooShort && fit != WalkFit.TooShort && lineLeft(fit) < lineLeft(fitWithout),
        )
        val smallest = cardSmallest()
        val least = max(smallest, (THUMBNAIL + 2 * (CARD_PADDING + CARD_MARGIN)) * d)
        val inRow = titleBesideTheButtons(widthDp, bars, buttons, withAttribution = true)
        assertTrue(
            "$case: the bar leaves out all or part of its line for the card, which had ${freeWithout / d} dp with it, enough for its smallest of " +
                "${smallest / d} dp, and its title $inRow dp beside the buttons, its start ${titleStart() / d} dp",
            freeWithout < smallest - SLACK ||
                (fitWithout == WalkFit.Whole || fitWithout == WalkFit.Part) && freeWithout - least < BUTTON * d - SLACK && inRow < titleStart() / d,
        )
        if (freeWithout < smallest + SLACK) return
        val bare = titleBesideTheButtons(widthDp, bars, buttons, withAttribution = false)
        val banner = one(hasTestTag(BannerTag))!!.boundsInRoot.bottom
        val above = iAboveTheEye(widthDp, bars, buttons, barHeight = windowHeightDp * d - banner - freeWithout)
        assertTrue(
            "$case: the bar leaves out all or part of its line for the card, which with it would have had a place beside the buttons with the " +
                "\"i\" a gap above the eye: its title $bare dp wide there, its start ${titleStart() / d} dp, and the \"i\" ${(above - banner) / d} dp below the banner",
            bare < titleStart() / d || above < banner + SLACK,
        )
    }

    /** How much of its distance and arrival line the bar keeps in [fit]: all of it 2, its arrival part 1, none 0. */
    private fun lineLeft(fit: WalkFit): Int = when (fit) {
        WalkFit.Whole, WalkFit.WholeBeside -> 2
        WalkFit.Part, WalkFit.PartBeside -> 1
        WalkFit.Least, WalkFit.LeastBeside, WalkFit.TooShort -> 0
    }

    /** The texts of the bar and its end button's target, by name. */
    private fun barTexts(): List<Pair<String, Rect>> = listOf(
        "the time left" to one(hasText(timeLeft))!!.boundsInRoot,
        "the extra time" to one(hasText(extraTime))!!.boundsInRoot,
        "\"detour\"" to one(hasText(string(R.string.nav_detour)))!!.boundsInRoot,
        "the end button" to endTarget(),
    )

    /** The texts of the banner as they are drawn, by what they say. */
    private fun bannerTexts(): List<Pair<String, Rect>> =
        compose.onAllNodes(hasAnyAncestor(hasTestTag(BannerTag)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().map { node -> "the banner's '${node.config[SemanticsProperties.Text].joinToString { it.text }}'" to node.boundsInRoot }

    /**
     * Too short for the banner, the bar without its line and a row of buttons: the buttons are
     * whole and apart as everywhere, over the room's edges, and cover no text, neither the bar's
     * nor the banner's, and not the end button.
     */
    private fun assertButtonsWholeOverTheRoomsEdges(case: String, widthDp: Int, heightDp: Int, bars: Bars, direction: LayoutDirection, movedByHand: Boolean) {
        val buttons = buttons(movedByHand, case)
        assertButtonsWhole(case, buttons, widthDp, heightDp, bars)
        val texts = barTexts() + bannerTexts()
        for ((name, b) in buttons) {
            for ((other, r) in texts) assertFalse("$case: $name ($b) covers $other ($r)", b meets r)
        }
        assertAttributionLeadsTheButtons(case, widthDp, heightDp, bars, direction, buttons, overTheEdges = true)
    }

    /**
     * Whether the banner leaves out lines of [instruction] for the buttons: it shows fewer lines
     * than its three and ends the last with an ellipsis. At three, that is the instruction's own
     * limit, not the walk's.
     */
    private fun bannerLeavesOutLines(instruction: String): Boolean {
        val layout = layoutOf(instructionNode(instruction))
        return layout.lineCount < 3 && layout.isLineEllipsized(layout.lineCount - 1)
    }

    /** The banner's instruction: the node that draws it, inside the banner. */
    private fun instructionNode(instruction: String): SemanticsNode =
        compose.onNode(hasText(instruction) and hasAnyAncestor(hasTestTag(BannerTag)), useUnmergedTree = true).fetchSemanticsNode()

    /** Shown whole: neither a clip of the bar or the card nor the window's edge cuts it (it is shown as big as it is laid out). */
    private fun assertNotCut(case: String, name: String, node: SemanticsNode) {
        val shown = node.boundsInRoot
        val d = density
        assertTrue(
            "$case: $name is cut to ${shown.width / d} x ${shown.height / d} dp of ${node.size.width / d} x ${node.size.height / d} dp",
            shown.width >= node.size.width - SLACK && shown.height >= node.size.height - SLACK,
        )
    }

    private fun layoutOf(node: SemanticsNode): TextLayoutResult =
        mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()

    /** A text of the bar, whole: not cut, not over its own box, no line ellipsized, and [oneLine] on one line. */
    private fun assertTextWhole(case: String, text: String, oneLine: Boolean) {
        val node = one(hasText(text))!!
        assertNotCut(case, "'$text'", node)
        val layout = layoutOf(node)
        assertFalse("$case: '$text' is cut at the bottom of its box", layout.didOverflowHeight)
        for (line in 0 until layout.lineCount) {
            assertFalse("$case: '$text' line $line is ellipsized", layout.isLineEllipsized(line))
            // GetTextLayoutResult lays the text out again in all the width it may take, and a line set at the
            // layout's start ends at the right of that width right to left: what has to fit the box is its width.
            assertTrue("$case: '$text' line $line is wider than its box", layout.getLineRight(line) - layout.getLineLeft(line) <= layout.size.width + 1f)
        }
        if (oneLine) assertEquals("$case: '$text' takes one line", 1, layout.lineCount)
    }

    /**
     * The bar's distance and arrival line, whether it is placed or left out (then it is measured, not
     * placed): its parts joined, not one of them alone, nor the time left that says it too.
     */
    private fun lineNode(): SemanticsNode {
        val arrival = string(R.string.nav_arrival, "").trim()
        val separator = string(DesignR.string.parts_separator)
        return one(
            SemanticsMatcher("the distance and arrival line") { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any {
                    it.text.contains(arrival) && it.text.contains(separator) && !it.text.startsWith(timeLeft)
                }
            },
        )!!
    }

    /**
     * The line's arrival part alone, whether it is placed or left out: the arrival without the distance
     * and the separator, said by the parts as one text (not one of the texts it is drawn with).
     */
    private fun partNode(): SemanticsNode {
        val arrival = string(R.string.nav_arrival, "").trim()
        val separator = string(DesignR.string.parts_separator)
        return one(
            SemanticsMatcher("the arrival part") { node ->
                SemanticsActions.GetTextLayoutResult !in node.config &&
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.contains(arrival) && !it.text.contains(separator) }
            },
        )!!
    }

    /** What screen readers get for the time left: the node that says it. */
    private fun timeNode(): SemanticsNode = one(hasText(timeLeft, substring = true), merged = true)!!

    /**
     * The bar's time left (on one line), extra time, "detour" and end button are whole, and its
     * distance and arrival line, or its arrival part, where it shows it, also where the window is too
     * short for a row of buttons under the whole banner. It shows the whole line where that fits
     * with a row of buttons, else the arrival part where that does, else neither, and screen readers
     * say the whole line after the time left either way. The card's title is not cut by the card, and
     * shows at least its first line whole.
     */
    private fun assertBarAndTitleWhole(case: String, fit: WalkFit, card: Boolean) {
        val line = lineNode()
        val lineText = line.config[SemanticsProperties.Text].single().text
        val said = timeNode().config[SemanticsProperties.Text].joinToString(" ") { it.text }
        assertEquals("$case: what screen readers say for the time left", timeLeft + string(DesignR.string.parts_separator) + lineText, said)
        val part = partNode()
        assertEquals("$case: the bar shows its whole line ($fit)", fit == WalkFit.Whole || fit == WalkFit.WholeBeside, line.layoutInfo.isPlaced)
        assertEquals("$case: the bar shows only the arrival part ($fit)", fit == WalkFit.Part || fit == WalkFit.PartBeside, part.layoutInfo.isPlaced)
        if (card && shownCard() != null) {
            val title = titleNode()
            assertTrue("$case: the card's title has no height", title.size.height > 0)
            assertNotCut(case, "the card's title", title)
            val layout = layoutOf(title)
            assertTrue("$case: the card's title is lower (${layout.size.height / density} dp) than its first line (${layout.getLineBottom(0) / density} dp)", layout.size.height >= layout.getLineBottom(0) - SLACK)
            assertTrue(
                "$case: the card's title is ${title.size.width / density} dp wide, narrower than its start, its first three letters and the ellipsis (${titleStart() / density} dp)",
                title.size.width >= titleStart() - SLACK,
            )
        }
        assertTextWhole(case, timeLeft, oneLine = true)
        assertTextWhole(case, extraTime, oneLine = false)
        assertTextWhole(case, string(R.string.nav_detour), oneLine = false)
        assertNotCut(case, "the end button", one(hasContentDescription(string(R.string.nav_end)), merged = true)!!)
        if (line.layoutInfo.isPlaced) assertNotCut(case, "the distance and arrival line", line)
        if (part.layoutInfo.isPlaced) assertNotCut(case, "the arrival part", part)
    }

    private fun sweep(widthDp: Int, heightDp: Int, direction: LayoutDirection = LayoutDirection.Ltr) {
        show(widthDp, heightDp, direction)
        var tooShortSeen = false
        var bannerGaveWay = false
        // How the bar and the buttons fit without a card, and the room between the banner and the bar, by setting.
        val withoutCard = mutableMapOf<List<Any>, Pair<WalkFit, Float>>()
        // The card in an outer loop, so that it slides in and out only now and then.
        for (turn in turns) {
            for (card in listOf(false, true)) {
                for (scale in scales) {
                    for (bars in allBars(onItsSide = widthDp > heightDp, direction)) {
                        for (movedByHand in listOf(false, true)) {
                            this.scale = scale
                            this.bars = bars
                            state = walking(card, movedByHand, turn)
                            compose.waitForIdle()
                            val case = "$widthDp x $heightDp dp ${direction.name}, '${turn.instruction}', $scale, ${bars.name}, " +
                                (if (card) "a card" else "no card") + ", " + (if (movedByHand) "map moved by hand" else "following")
                            val fit = fit()
                            if (fit == WalkFit.TooShort) {
                                tooShortSeen = true
                                assertTrue("$case: too short for a row of buttons, which only ${tooShort.joinToString { "${it.first} x ${it.second}" }} are", widthDp to heightDp in tooShort)
                                assertButtonsWholeOverTheRoomsEdges(case, widthDp, heightDp, bars, direction, movedByHand)
                            } else {
                                assertButtonsWholeAndClear(case, widthDp, heightDp, bars, direction, card, movedByHand)
                            }
                            if (fit == WalkFit.Least) {
                                // The bar's least as the sweeps reckon it where the card would show without the bar's line.
                                assertEquals("$case: the bar's least", barLeast(widthDp, bars), windowHeightDp * density - one(hasTestTag(BarTag))!!.boundsInRoot.top, 1f)
                            }
                            assertCardAtItsSmallestOrNotAtAll("$case [$fit]", card, fit, widthDp, bars, if (movedByHand) 2 else 1)
                            val setting = listOf(turn, scale, bars, movedByHand)
                            if (card) assertTheCardTakesOnlyTheBarsLine(case, fit, withoutCard.getValue(setting), widthDp, bars, if (movedByHand) 2 else 1) else withoutCard[setting] = fit to free()
                            assertBarAndTitleWhole("$case [$fit]", fit, card)
                            assertRailReadOnlyWhereDrawn("$case [$fit]")
                            if (bannerLeavesOutLines(turn.instruction)) {
                                bannerGaveWay = true
                                assertTrue(
                                    "$case [$fit]: the banner leaves out lines of its instruction, which it does only in ${bannerGivesWay.joinToString { "${it.first} x ${it.second}" }}",
                                    widthDp to heightDp in bannerGivesWay,
                                )
                            }
                        }
                    }
                }
            }
        }
        assertEquals("$widthDp x $heightDp dp is too short for a row of buttons somewhere", widthDp to heightDp in tooShort, tooShortSeen)
        assertEquals("the banner leaves out lines of its instruction somewhere at $widthDp x $heightDp dp", widthDp to heightDp in bannerGivesWay, bannerGaveWay)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun onASmallPhoneTheMapButtonsAreWholeAndCoverNothing() = sweep(360, 640)

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun onTheSmallestPhoneTheMapButtonsAreWholeAndCoverNothing() = sweep(320, 568)

    @Test
    @Config(qualifiers = "de-w320dp-h568dp")
    fun inGermanOnTheSmallestPhoneTheMapButtonsAreWholeAndCoverNothing() = sweep(320, 568)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun onATypicalPhoneTheMapButtonsAreWholeAndCoverNothing() = sweep(411, 891)

    @Test
    @Config(qualifiers = "w891dp-h411dp")
    fun onATypicalPhoneOnItsSideTheMapButtonsAreWholeAndCoverNothing() = sweep(891, 411)

    @Test
    @Config(qualifiers = "w851dp-h393dp")
    fun onANarrowerPhoneOnItsSideTheMapButtonsAreWholeAndCoverNothing() = sweep(851, 393)

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun onAShortPhoneOnItsSideTheMapButtonsAreWholeAndCoverNothing() = sweep(800, 360)

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun rightToLeftOnAShortPhoneOnItsSideTheMapButtonsAreWholeAndCoverNothing() = sweep(800, 360, LayoutDirection.Rtl)

    @Test
    @Config(qualifiers = "de-w800dp-h360dp")
    fun inGermanOnAShortPhoneOnItsSideTheMapButtonsAreWholeAndCoverNothing() = sweep(800, 360)

    @Test
    @Config(qualifiers = "w640dp-h360dp")
    fun onASmallPhoneOnItsSideTheMapButtonsAreWholeAndCoverNothing() = sweep(640, 360)

    @Test
    @Config(qualifiers = "w568dp-h320dp")
    fun onTheSmallestPhoneOnItsSideTheMapButtonsAreWhole() = sweep(568, 320)

    @Test
    @Config(qualifiers = "w690dp-h320dp")
    fun onAShortWidePhoneOnItsSideTheMapButtonsAreWhole() = sweep(690, 320)

    @Test
    @Config(qualifiers = "w360dp-h320dp")
    fun inASplitScreenTheMapButtonsAreWhole() = sweep(360, 320)

    /**
     * The same at twice the density, where the slack of half a pixel is a quarter of a dp: the row
     * over the room's edges leaves the "i"'s icon off the bar at any density, as rounding at the
     * sweeps' density would not show.
     */
    @Test
    @Config(qualifiers = "w360dp-h320dp-xhdpi")
    fun atTwiceTheDensityInASplitScreenTheMapButtonsAreWhole() = sweep(360, 320)

    /** Where the buttons are, the banner, the map's room, the bar, and the target of the attribution's "i", which leads the buttons. */
    private data class Arrangement(val eye: Rect, val recenter: Rect?, val banner: Rect, val room: Rect, val bar: Rect, val attribution: Rect)

    private fun arrangement(widthDp: Int, heightDp: Int) = Arrangement(
        eye = one(hasContentDescription(string(R.string.nav_others)))!!.boundsInRoot,
        recenter = one(hasContentDescription(string(R.string.nav_recenter)))?.boundsInRoot,
        banner = one(hasTestTag(BannerTag))!!.boundsInRoot,
        room = one(hasTestTag(MapRoomTag))!!.boundsInRoot,
        bar = one(hasTestTag(BarTag))!!.boundsInRoot,
        attribution = attributionTarget(widthDp, heightDp, LayoutDirection.Ltr),
    )

    /** The "i"'s target is [GAP_TO_BUTTON] dp before [button], in line with it, left to right. */
    private fun assertAttributionBefore(button: Rect, target: Rect, name: String) {
        assertEquals("the \"i\" ends a gap before $name: $target, $button", button.left - GAP_TO_BUTTON * density, target.right, SLACK)
        assertEquals("the \"i\" is in line with $name: $target, $button", button.center.y, target.center.y, SLACK)
    }

    /** The first frame, and no frame after it, already shows the arrangement the screen keeps. */
    private fun assertFirstFrameIsTheLast(widthDp: Int, heightDp: Int, bars: Bars, card: Boolean, scale: Scale = Scale(1f), turn: Maneuver = turns.last()): Arrangement {
        this.bars = bars
        this.scale = scale
        state = walking(card, movedByHand = true, turn)
        // Without frames after the first, what one frame measures and the next one reads would show.
        compose.mainClock.autoAdvance = false
        show(widthDp, heightDp)
        val first = arrangement(widthDp, heightDp)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals("the first frame differs from the last", arrangement(widthDp, heightDp), first)
        return first
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp")
    fun withoutACardTheFirstFrameHasTheButtonsOneAboveTheOther() {
        val first = assertFirstFrameIsTheLast(891, 411, gesture16, card = false)
        assertTrue("recenter is above the eye: ${first.recenter}, ${first.eye}", first.recenter!!.bottom <= first.eye.top)
        assertAttributionBefore(first.eye, first.attribution, "the eye, the lower button")
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun onAShortPhoneOnItsSideTheFirstFrameHasTheButtonsBesideTheCard() {
        val first = assertFirstFrameIsTheLast(800, 360, gesture16, card = true)
        val card = one(hasText(string(R.string.nav_passing), substring = true), merged = true)!!.boundsInRoot
        val place = one(hasTestTag(PassingTag))!!.boundsInRoot
        assertTrue("the buttons are after the card's end: ${first.recenter}, $card", first.recenter!!.left >= card.right)
        assertTrue("the buttons are in the card's height: ${first.eye}, $place", first.eye.top >= place.top && first.eye.bottom <= place.bottom)
        assertTrue("the \"i\" is after the card's end: ${first.attribution}, $card", first.attribution.left >= card.right)
        assertAttributionBefore(first.recenter!!, first.attribution, "recenter, the first button")
    }

    /**
     * At font 1.8 with a gesture bar the room between the banner and the bar is lower than the card's
     * least: the card takes all of it, its picture lower, and the buttons sit beside it from the
     * first frame on.
     */
    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun onAShortPhoneOnItsSideAtLargeTextTheFirstFrameHasTheButtonsBesideACardBelowItsLeast() {
        val first = assertFirstFrameIsTheLast(800, 360, gesture16, card = true, Scale(1.8f), turns.first())
        val card = requireNotNull(shownCard()) { "the card shows" }
        val place = one(hasTestTag(PassingTag))!!.boundsInRoot
        assertEquals("the card takes the room between the banner and the bar", first.bar.top - first.banner.bottom, place.height, SLACK)
        assertTrue("the card's paper (${card.size.height / density} dp) is lower than at its least", card.size.height < (THUMBNAIL + 2 * CARD_PADDING) * density - SLACK)
        assertTrue("the buttons are after the card's end: ${first.recenter}, ${card.boundsInRoot}", first.recenter!!.left >= card.boundsInRoot.right)
        assertTrue("the buttons are in the card's height: ${first.eye}, $place", first.eye.top >= place.top && first.eye.bottom <= place.bottom)
        assertAttributionBefore(first.recenter!!, first.attribution, "recenter, the first button")
    }

    @Test
    @Config(qualifiers = "w568dp-h320dp")
    fun onTheSmallestPhoneOnItsSideAtLargeTextTheFirstFrameHasTheButtonsBesideTheBar() {
        val first = assertFirstFrameIsTheLast(568, 320, gesture16, card = false, Scale(2f), turns.first())
        assertTrue("the buttons are after the bar's end: ${first.recenter}, ${first.bar}", first.recenter!!.left >= first.bar.right)
        assertTrue("the buttons are in the bar's height: ${first.eye}, ${first.bar}", first.eye.top >= first.bar.top && first.eye.bottom <= first.bar.bottom)
        assertTrue("the \"i\" is after the bar's end: ${first.attribution}, ${first.bar}", first.attribution.left >= first.bar.right)
        assertAttributionBefore(first.recenter!!, first.attribution, "recenter, the first button")
    }

    /**
     * In a split screen at the largest text the buttons go over the room's edges, under a banner
     * that keeps one line of its instruction: so from the first frame on.
     */
    @Test
    @Config(qualifiers = "w360dp-h320dp")
    fun inASplitScreenAtLargeTextTheFirstFrameHasTheButtonsOverTheRoomsEdges() {
        val first = assertFirstFrameIsTheLast(360, 320, gesture16, card = false, Scale(2f))
        assertEquals(WalkFit.TooShort, fit())
        assertTrue("the buttons are below the banner's text: ${first.eye}, ${bannerTexts()}", first.eye.top >= bannerTexts().maxOf { it.second.bottom } - SLACK)
        assertTrue("the buttons are above the bar's text: ${first.eye}, ${barTexts()}", first.eye.bottom <= barTexts().minOf { it.second.top } + SLACK)
        assertAttributionBefore(first.recenter!!, first.attribution, "recenter, the first button")
    }

    /**
     * As the banner leaves out lines of its instruction for the buttons and takes them back (here
     * as a gesture bar comes and goes), it is only measured and placed anew, and so are the
     * buttons: the keyboard focus on the eye stays.
     */
    @Test
    @Config(qualifiers = "w568dp-h320dp")
    fun keyboardFocusOnTheEyeStaysWhenTheBannerLeavesOutLines() {
        scale = Scale(2f)
        bars = gesture16
        state = walking(card = false, movedByHand = true, turns.last())
        show(568, 320)
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        assertEquals(WalkFit.LeastBeside, fit())
        val eye = compose.onNode(hasContentDescription(string(R.string.nav_others)))
        eye.requestFocus()
        eye.assertIsFocused()
        for ((bars, expected) in listOf(noBars to WalkFit.PartBeside, gesture16 to WalkFit.LeastBeside)) {
            val before = one(hasTestTag(BannerTag))!!.boundsInRoot
            this.bars = bars
            compose.waitForIdle()
            assertEquals("the fit with ${bars.name}", expected, fit())
            assertNotEquals("the banner is as tall as before (${bars.name})", before.height, one(hasTestTag(BannerTag))!!.boundsInRoot.height)
            eye.assertIsFocused()
        }
    }

    /**
     * A card that comes up moves the buttons: from one above the other to side by side above it,
     * or, on a phone on its side at large text with its bars, from the room to beside the card.
     * They are only placed elsewhere, not made anew, so the keyboard focus on the eye stays on it.
     */
    @Test
    @Config(qualifiers = "w891dp-h411dp")
    fun keyboardFocusOnTheEyeStaysWhenACardComesUpAndMovesIt() {
        show(891, 411)
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        for ((bars, scale) in listOf(noBars to Scale(1f), gesture16 to Scale(2f))) {
            this.bars = bars
            this.scale = scale
            state = walking(card = false, movedByHand = true)
            compose.waitForIdle()
            val eye = compose.onNode(hasContentDescription(string(R.string.nav_others)))
            eye.requestFocus()
            eye.assertIsFocused()
            val before = eye.fetchSemanticsNode().boundsInRoot
            state = walking(card = true, movedByHand = true)
            compose.waitForIdle()
            assertNotEquals("the card moved the eye (${bars.name}, $scale)", before, eye.fetchSemanticsNode().boundsInRoot)
            eye.assertIsFocused()
        }
    }

    /**
     * When the window has less room for the buttons (here its system bars come in), they move
     * beside the bar, which then ends before them and keeps only the arrival part of its line, and
     * back. The bar is only measured and placed anew, not made anew, so the keyboard focus on its end
     * button stays.
     */
    @Test
    @Config(qualifiers = "w568dp-h320dp")
    fun keyboardFocusOnTheEndButtonStaysWhenTheButtonsMoveBesideTheBar() {
        scale = Scale(2f)
        state = walking(card = false, movedByHand = true, turns.first())
        show(568, 320)
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        assertEquals(WalkFit.Whole, fit())
        val end = compose.onNode(hasContentDescription(string(R.string.nav_end)))
        end.requestFocus()
        end.assertIsFocused()
        for ((bars, expected) in listOf(gesture16 to WalkFit.PartBeside, noBars to WalkFit.Whole)) {
            val before = one(hasTestTag(BarTag))!!.boundsInRoot
            this.bars = bars
            compose.waitForIdle()
            assertEquals("the fit with ${bars.name}", expected, fit())
            assertNotEquals("the bar is as wide as before (${bars.name})", before.width, one(hasTestTag(BarTag))!!.boundsInRoot.width)
            end.assertIsFocused()
        }
    }

    /** What has the keyboard focus, by what screen readers call it: a map button, the card or the end button. */
    private fun focused(): String? {
        val node = compose.onAllNodes(isFocused()).fetchSemanticsNodes().singleOrNull() ?: return null
        val names = listOf(R.string.nav_recenter, R.string.nav_others, R.string.nav_end, R.string.nav_passing).map { string(it) }
        val said = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        // The card says its label first, then its title and category.
        return names.firstOrNull { name -> said.any { it.startsWith(name) } } ?: said.joinToString()
    }

    /** The map buttons, the card and the end button, in the order Tab takes the keyboard focus through the screen. */
    private fun tabOrder(): List<String> {
        compose.runOnIdle { focusManager.clearFocus(force = true) }
        val order = mutableListOf<String>()
        while (order.size < 12) {
            compose.runOnIdle { focusManager.moveFocus(FocusDirection.Next) }
            val name = focused() ?: break
            if (name in order) break
            order += name
        }
        val ours = listOf(R.string.nav_recenter, R.string.nav_others, R.string.nav_passing, R.string.nav_end).map { string(it) }
        return order.filter { it in ours }
    }

    /**
     * The keyboard focus goes through the walk screen in reading order, wherever the map buttons
     * are: in the room, before the card; beside the card, after it, also where the card is lower
     * than its least (with a gesture bar at font 1.8); beside the bar, after the bar. Beside the bar,
     * under a two-line instruction, the card has no room for its smallest and is not shown, so it
     * takes no focus either.
     */
    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun keyboardFocusGoesInReadingOrderWhereverTheButtonsAre() {
        show(800, 360)
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val recenter = string(R.string.nav_recenter)
        val eye = string(R.string.nav_others)
        val card = string(R.string.nav_passing)
        val end = string(R.string.nav_end)
        data class Setting(val bars: Bars, val scale: Scale, val turn: Maneuver, val where: String, val expected: List<String>)
        for (setting in listOf(
            Setting(noBars, Scale(1f), turns.last(), "in the room", listOf(recenter, eye, card, end)),
            Setting(noBars, Scale(2f), turns.first(), "beside the card", listOf(card, recenter, eye, end)),
            Setting(gesture16, Scale(1.8f), turns.first(), "beside the card", listOf(card, recenter, eye, end)),
            Setting(gesture16, Scale(2f), turns.last(), "beside the bar", listOf(end, recenter, eye)),
        )) {
            this.bars = setting.bars
            this.scale = setting.scale
            state = walking(card = true, movedByHand = true, setting.turn)
            compose.waitForIdle()
            val buttons = arrangement(800, 360)
            val bar = buttons.bar
            val cardBox = shownCard()?.boundsInRoot
            val actual = when {
                buttons.eye.top >= bar.top - SLACK -> "beside the bar"
                cardBox != null && buttons.eye.left >= cardBox.right - SLACK && buttons.eye.top >= cardBox.top - SLACK -> "beside the card"
                else -> "in the room"
            }
            assertEquals("the buttons with ${setting.bars.name}, ${setting.scale}", setting.where, actual)
            assertEquals("the keyboard focus with the buttons ${setting.where}", setting.expected, tabOrder())
        }
    }

    /**
     * A card that stops being placed gives up the keyboard focus: here a phone on its side at font
     * 1.8 with a gesture bar, where the card shows under a short instruction and has no room under a
     * long one. Enter and Space then open no stop; once the card shows again, it takes the focus
     * again.
     */
    @OptIn(ExperimentalTestApi::class)
    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun aCardThatIsNoLongerPlacedGivesUpTheKeyboardFocus() {
        bars = gesture16
        scale = Scale(1.8f)
        state = walking(card = true, movedByHand = true, turns.first())
        show(800, 360)
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val passing = string(R.string.nav_passing)
        val card = compose.onNode(hasText(passing, substring = true))
        assertNotNull("the card shows under a short instruction", shownCard())
        card.requestFocus()
        card.assertIsFocused()
        state = walking(card = true, movedByHand = true, turns.last())
        compose.waitForIdle()
        assertNull("the card shows under a long instruction", shownCard())
        assertNotEquals("what has the keyboard focus", passing, focused())
        val banner = compose.onNode(hasTestTag(BannerTag), useUnmergedTree = true)
        banner.performKeyInput { pressKey(Key.Enter) }
        banner.performKeyInput { pressKey(Key.Spacebar) }
        compose.waitForIdle()
        assertEquals("the stops opened by Enter and Space", emptyList<String>(), opened)
        state = walking(card = true, movedByHand = true, turns.first())
        compose.waitForIdle()
        assertNotNull("the card shows again", shownCard())
        card.requestFocus()
        card.assertIsFocused()
        banner.performKeyInput { pressKey(Key.Enter) }
        compose.waitForIdle()
        assertEquals("the stops opened by Enter on the card", listOf(stop.id), opened)
    }

    /**
     * Where the bar leaves out its distance and arrival line, screen readers still say it, after the
     * time left, and where it shows it they say it once: TalkBack reads no text that is not placed,
     * so the time left's node says both, and the line's own node is not read.
     */
    @Test
    @Config(qualifiers = "w568dp-h320dp")
    fun whereTheBarLeavesOutItsLineScreenReadersStillSayIt() {
        scale = Scale(2f)
        state = walking(card = false, movedByHand = true, turns.first())
        show(568, 320)
        for ((bars, shown) in listOf(noBars to true, gesture16 to false)) {
            this.bars = bars
            compose.waitForIdle()
            val line = lineNode()
            assertEquals("the line shows with ${bars.name}", shown, line.layoutInfo.isPlaced)
            val provider = view.accessibilityNodeProvider
            val info = provider.createAccessibilityNodeInfo(timeNode().id)
            assertNotNull("TalkBack has the time left with ${bars.name}", info)
            val lineText = line.config[SemanticsProperties.Text].single().text
            assertEquals("what TalkBack reads with ${bars.name}", timeLeft + string(DesignR.string.parts_separator) + lineText, info!!.text?.toString())
            // Asked for a node it does not give TalkBack, Compose answers with nothing or with an empty node.
            val own = provider.createAccessibilityNodeInfo(line.id)
            assertTrue("TalkBack reads the line on its own with ${bars.name}: '${own?.text}'", own == null || own.text == null && own.contentDescription == null)
        }
    }

    /**
     * In German on the smallest phone at the largest text, under a long instruction and over a
     * 3-button bar, the bar's whole line takes two lines and does not fit with a row of buttons: the
     * bar leaves out the distance and keeps the arrival time, and screen readers still say the whole
     * line after the time left, the arrival part on its own not at all.
     */
    @Test
    @Config(qualifiers = "de-w320dp-h568dp")
    fun whereTheWholeLineDoesNotFitTheBarKeepsTheArrivalTime() {
        scale = Scale(2f)
        bars = threeButtonsAtTheBottom
        state = walking(card = false, movedByHand = true, turns.last())
        show(320, 568)
        assertEquals(WalkFit.Part, fit())
        val line = lineNode()
        val part = partNode()
        assertFalse("the whole line shows", line.layoutInfo.isPlaced)
        assertTrue("the arrival part shows", part.layoutInfo.isPlaced)
        assertNotCut("the arrival part", "the arrival part", part)
        val provider = view.accessibilityNodeProvider
        val lineText = line.config[SemanticsProperties.Text].single().text
        assertEquals("what TalkBack reads", timeLeft + string(DesignR.string.parts_separator) + lineText, provider.createAccessibilityNodeInfo(timeNode().id)?.text?.toString())
        val own = provider.createAccessibilityNodeInfo(part.id)
        assertTrue("TalkBack reads the arrival part on its own: '${own?.text}'", own == null || own.text == null && own.contentDescription == null)
    }

    /**
     * The card outranks the bar's line: where the bar as it is without a card ([withoutCard]) leaves
     * the card no place, and the bar with less of its line ([withCard]) does, the bar leaves that out
     * and the card shows. By default the bar keeps only the arrival part of its line without a card,
     * and leaves out the line with one. [forItsTitle]: the bar as it is without a card leaves the card
     * room for its smallest, but beside the buttons, where, with the "i" in their row, its title would
     * be narrower than its readable start, and the "i" a gap above the eye would not be below the
     * banner.
     */
    private fun assertTheCardOutranksTheLine(
        widthDp: Int,
        heightDp: Int,
        bars: Bars,
        scale: Scale,
        turn: Maneuver,
        movedByHand: List<Boolean>,
        withoutCard: WalkFit = WalkFit.Part,
        withCard: WalkFit = WalkFit.Least,
        forItsTitle: Boolean = false,
    ) {
        this.bars = bars
        this.scale = scale
        state = walking(card = false, movedByHand.first(), turn)
        show(widthDp, heightDp)
        val d = density
        for (moved in movedByHand) {
            val case = "$widthDp x $heightDp dp, '${turn.instruction}', $scale, ${bars.name}, " + if (moved) "map moved by hand" else "following"
            val buttons = if (moved) 2 else 1
            state = walking(card = false, moved, turn)
            compose.waitForIdle()
            assertEquals("$case, no card: the bar keeps ${if (withoutCard == WalkFit.Part) "its line's arrival part" else "its whole line"}", withoutCard, fit())
            val room = free()
            state = walking(card = true, moved, turn)
            compose.waitForIdle()
            assertEquals("$case, a card: the bar leaves out ${if (withCard == WalkFit.Part) "its distance" else "its line"} for the card", withCard, fit())
            assertNotNull("$case: the card shows", shownCard())
            assertTheCardTakesOnlyTheBarsLine(case, withCard, withoutCard to room, widthDp, bars, buttons)
            if (forItsTitle) {
                val inRow = titleBesideTheButtons(widthDp, bars, buttons, withAttribution = true)
                assertTrue("$case: the bar with its line leaves ${room / d} dp, less than the card's smallest of ${cardSmallest() / d} dp", room >= cardSmallest() - SLACK)
                assertTrue("$case: beside the buttons, with the \"i\" in their row, the title would be $inRow dp, no narrower than its start (${titleStart() / d} dp)", inRow < titleStart() / d)
            }
            assertButtonsWholeAndClear(case, widthDp, heightDp, bars, LayoutDirection.Ltr, card = true, movedByHand = moved)
            assertCardAtItsSmallestOrNotAtAll(case, card = true, withCard, widthDp, bars, buttons)
            assertBarAndTitleWhole(case, withCard, card = true)
        }
    }

    /** At the largest text, under a long instruction and over a 3-button bar. */
    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun onTheSmallestPhoneTheCardOutranksTheArrivalTime() =
        assertTheCardOutranksTheLine(320, 568, threeButtonsAtTheBottom, Scale(2f), turns.last(), listOf(false, true))

    @Test
    @Config(qualifiers = "de-w320dp-h568dp")
    fun inGermanOnTheSmallestPhoneTheCardOutranksTheArrivalTime() =
        assertTheCardOutranksTheLine(320, 568, threeButtonsAtTheBottom, Scale(2f), turns.last(), listOf(false, true))

    /**
     * At font 1.3 with a gesture bar, under a short instruction, the map moved by hand, at twice the
     * density: at the sweeps' density the text rounds lower, and the bar's whole line fits here.
     */
    @Test
    @Config(qualifiers = "w360dp-h320dp-xhdpi")
    fun inASplitScreenTheCardOutranksTheArrivalTime() =
        assertTheCardOutranksTheLine(360, 320, gesture16, Scale(1.3f), turns.first(), listOf(true))

    /**
     * The card outranks the bar's whole line too. On a small phone at the largest text, from 422 to
     * 462 dp tall, the whole bar leaves the card less than its smallest. With a stop to pass, the bar
     * leaves out its distance for the card and keeps the arrival time; with the map moved by hand,
     * the card's title beside the two buttons would be narrower than its start, so the bar leaves
     * out the arrival time too. Without a stop to pass, the bar is whole there.
     */
    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun onASmallPhoneAtTheLargestTextTheCardOutranksTheBarsWholeLine() {
        scale = Scale(2f)
        show(360, 422)
        for (heightDp in 422..462 step 2) {
            windowHeightDp = heightDp
            for ((moved, expected) in listOf(false to WalkFit.Part, true to WalkFit.Least)) {
                val case = "360 x $heightDp dp, '${turns.first().instruction}', $scale, ${noBars.name}, " + if (moved) "map moved by hand" else "following"
                state = walking(card = false, moved, turns.first())
                compose.waitForIdle()
                assertEquals("$case, no card: the bar is whole", WalkFit.Whole, fit())
                val whole = free()
                state = walking(card = true, moved, turns.first())
                compose.waitForIdle()
                assertTrue(
                    "$case: the whole bar leaves the card ${whole / density} dp, less than its smallest of ${cardSmallest() / density} dp",
                    whole < cardSmallest() - SLACK,
                )
                assertEquals("$case, a card: the bar leaves out its line for the card, the distance first", expected, fit())
                assertNotNull("$case: the card shows", shownCard())
                assertCardAtItsSmallestOrNotAtAll(case, card = true, expected, 360, noBars, if (moved) 2 else 1)
                assertBarAndTitleWhole(case, expected, card = true)
            }
        }
    }

    /**
     * Beside the map buttons, the map moved by hand: with the "i" in their row the card's title would
     * be narrower than its readable start, its first three letters and the ellipsis. Where the "i" a
     * gap above the eye is below the banner, it goes there and the card shows, wider by it ([shown]);
     * else the card does not show, though it has the room for its smallest, and the "i" stays in the
     * row. The bar fits as [expected]. At twice the density, as a phone has it.
     */
    private fun assertTheTitleKeepsItsStart(
        widthDp: Int,
        heightDp: Int,
        bars: Bars,
        scale: Scale,
        shown: Boolean,
        direction: LayoutDirection = LayoutDirection.Ltr,
        turn: Maneuver = turns.last(),
        expected: WalkFit = WalkFit.Whole,
    ) {
        this.bars = bars
        this.scale = scale
        state = walking(card = true, movedByHand = true, turn)
        show(widthDp, heightDp, direction)
        val case = "$widthDp x $heightDp dp ${direction.name}, '${turn.instruction}', $scale, ${bars.name}, map moved by hand, a card"
        val d = density
        val fit = fit()
        assertEquals("$case: how the bar fits", expected, fit)
        val buttons = buttons(movedByHand = true, case)
        val inRow = titleBesideTheButtons(widthDp, bars, buttons.size, withAttribution = true)
        assertTrue("$case: with the \"i\" in the buttons' row the title would be $inRow dp, no narrower than its start (${titleStart() / d} dp)", inRow < titleStart() / d)
        assertTrue("$case: the room (${free() / d} dp) is lower than the card's smallest (${cardSmallest() / d} dp)", free() >= cardSmallest() - SLACK)
        assertEquals("$case: the card shows", shown, shownCard() != null)
        val target = attributionTarget(widthDp, heightDp, direction)
        val eye = buttons.first { it.first == "the eye" }.second
        val above = abs(eye.center.x - target.center.x) <= SLACK && abs(eye.top - GAP_TO_BUTTON * d - target.bottom) <= SLACK
        assertEquals("$case: the \"i\" ($target) is a gap above the eye ($eye)", shown, above)
        assertButtonsWholeAndClear(case, widthDp, heightDp, bars, direction, card = true, movedByHand = true)
        assertCardAtItsSmallestOrNotAtAll("$case [$fit]", card = true, fit, widthDp, bars, buttons.size)
        assertBarAndTitleWhole("$case [$fit]", fit, card = true)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun onTheSmallestPhoneTheAttributionGoesAboveTheEyeForTheCardsTitle() =
        assertTheTitleKeepsItsStart(320, 568, noBars, Scale(1.8f), shown = true)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun rightToLeftOnTheSmallestPhoneTheAttributionGoesAboveTheEyeForTheCardsTitle() =
        assertTheTitleKeepsItsStart(320, 568, noBars, Scale(1.8f), shown = true, LayoutDirection.Rtl)

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun onASmallPhoneTheAttributionGoesAboveTheEyeForTheCardsTitle() =
        assertTheTitleKeepsItsStart(360, 640, gesture16, Scale(2f), shown = true)

    /**
     * With a gesture bar of 24 dp the whole bar leaves the room too low for the "i" above the eye:
     * the bar leaves out its line, under which the card shows as wide as the window, below a row of
     * buttons.
     */
    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun onTheSmallestPhoneTheBarLeavesOutItsLineForTheCardsTitle() =
        assertTheCardOutranksTheLine(320, 568, gesture24, Scale(1.8f), turns.last(), listOf(true), WalkFit.Whole, WalkFit.Least, forItsTitle = true)

    /** The same on a small phone at the largest text, where leaving out the distance does. */
    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun onASmallPhoneTheBarLeavesOutItsDistanceForTheCardsTitle() =
        assertTheCardOutranksTheLine(360, 640, gesture24, Scale(2f), turns.last(), listOf(true), WalkFit.Whole, WalkFit.Part, forItsTitle = true)

    /**
     * In a split screen with a 3-button bar at the end, at the normal text size, under a short
     * instruction: the bar with its line's arrival part leaves the card room for its smallest, but
     * not for the "i" above the eye, and the bar's least would not either, so the bar keeps the
     * arrival part and the card does not show.
     */
    @Test
    @Config(qualifiers = "w360dp-h320dp-xhdpi")
    fun inASplitScreenTheCardShowsNotAtAllWithoutItsTitlesStart() = assertTheTitleKeepsItsStart(
        360,
        320,
        Bars("a status bar and a 3-button bar at the end", top = 24, right = 48),
        Scale(1f),
        shown = false,
        turn = turns.first(),
        expected = WalkFit.Part,
    )

    /**
     * On the smallest phone on its side at the largest text, under a two-line instruction: with a
     * gesture bar the bar's least does not fit beside the buttons under the whole banner, and a row
     * of them over the room's edges would cover the banner's text, so the banner leaves out the
     * instruction's second line (the bar's line and the card have given way before). Then the
     * buttons fit beside the bar, which keeps its values whole, and screen readers still say the
     * whole instruction. Without the system bars they fit beside the bar under the whole banner, and
     * the bar keeps the arrival part of its line.
     */
    @Test
    @Config(qualifiers = "w568dp-h320dp")
    fun whereTheButtonsWouldCoverTheBannersTextItLeavesOutLinesOfItsInstruction() {
        scale = Scale(2f)
        val instruction = turns.last().instruction
        state = walking(card = false, movedByHand = true, turns.last())
        show(568, 320)
        val heights = mutableMapOf<String, Float>()
        for ((bars, expected) in listOf(noBars to WalkFit.PartBeside, gesture16 to WalkFit.LeastBeside)) {
            this.bars = bars
            compose.waitForIdle()
            val case = "568 x 320 dp at font 2, ${bars.name}"
            val buttons = buttons(movedByHand = true, case)
            for ((name, b) in buttons) {
                for ((other, r) in barTexts() + bannerTexts()) assertFalse("$case: $name ($b) covers $other ($r)", b meets r)
            }
            assertBarAndTitleWhole(case, fit(), card = false)
            assertEquals("$case: the buttons are beside the bar", expected, fit())
            val node = instructionNode(instruction)
            assertNotCut(case, "the instruction", node)
            heights[bars.name] = node.boundsInRoot.height
            val info = view.accessibilityNodeProvider.createAccessibilityNodeInfo(node.id)
            assertEquals("$case: what TalkBack reads of the instruction", instruction, info?.text?.toString())
        }
        val whole = heights.getValue(noBars.name)
        val shortened = heights.getValue(gesture16.name)
        assertEquals("the instruction with a gesture bar, in lines of the instruction without bars (two)", 1f, 2 * shortened / whole, 0.1f)
    }

    /** The end button's 48 dp target: the button grown to 48 dp wide round its middle, as its minimum touch target is. */
    private fun endTarget(): Rect {
        val button = one(hasContentDescription(string(R.string.nav_end)), merged = true)!!.boundsInRoot
        val grow = max(0f, 48 * density - button.width) / 2
        return Rect(button.left - grow, button.top, button.right + grow, button.bottom)
    }

    /** Where [box] starts and ends across [bar], in dp from the bar's start edge: from its right edge right to left. */
    private fun across(bar: Rect, box: Rect, direction: LayoutDirection): ClosedFloatingPointRange<Float> =
        if (direction == LayoutDirection.Ltr) (box.left - bar.left) / density..(box.right - bar.left) / density
        else (bar.right - box.right) / density..(bar.right - box.left) / density

    /**
     * The time left starts at the bar's start, after its padding, and the extra time ends at its
     * end, before the end button: side by side at normal text, one under the other at large text.
     * Right to left the bar is mirrored, not set from the left.
     */
    private fun assertTimeLeftAtTheStartAndExtraTimeAtTheEnd(direction: LayoutDirection) {
        state = walking(card = false, movedByHand = false, turns.first())
        show(411, 891, direction)
        for ((scale, beside) in listOf(Scale(1f) to true, Scale(2f) to false)) {
            this.scale = scale
            compose.waitForIdle()
            val case = "${direction.name}, $scale"
            val bar = one(hasTestTag(BarTag))!!.boundsInRoot
            val time = across(bar, timeNode().boundsInRoot, direction)
            val extra = across(bar, one(hasText(extraTime), merged = true)!!.boundsInRoot, direction)
            val end = across(bar, endTarget(), direction)
            assertEquals("$case: where the time left starts, of $time", 20f, time.start, SLACK / density)
            assertEquals("$case: where the extra time ends, of $extra, before the 4 dp gap to the end button ($end)", end.start - 4f, extra.endInclusive, SLACK / density)
            val timeBox = timeNode().boundsInRoot
            val extraBox = one(hasText(extraTime), merged = true)!!.boundsInRoot
            if (beside) {
                assertTrue("$case: the extra time ($extra) is after the time left ($time)", extra.start >= time.endInclusive - SLACK / density)
                assertTrue("$case: the extra time is beside the time left", extraBox.top < timeBox.bottom && extraBox.bottom > timeBox.top)
            } else {
                assertTrue("$case: the extra time ($extraBox) is under the time left ($timeBox)", extraBox.top >= timeBox.bottom - SLACK)
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theTimeLeftIsAtTheBarsStartAndTheExtraTimeAtItsEnd() = assertTimeLeftAtTheStartAndExtraTimeAtTheEnd(LayoutDirection.Ltr)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun rightToLeftTheTimeLeftIsAtTheBarsStartAndTheExtraTimeAtItsEnd() = assertTimeLeftAtTheStartAndExtraTimeAtTheEnd(LayoutDirection.Rtl)

    /**
     * Beside the map buttons the bar ends a margin before them, and they keep clear of a 3-button
     * bar at the end themselves: the bar leaves out that bar's inset, and its end button ends the
     * panel's own padding, 12 dp, before the bar's end, not that and the inset. A phone on its side
     * at large text, under a two-line instruction: the buttons are beside the bar in both directions.
     */
    private fun assertBesideTheButtonsTheBarLeavesOutTheEndInset(direction: LayoutDirection) {
        bars = allBars(onItsSide = true, direction).single { it.name == "a status bar and a 3-button bar at the end" }
        scale = Scale(2f)
        state = walking(card = false, movedByHand = true, turns.last())
        show(640, 320, direction)
        val fit = fit()
        val bar = one(hasTestTag(BarTag))!!.boundsInRoot
        val end = across(bar, endTarget(), direction)
        assertEquals("${direction.name} [$fit]: where the end button's target ends, of the bar's ${bar.width / density} dp", bar.width / density - 12f, end.endInclusive, SLACK / density)
        assertTrue("${direction.name}: the buttons are beside the bar [$fit]", fit == WalkFit.WholeBeside || fit == WalkFit.PartBeside || fit == WalkFit.LeastBeside)
    }

    @Test
    @Config(qualifiers = "w640dp-h320dp")
    fun besideTheButtonsTheBarLeavesOutTheInsetOfA3ButtonBarAtTheEnd() = assertBesideTheButtonsTheBarLeavesOutTheEndInset(LayoutDirection.Ltr)

    @Test
    @Config(qualifiers = "w640dp-h320dp")
    fun rightToLeftBesideTheButtonsTheBarLeavesOutTheInsetOfA3ButtonBarAtTheEnd() = assertBesideTheButtonsTheBarLeavesOutTheEndInset(LayoutDirection.Rtl)

    private companion object {
        /** Rounding, in px. */
        const val SLACK = 0.5f

        /** The attribution's icon (MapLibre's), its target round it, and the gap between the text and the icon, in dp. */
        const val ICON = 21f
        const val TARGET = 48f
        const val GAP = 8f

        /** Between the "i"'s target and the button it leads, as between the buttons, in dp. */
        const val GAP_TO_BUTTON = 12f

        /** Round the banner's surface, inside the banner's bounds, in dp: the map shows there. */
        const val BANNER_MARGIN = 8f

        /** What the walk keeps for its rail at the start edge, in dp: the map's content padding there. */
        const val RAIL_ROOM = 32f

        /** A stop's glyph on the rail, in dp: the rail draws nothing in no more height than that. */
        const val RAIL_GLYPH = 16f

        /** Round the card's paper, above and below it, and inside the paper round its picture and texts, in dp. */
        const val CARD_MARGIN = 8f
        const val CARD_PADDING = 12f

        /** The least height of a touch target, in dp: the card's paper is never lower. */
        const val TOUCH_TARGET = 48f

        /** The card's picture, in dp, as high where the card has the room, and the space after it. */
        const val THUMBNAIL = 56f
        const val THUMBNAIL_GAP = 14f

        /** Beside the card's paper, inside its place, in dp. */
        const val CARD_SIDE = 12f

        /** A map button, and the margin before the buttons' row, in dp. */
        const val BUTTON = 48f
        const val BUTTON_MARGIN = 12f

        /** What a text cut short ends with. */
        const val ELLIPSIS = "\u2026"

        /** The most of the window the card and the bar take together, beyond which the card keeps only its least. */
        const val SHARE = 0.5f

        /** Inside the bar's paper: above, below, before and after its texts, in dp. */
        const val PANEL_TOP = 14f
        const val PANEL_BOTTOM = 10f
        const val PANEL_START = 20f
        const val PANEL_END = 12f

        /** Between the bar's texts and its end button, and the hairline between the time left and the extra time with the space round it, in dp. */
        const val END_GAP = 4f
        const val EXTRA_SEPARATOR = 25f
    }
}
