package app.brokoli5191.umweg.feature.navigate

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.then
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
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The order in which TalkBack reads the walk screen, as it asks for it: Compose tells it, node by
 * node, which one comes next, and only while a screen reader is on. It goes by where things are,
 * row by row from the top and each row from the start edge, so it is the same on the screen in
 * either direction: the banner, the map's room, the card and the bar, with the map buttons where
 * they are, in the room, beside the card or beside the bar, or drawn over the room's edges where
 * the window is too short for them ([WalkFit.TooShort]). Each window here has the buttons in the
 * same place in both directions. The map here is the preview's stand-in and comes first; in the
 * app the map is a traversal group of its own with a later traversal index, so TalkBack reads it
 * last.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WalkReadingOrderTest {
    @get:Rule
    val compose = createComposeRule()

    /** System bars in dp: a status bar at the top, a navigation bar at the bottom or at the end side. */
    private data class Bars(val top: Int = 0, val bottom: Int = 0, val end: Int = 0)

    private val noBars = Bars()
    private val gesture16 = Bars(top = 24, bottom = 16)
    private val threeButtonsAtTheEnd = Bars(top = 24, end = 48)

    private val short = Maneuver(ManeuverKind.Left, "Turn left.", 100.0, 80.0, pathIndex = 1)
    private val long = Maneuver(ManeuverKind.Left, "Turn left into Elmwyn Lane, then keep right past the fountain.", 100.0, 80.0, pathIndex = 1)

    private val stop = Poi("p", Category.Historic, TestWalk.start, Attribution(SourceKind.OpenStreetMap), name = "Memorial to the Fallen of the Parishes of Elmwyn and Quillgate")

    /** A walk with the map moved by hand, so that both map buttons show. */
    private fun walking(card: Boolean, turn: Maneuver) = NavigateUiState(
        route = listOf(TestWalk.start, TestWalk.end),
        destination = TestWalk.end,
        position = Fix(TestWalk.start, bearing = 0f, accuracyMeters = 5f),
        next = UpcomingManeuver(index = 1, maneuver = turn, distanceMeters = 120.0),
        remainingMeters = 3_080.0,
        remainingSeconds = 41 * 60.0,
        arrivalMillis = 1_780_324_500_000L,
        extra = ExtraTime.Left(372.0),
    ).copy(passing = stop.takeIf { card }, following = false)

    private val actions = object : NavigateActions {
        override fun onEnd() = Unit
        override fun onShowOthersChange(show: Boolean) = Unit
        override fun onFollowChange(follow: Boolean) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private lateinit var view: View

    private val density get() = RuntimeEnvironment.getApplication().resources.displayMetrics.density
    private fun string(id: Int, vararg args: Any) = RuntimeEnvironment.getApplication().getString(id, *args)
    private val locale get() = RuntimeEnvironment.getApplication().resources.configuration.locales[0]

    /** A screen reader on, as TalkBack turns it on: Compose orders the nodes for it only then. */
    @Before
    fun screenReaderOn() {
        val manager = RuntimeEnvironment.getApplication().getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
    }

    private fun insets(bars: Bars, direction: LayoutDirection): WindowInsetsCompat {
        fun px(dp: Int) = (dp * density).roundToInt()
        val ltr = direction == LayoutDirection.Ltr
        return WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(bars.top), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(px(if (ltr) 0 else bars.end), 0, px(if (ltr) bars.end else 0), px(bars.bottom)))
            .build()
    }

    /** Draws [state] in a window of the given size, in [direction], which changes it from then on. */
    private fun show(widthDp: Int, heightDp: Int, bars: Bars, fontScale: Float, state: NavigateUiState) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                // Made anew in each direction, as a phone does when its language changes.
                key(direction) {
                    DeviceConfigurationOverride(
                        DeviceConfigurationOverride.WindowInsets(insets(bars, direction)) then
                            DeviceConfigurationOverride.FontScale(fontScale) then
                            DeviceConfigurationOverride.LayoutDirection(direction),
                    ) {
                        // The insets draw in a view of their own: the walk is in this one.
                        view = LocalView.current
                        UmwegTheme { Box(Modifier.size(widthDp.dp, heightDp.dp)) { NavigateScreen(state, actions) } }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Where a node is drawn; null for one not placed, which is neither drawn nor read. */
    private fun bounds(matcher: SemanticsMatcher, merged: Boolean = false): Rect? =
        compose.onAllNodes(matcher, useUnmergedTree = !merged).fetchSemanticsNodes().singleOrNull()?.takeIf { it.layoutInfo.isPlaced }?.boundsInRoot

    /** Where the map buttons are, from where they are drawn, or over the room's edges where the window is too short for them. */
    private fun where(): String {
        val fit = compose.onAllNodes(SemanticsMatcher.keyIsDefined(WalkFitKey), useUnmergedTree = true).fetchSemanticsNodes().single().config[WalkFitKey]
        if (fit == WalkFit.TooShort) return "over the room's edges"
        val eye = bounds(hasContentDescription(string(R.string.nav_others)))!!
        val recenter = bounds(hasContentDescription(string(R.string.nav_recenter)))!!
        val bar = bounds(hasTestTag(BarTag))!!
        val card = bounds(hasText(string(R.string.nav_passing), substring = true), merged = true)
        return when {
            eye.top >= bar.top - SLACK -> "beside the bar"
            card != null && eye.top >= card.top - SLACK -> "beside the card"
            recenter.bottom <= eye.top + SLACK -> "in the room, one above the other"
            else -> "in the room, side by side"
        }
    }

    /** What TalkBack reads, in its order, by name: the node each one says comes next, from the first. */
    private fun readingOrder(instruction: String): List<String> {
        val provider = view.accessibilityNodeProvider
        val any = SemanticsMatcher("any node") { true }
        val nodes = compose.onAllNodes(any, useUnmergedTree = true).fetchSemanticsNodes().associateBy { it.id }
        // What a node that speaks for its children says is in the merged tree.
        val merged = compose.onAllNodes(any).fetchSemanticsNodes().associateBy { it.id }
        val next = nodes.keys.mapNotNull { id ->
            val after = provider.createAccessibilityNodeInfo(id)?.extras?.getInt(TRAVERSAL_BEFORE, NONE) ?: NONE
            if (after == NONE) null else id to after
        }.toMap()
        val first = next.keys.filter { it !in next.values }
        assertEquals("one node is read first, of ${next.size + 1} in order", 1, first.size)
        val order = mutableListOf(first.single())
        while (true) {
            val after = next[order.last()] ?: break
            if (after in order) break
            order += after
        }
        return order.map { id -> (merged[id] ?: nodes[id])?.let { name(it, instruction) } ?: "node $id" }
    }

    private fun name(node: SemanticsNode, instruction: String): String {
        val said = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        fun says(id: Int, vararg args: Any) = string(id, *args) in said
        return when {
            WalkFitKey in node.config -> "map"
            hasAnyAncestor(hasTestTag(BannerTag)).matches(node) -> if (instruction in said) "instruction" else "distance"
            says(R.string.nav_progress) -> "rail"
            says(R.string.nav_recenter) -> "recenter"
            says(R.string.nav_others) -> "eye"
            says(R.string.nav_end) -> "end"
            says(R.string.nav_extra, Formats.duration(372.0, locale)) -> "extra"
            // The card says its label first, the time left's node its line after it.
            said.any { it.startsWith(string(R.string.nav_passing)) } -> "card"
            said.any { it.startsWith(Formats.duration(41 * 60.0, locale)) } -> "time"
            else -> said.joinToString().ifEmpty { "node ${node.id}" }
        }
    }

    /** In both directions, the map buttons are [where] it says and TalkBack reads the screen in the [expected] order. */
    private fun assertReadAsShown(widthDp: Int, heightDp: Int, bars: Bars, fontScale: Float, card: Boolean, turn: Maneuver, where: String, expected: List<String>) {
        show(widthDp, heightDp, bars, fontScale, walking(card, turn))
        val seen = LayoutDirection.entries.associateWith { direction ->
            this.direction = direction
            compose.waitForIdle()
            where() to readingOrder(turn.instruction)
        }
        assertEquals("where the buttons are and what TalkBack reads, by direction", LayoutDirection.entries.associateWith { where to expected }, seen)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun withTheButtonsInTheRoomOneAboveTheOtherTalkBackReadsTheScreenInOrder() = assertReadAsShown(
        360, 640, noBars, 1f, card = true, short, "in the room, one above the other",
        listOf("map", "distance", "instruction", "rail", "recenter", "eye", "card", "time", "extra", "end"),
    )

    @Test
    @Config(qualifiers = "w891dp-h411dp")
    fun withTheButtonsInTheRoomSideBySideTalkBackReadsTheScreenInOrder() = assertReadAsShown(
        891, 411, noBars, 1f, card = true, short, "in the room, side by side",
        listOf("map", "distance", "instruction", "rail", "recenter", "eye", "card", "time", "extra", "end"),
    )

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun withTheButtonsBesideTheCardTalkBackReadsTheScreenInOrder() = assertReadAsShown(
        800, 360, noBars, 2f, card = true, short, "beside the card",
        listOf("map", "distance", "instruction", "card", "recenter", "eye", "time", "extra", "end"),
    )

    /**
     * With a gesture bar at font 1.8 the room between the banner and the bar is lower than the
     * card's least, not than its smallest: the card takes all of it, its picture lower, with the
     * buttons beside it, and TalkBack reads it in its place, after the banner and before the
     * buttons, not first. No room is left for the rail.
     */
    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun whereTheCardIsLowerThanItsLeastTalkBackReadsItInItsPlace() = assertReadAsShown(
        800, 360, gesture16, 1.8f, card = true, short, "beside the card",
        listOf("map", "distance", "instruction", "card", "recenter", "eye", "time", "extra", "end"),
    )

    /** The room left between a two-line instruction and the bar is too low for the rail here: it is neither drawn nor read. */
    @Test
    @Config(qualifiers = "w640dp-h320dp")
    fun withTheButtonsBesideTheBarTalkBackReadsTheScreenInOrder() = assertReadAsShown(
        640, 320, threeButtonsAtTheEnd, 2f, card = false, long, "beside the bar",
        listOf("map", "distance", "instruction", "time", "extra", "end", "recenter", "eye"),
    )

    /**
     * Passing a stop where the buttons sit beside the bar, the card has no room for its smallest (a
     * touch target round one line of its title): it is not shown, so TalkBack does not read it
     * either, neither first nor anywhere else.
     */
    @Test
    @Config(qualifiers = "w640dp-h320dp")
    fun whereTheCardHasNoRoomBesideTheBarTalkBackReadsTheScreenWithoutIt() = assertReadAsShown(
        640, 320, threeButtonsAtTheEnd, 2f, card = true, long, "beside the bar",
        listOf("map", "distance", "instruction", "time", "extra", "end", "recenter", "eye"),
    )

    /**
     * Here a row of buttons over the room's edges would cover the banner's text: the banner keeps one
     * line of the instruction, and the buttons fit beside the bar. TalkBack reads the instruction
     * whole, then the bar, then the buttons. The room that line leaves is too low for the rail:
     * it is neither drawn nor read.
     */
    @Test
    @Config(qualifiers = "w690dp-h320dp")
    fun whereTheBannerLeavesOutLinesTalkBackReadsTheScreenInOrder() = assertReadAsShown(
        690, 320, gesture16, 2f, card = false, long, "beside the bar",
        listOf("map", "distance", "instruction", "time", "extra", "end", "recenter", "eye"),
    )

    /** The room between the banner and the bar is too low for the rail here as well: it is neither drawn nor read. */
    @Test
    @Config(qualifiers = "w360dp-h320dp")
    fun inAWindowTooShortForTheButtonsTalkBackReadsTheScreenInOrder() = assertReadAsShown(
        360, 320, gesture16, 2f, card = false, long, "over the room's edges",
        listOf("map", "distance", "instruction", "recenter", "eye", "time", "extra", "end"),
    )

    /**
     * Passing a stop in a window too short for the buttons (a split screen), the card has no room
     * for its smallest either: it is not shown, nor read. Nor is the rail, which has no more height
     * than a stop's glyph here.
     */
    @Test
    @Config(qualifiers = "w360dp-h320dp")
    fun whereTheCardHasNoRoomInAWindowTooShortForTheButtonsTalkBackReadsTheScreenWithoutIt() = assertReadAsShown(
        360, 320, gesture16, 1.5f, card = true, long, "over the room's edges",
        listOf("map", "distance", "instruction", "recenter", "eye", "time", "extra", "end"),
    )

    private companion object {
        /** Rounding, in px. */
        const val SLACK = 0.5f

        /** Where Compose puts, for tests, the node read after this one. */
        const val TRAVERSAL_BEFORE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
        const val NONE = -1
    }
}
