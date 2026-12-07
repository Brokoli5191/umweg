package app.brokoli5191.umweg.feature.navigate

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import kotlin.math.max
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The map buttons of the walk, recenter (once the map was moved by hand) and the eye for the
 * places off the route, on a small and a typical phone held upright and on three phones on their
 * side, at font scales from 1.0 to 2.0, with and without the passing card, and under no system
 * bars, a status bar with a gesture bar of 16 or 24 dp, or a status bar with a 3-button bar of
 * 48 dp (at the bottom, or at either side with the phone on its side). Each button keeps a whole
 * 48 x 48 dp target inside the window and its bars, and covers nothing: not the banner, the card,
 * the bar, the rail, the other button, the map attribution or its "i". Where they go is known
 * from the first frame, and moving them keeps the keyboard focus on them.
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

    /** The bars of each kind of navigation. On its side, a phone has its 3-button bar at a side, mostly the end. */
    private fun allBars(onItsSide: Boolean, direction: LayoutDirection): List<Bars> {
        val ltr = direction == LayoutDirection.Ltr
        return listOf(noBars, gesture16, gesture24) + if (onItsSide) {
            listOf(
                Bars("a status bar and a 3-button bar at the end", top = 24, left = if (ltr) 0 else 48, right = if (ltr) 48 else 0),
                Bars("a status bar and a 3-button bar at the start", top = 24, left = if (ltr) 48 else 0, right = if (ltr) 0 else 48),
            )
        } else {
            listOf(Bars("a status bar and a 3-button bar at the bottom", top = 24, bottom = 48))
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

    private val actions = object : NavigateActions {
        override fun onEnd() = Unit
        override fun onShowOthersChange(show: Boolean) = Unit
        override fun onFollowChange(follow: Boolean) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    private var state by mutableStateOf(walking(card = false, movedByHand = false))
    private var bars by mutableStateOf(noBars)
    private var scale by mutableStateOf(Scale(1f))
    private lateinit var inputMode: InputModeManager

    private val density get() = RuntimeEnvironment.getApplication().resources.displayMetrics.density
    private fun string(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private fun insets(bars: Bars): WindowInsetsCompat {
        fun px(dp: Int) = (dp * density).roundToInt()
        return WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(bars.top), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(px(bars.left), 0, px(bars.right), px(bars.bottom)))
            .build()
    }

    /** Draws the walk in a window of the given size; [bars], [scale] and [state] change it from then on. */
    private fun show(widthDp: Int, heightDp: Int, direction: LayoutDirection = LayoutDirection.Ltr) {
        compose.setContent {
            inputMode = LocalInputModeManager.current
            CompositionLocalProvider(LocalInspectionMode provides true) {
                // The font scale and the direction inside the insets: those draw in a view of their own.
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.WindowInsets(insets(bars)) then
                        DeviceConfigurationOverride.FontScale(if (scale.curve) 1f else scale.value) then
                        DeviceConfigurationOverride.LayoutDirection(direction),
                ) {
                    OnTheSystemsCurve(scale) {
                        UmwegTheme { Box(Modifier.size(widthDp.dp, heightDp.dp)) { NavigateScreen(state, actions) } }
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

    private fun attributionInset(): Float = one(SemanticsMatcher.keyIsDefined(AttributionEndInsetKey))!!.config[AttributionEndInsetKey].value

    /** Overlap by more than rounding. */
    private infix fun Rect.meets(other: Rect) =
        left < other.right - SLACK && other.left < right - SLACK && top < other.bottom - SLACK && other.top < bottom - SLACK

    /**
     * Where the map puts its attribution's "i" (MapLibre's control, which does not run here) and
     * the attribution text, by the rules of UmwegMap and AttributionTarget in core/design: the
     * icon, 21 dp, ends 8 dp inside the bar at the end and the inset the walk screen gives the map
     * for its buttons, and 8 dp above the card or the bar; its 48 dp target is 13.5 dp larger on
     * each side, never past the window's edge. The text ends 8 dp before the icon, starts 12 dp
     * after the rail's room and ends 10 dp above the card or the bar; how many lines it takes is
     * not known here, so it is taken up to the top of the map's room.
     */
    private fun attribution(widthDp: Int, heightDp: Int, bars: Bars, direction: LayoutDirection, inset: Float, roomTop: Float, roomBottom: Float): Pair<Rect, Rect?> {
        val d = density
        val ltr = direction == LayoutDirection.Ltr
        val endBar = (if (ltr) bars.right else bars.left).toFloat()
        val startBar = (if (ltr) bars.left else bars.right).toFloat()
        val targetFromEnd = max(0f, endBar + inset + GAP - TARGET_PADDING)
        val iconOuter = targetFromEnd + TARGET_PADDING
        val iconInner = iconOuter + ICON
        val bottom = max(bars.bottom.toFloat(), heightDp - roomBottom / d)
        val iconBottom = heightDp - max(0f, bottom + GAP - TARGET_PADDING) - TARGET_PADDING
        fun across(fromStart: Float, fromEnd: Float, top: Float, bottom: Float) =
            if (ltr) Rect(fromStart * d, top * d, (widthDp - fromEnd) * d, bottom * d) else Rect(fromEnd * d, top * d, (widthDp - fromStart) * d, bottom * d)
        val icon = across(widthDp - iconInner, iconOuter, iconBottom - ICON, iconBottom)
        val textBottom = heightDp - (bottom + 10f)
        val text = across(startBar + RAIL_ROOM + 12f, iconInner + GAP, roomTop / d, textBottom).takeIf { textBottom > roomTop / d }
        return icon to text
    }

    private fun assertButtonsWholeAndClear(case: String, widthDp: Int, heightDp: Int, bars: Bars, direction: LayoutDirection, card: Boolean, movedByHand: Boolean) {
        val d = density
        val eye = one(hasContentDescription(string(R.string.nav_others)))!!.boundsInRoot
        val recenter = one(hasContentDescription(string(R.string.nav_recenter)))?.boundsInRoot
        assertEquals("$case: recenter shows once the map was moved by hand", movedByHand, recenter != null)
        val banner = one(hasTestTag(BannerTag))!!.boundsInRoot
        val bar = one(hasTestTag(BarTag))!!.boundsInRoot
        val rail = one(hasContentDescription(string(R.string.nav_progress)))!!.boundsInRoot
        // The card as it is drawn: inside its place, which keeps the end bar's inset beside it.
        val cardBox = one(hasText(string(R.string.nav_passing)), merged = true)?.boundsInRoot
        assertEquals("$case: the card shows", card, cardBox != null)
        // The map's room ends where the card's place starts (the bar's top without a card; an empty place has no bounds).
        val roomBottom = one(hasTestTag(PassingTag))!!.positionInRoot.y
        val (icon, text) = attribution(widthDp, heightDp, bars, direction, attributionInset(), banner.bottom, roomBottom)
        val others = listOfNotNull(
            "the banner" to banner,
            "the bar" to bar,
            "the rail" to rail,
            cardBox?.let { "the card" to it },
            "the attribution's \"i\"" to icon,
            text?.let { "the attribution" to it },
        )
        val safe = Rect(bars.left * d, bars.top * d, (widthDp - bars.right) * d, (heightDp - bars.bottom) * d)
        for ((name, b) in listOfNotNull("the eye" to eye, recenter?.let { "recenter" to it })) {
            assertTrue("$case: $name is ${b.width / d} x ${b.height / d} dp", b.width >= 48 * d - SLACK && b.height >= 48 * d - SLACK)
            assertTrue(
                "$case: $name ($b) is not inside the window and clear of its bars ($safe)",
                b.left >= safe.left - SLACK && b.top >= safe.top - SLACK && b.right <= safe.right + SLACK && b.bottom <= safe.bottom + SLACK,
            )
            for ((other, r) in others) assertFalse("$case: $name ($b) covers $other ($r)", b meets r)
        }
        if (recenter != null) assertFalse("$case: the buttons overlap: $recenter, $eye", recenter meets eye)
        assertTrue("$case: the attribution's \"i\" ($icon) is under the card or the bar (from $roomBottom)", icon.bottom <= roomBottom + SLACK)
    }

    private fun sweep(widthDp: Int, heightDp: Int, direction: LayoutDirection = LayoutDirection.Ltr) {
        show(widthDp, heightDp, direction)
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
                            assertButtonsWholeAndClear(case, widthDp, heightDp, bars, direction, card, movedByHand)
                        }
                    }
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun onASmallPhoneTheMapButtonsAreWholeAndCoverNothing() = sweep(360, 640)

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

    /** Where the buttons are, the map's room, and the inset that keeps the attribution's "i" beside the buttons. */
    private data class Arrangement(val eye: Rect, val recenter: Rect?, val room: Rect, val attributionInset: Float)

    private fun arrangement() = Arrangement(
        eye = one(hasContentDescription(string(R.string.nav_others)))!!.boundsInRoot,
        recenter = one(hasContentDescription(string(R.string.nav_recenter)))?.boundsInRoot,
        room = one(hasTestTag(MapRoomTag))!!.boundsInRoot,
        attributionInset = attributionInset(),
    )

    /** The first frame, and no frame after it, already shows the arrangement the screen keeps. */
    private fun assertFirstFrameIsTheLast(widthDp: Int, heightDp: Int, bars: Bars, card: Boolean): Arrangement {
        this.bars = bars
        state = walking(card, movedByHand = true)
        // Without frames after the first, what one frame measures and the next one reads would show.
        compose.mainClock.autoAdvance = false
        show(widthDp, heightDp)
        val first = arrangement()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals("the first frame differs from the last", arrangement(), first)
        return first
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp")
    fun withoutACardTheFirstFrameHasTheButtonsOneAboveTheOther() {
        val first = assertFirstFrameIsTheLast(891, 411, gesture16, card = false)
        assertTrue("recenter is above the eye: ${first.recenter}, ${first.eye}", first.recenter!!.bottom <= first.eye.top)
        assertEquals("the \"i\" is beside one button and its margin", 60f, first.attributionInset, 0.5f)
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun onAShortPhoneOnItsSideTheFirstFrameHasTheButtonsBesideTheCard() {
        val first = assertFirstFrameIsTheLast(800, 360, gesture16, card = true)
        val card = one(hasText(string(R.string.nav_passing)), merged = true)!!.boundsInRoot
        val place = one(hasTestTag(PassingTag))!!.boundsInRoot
        assertTrue("the buttons are after the card's end: ${first.recenter}, $card", first.recenter!!.left >= card.right)
        assertTrue("the buttons are in the card's height: ${first.eye}, $place", first.eye.top >= place.top && first.eye.bottom <= place.bottom)
        assertEquals("the \"i\" is at the end of the room above the card", 0f, first.attributionInset, 0.5f)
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

    private companion object {
        /** Rounding, in px. */
        const val SLACK = 0.5f

        /** The attribution's icon (MapLibre's), its target's padding round it and its gap, in dp. */
        const val ICON = 21f
        const val TARGET_PADDING = 13.5f
        const val GAP = 8f

        /** What the walk keeps for its rail at the start edge, in dp: the map's content padding there. */
        const val RAIL_ROOM = 32f
    }
}
