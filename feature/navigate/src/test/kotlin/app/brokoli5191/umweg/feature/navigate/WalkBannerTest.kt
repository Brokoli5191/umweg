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
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The banner's instruction right to left: a short one takes one line, as left to right. Right to
 * left the instruction is set right to left (nothing sets its direction), and a final "." is
 * shaped apart from the words before it, without the hand font's kerning between it and their
 * last letter. Laid out only as wide as it measured, with that kerning, "Turn left." broke as
 * "Turn" / ".left". What is drawn shows in the height of its node: GetTextLayoutResult lays the
 * text out again at the same width but in the text's own direction, left to right for English, as
 * it does not take the layout's, and says one line where two were drawn. A line that fills the
 * banner to within that kerning still wraps its last word right to left; this test leaves it.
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

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun rightToLeftOnAShortPhoneOnItsSideAShortInstructionTakesOneLine() = assertAsTallBothWays(800, 360, 1f)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun rightToLeftOnATypicalPhoneAtLargeTextAShortInstructionTakesOneLine() = assertAsTallBothWays(411, 891, 2f)
}
