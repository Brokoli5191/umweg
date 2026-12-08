package app.brokoli5191.umweg.feature.plan

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The suggestions in the column at the side of a phone on its side (891 x 411 dp), under a 24 dp
 * status bar and over a 16 dp gesture bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w891dp-h411dp-land")
class SidewaysSuggestionsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val density get() = context.resources.displayMetrics.density

    private class Actions : PlanActions {
        override fun onQueryChange(field: PlanField, text: String) = Unit
        override fun onEditingChange(field: PlanField?) = Unit
        override fun onPlacePicked(place: Place) = Unit
        override fun onSubmit(field: PlanField) = Unit
        override fun onShowStartField() = Unit
        override fun onClearField(field: PlanField) = Unit
        override fun onNewPlan() = Unit
        override fun onDetourChange(stop: Int) = Unit
        override fun onRetry() = Unit
        override fun onMapMoved(center: LatLon, zoom: Double) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    private fun places(count: Int) = List(count) { Place("test:$it", "Place number $it", listOf("Somewhere $it"), There) }

    private val typing = PlanUiState(editing = PlanField.Destination, destinationQuery = "Pl")

    /** The bars, as a phone reports them. */
    private fun insets(): WindowInsetsCompat {
        fun px(dp: Int) = (dp * density).roundToInt()
        return WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(StatusBar), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, px(GestureBar)))
            .build()
    }

    private fun show(state: PlanUiState, fontScale: Float = 1f) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.WindowInsets(insets()) then DeviceConfigurationOverride.FontScale(fontScale),
                ) {
                    UmwegTheme { PlanScreen(state, Actions(), onStart = {}, onSettings = {}) }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The part of the column that scrolls: the header and the suggestions, not the list in their card. */
    private val column: SemanticsNodeInteraction
        get() = compose.onNode(
            hasAnyAncestor(hasTestTag(PlanColumnTag)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and
                !hasAnyAncestor(hasTestTag(SuggestionsTag)),
        )

    private fun canScroll(): Dp = (column.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].maxValue() / density).dp

    /** Within a pixel. */
    private fun assertAt(message: String, expected: Dp, actual: Dp) = assertEquals(message, expected.value, actual.value, 1 / density)

    @Test
    fun underAStatusBarTheColumnDoesNotScrollWhileTheSuggestionsShow() {
        show(typing.copy(suggestions = places(12)))
        assertAt("how far the column scrolls", 0.dp, canScroll())
        // And the suggestions take the room there is, down to the gesture bar.
        assertAt("the suggestions' end", (Window - GestureBar).dp, compose.onNodeWithTag(SuggestionsTag).getUnclippedBoundsInRoot().bottom)
    }

    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land")
    fun underAStatusBarTheColumnDoesNotScrollWhileTheSuggestionsShowAtFontScale2() {
        show(typing.copy(suggestions = places(12)), fontScale = 2f)
        assertAt("how far the column scrolls", 0.dp, canScroll())
    }

    private companion object {
        const val Window = 411
        const val StatusBar = 24
        const val GestureBar = 16
    }
}
