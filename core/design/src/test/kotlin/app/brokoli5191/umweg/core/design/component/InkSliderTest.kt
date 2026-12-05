package app.brokoli5191.umweg.core.design.component

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What a screen reader finds on the slider. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class InkSliderTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theEndLabelsAreNoFocusStopsOfTheirOwn() {
        compose.setContent {
            UmwegTheme {
                InkSlider(
                    stops = listOf(0f, 0.5f, 1f),
                    selectedStop = 1,
                    onSelectedStopChange = {},
                    contentDescription = "Detour",
                    startLabel = "direct",
                    endLabel = "long way",
                    stopLabel = { "+$it" },
                )
            }
        }
        // What a screen reader walks is the merged tree: the labels are no nodes of it.
        compose.onAllNodesWithText("direct").assertCountEquals(0)
        compose.onAllNodesWithText("long way").assertCountEquals(0)
        // The slider itself is still there, with its value.
        val slider = compose.onNodeWithContentDescription("Detour").fetchSemanticsNode()
        assertEquals("+1", slider.config[SemanticsProperties.StateDescription])
    }
}
