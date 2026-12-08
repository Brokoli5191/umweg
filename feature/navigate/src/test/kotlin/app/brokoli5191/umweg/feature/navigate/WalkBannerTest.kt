package app.brokoli5191.umweg.feature.navigate

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.format.Formats
import app.brokoli5191.umweg.core.design.format.UnitSystem
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import java.util.Locale
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The banner and the bar right to left, with English text. Up to 1.1.0 nothing set the direction
 * of a paragraph, and English was laid out right to left: cut into runs, "390 ft" read "ft 390",
 * "Turn left." read ".Turn left", and a final "." was shaped apart from the words before it,
 * without the hand font's kerning between it and their last letter, so that "Turn left.", laid
 * out only as wide as it measured as one run, broke as "Turn" / ".left". Each paragraph now takes
 * its direction from its own text. What is drawn shows in the height of a text's node and in its
 * marks in the picture: GetTextLayoutResult lays the text out again and need not lay it out as
 * it was drawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WalkBannerTest {
    @get:Rule
    val compose = createComposeRule()

    /** Short instructions that end in "t.", a pair the hand font kerns. */
    private val instructions = listOf("Turn left.", "Walk east.")

    private fun walking(instruction: String) = NavigateUiState(
        route = listOf(TestWalk.start, TestWalk.end),
        destination = TestWalk.end,
        position = Fix(TestWalk.start, bearing = 0f, accuracyMeters = 5f),
        next = UpcomingManeuver(index = 1, maneuver = Maneuver(ManeuverKind.Left, instruction, 100.0, 80.0, pathIndex = 1), distanceMeters = 120.0),
        remainingMeters = 3_080.0,
        remainingSeconds = 41 * 60.0,
        arrivalMillis = 1_780_324_500_000L,
        extra = ExtraTime.Left(372.0),
    )

    private val actions = object : NavigateActions {
        override fun onEnd() = Unit
        override fun onShowOthersChange(show: Boolean) = Unit
        override fun onFollowChange(follow: Boolean) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    private var instruction by mutableStateOf(instructions.first())
    private var direction by mutableStateOf(LayoutDirection.Ltr)

    private val density get() = RuntimeEnvironment.getApplication().resources.displayMetrics.density

    /**
     * Draws the walk in a window of the given size; [instruction] and [direction] change it from
     * then on. The direction is set here, not by the language: the tests' manifest does not say
     * the app supports right to left.
     */
    private fun show(widthDp: Int, heightDp: Int, fontScale: Float) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                // Made anew in each direction, as a phone does when its language changes.
                key(direction) {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale) then DeviceConfigurationOverride.LayoutDirection(direction)) {
                        UmwegTheme { Box(Modifier.size(widthDp.dp, heightDp.dp)) { NavigateScreen(walking(instruction), actions) } }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** How tall the banner draws [instruction], in dp. */
    private fun height(instruction: String): Float =
        compose.onNode(hasText(instruction) and hasAnyAncestor(hasTestTag(BannerTag)), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.height / density

    private fun assertAsTallBothWays(widthDp: Int, heightDp: Int, fontScale: Float) {
        show(widthDp, heightDp, fontScale)
        val heights = LayoutDirection.entries.associateWith { direction ->
            this.direction = direction
            instructions.associateWith {
                instruction = it
                compose.waitForIdle()
                height(it)
            }
        }
        assertEquals(
            "$widthDp x $heightDp dp, font $fontScale: the instructions' heights in dp right to left, as left to right (one line)",
            heights.getValue(LayoutDirection.Ltr),
            heights.getValue(LayoutDirection.Rtl),
        )
    }

    /**
     * The distance, the instruction and the bar's extra time right to left are drawn as left to
     * right: one line, the same two words in the same order, the full stop at the end. The
     * banner's text stands at its right, as far from the banner's right edge as it is from the
     * left edge left to right.
     */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun rightToLeftTheBannerAndTheBarReadAsLeftToRight() {
        show(411, 891, 1f)
        // As the walk writes them, with no-break spaces: "390 ft", "+6 min".
        val locale = Locale.ENGLISH
        val texts = listOf(Formats.distance(120.0, locale, UnitSystem.forDevice(locale, locale)), "Turn left.", "+" + Formats.duration(372.0, locale))
        class Drawn(val lines: Int, val halves: Pair<Int, Int>, val fromLeft: Float, val fromRight: Float)
        val drawn = LayoutDirection.entries.associateWith { direction ->
            this.direction = direction
            compose.waitForIdle()
            val banner = compose.onNode(hasTestTag(BannerTag)).fetchSemanticsNode().boundsInRoot
            texts.associateWith { text ->
                val marks = compose.marks(compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot)
                val line = marks.lines.first()
                val extent = marks.extent(line)
                Drawn(marks.lines.size, marks.halves(line), (marks.left + extent.first - banner.left) / density, (banner.right - marks.left - extent.last - 1) / density)
            }
        }
        for (text in texts) {
            val ltr = drawn.getValue(LayoutDirection.Ltr).getValue(text)
            val rtl = drawn.getValue(LayoutDirection.Rtl).getValue(text)
            assertEquals("\"$text\": lines left to right and right to left", 1 to 1, ltr.lines to rtl.lines)
            // Cut into runs, the words swap places, or the "." moves to the other end: the halves' widths change.
            assertTrue(
                "\"$text\" right to left: its two words, widths in px from the left, ${rtl.halves}, as left to right, ${ltr.halves}",
                abs(ltr.halves.first - rtl.halves.first) <= 2 && abs(ltr.halves.second - rtl.halves.second) <= 2,
            )
        }
        for (text in texts.take(2)) {
            val ltr = drawn.getValue(LayoutDirection.Ltr).getValue(text)
            val rtl = drawn.getValue(LayoutDirection.Rtl).getValue(text)
            assertTrue(
                "\"$text\": right to left ${rtl.fromRight} dp from the banner's right edge, left to right ${ltr.fromLeft} dp from its left edge",
                abs(rtl.fromRight - ltr.fromLeft) <= 3,
            )
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun rightToLeftOnAShortPhoneOnItsSideAShortInstructionTakesOneLine() = assertAsTallBothWays(800, 360, 1f)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun rightToLeftOnATypicalPhoneAtLargeTextAShortInstructionTakesOneLine() = assertAsTallBothWays(411, 891, 2f)
}
