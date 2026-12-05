package app.brokoli5191.umweg.feature.plan

import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The suggestions of the plan screen on a small phone, with the keyboard open. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class PlanKeyboardTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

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
        override fun onMapMoved(center: app.brokoli5191.umweg.core.wander.geo.LatLon, zoom: Double) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    private fun suggestionsBottom(keyboardDp: Int): Float {
        val state = PlanUiState(
            editing = PlanField.Destination,
            destinationQuery = "Pl",
            suggestions = List(12) { Place("test:$it", "Place number $it", listOf("Somewhere $it"), There) },
        )
        compose.runOnUiThread { compose.activity.enableEdgeToEdge() }
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    PlanScreen(state, Actions(), onStart = {}, onSettings = {})
                }
            }
        }
        // The keyboard's inset, as the system dispatches it once the window is there.
        val density = compose.activity.resources.displayMetrics.density
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, (keyboardDp * density).toInt()))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboardDp > 0)
            .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets) }
        compose.waitForIdle()
        return compose.onNodeWithTag(SuggestionsTag).getBoundsInRoot().bottom.value
    }

    @Test
    fun theSuggestionsEndAboveTheOpenKeyboard() {
        val bottom = suggestionsBottom(keyboardDp = 300)
        assertTrue("the suggestions end at $bottom dp, the keyboard starts at 340 dp", bottom <= 340f)
    }

    @Test
    fun withoutAKeyboardTheSuggestionsStillClearTheAttribution() {
        val bottom = suggestionsBottom(keyboardDp = 0)
        assertTrue("the suggestions end at $bottom dp", bottom <= 640f - 64f)
        // And they use the room: they are not squeezed as for a keyboard.
        assertTrue("the suggestions end at $bottom dp", bottom > 400f)
    }

    @Test
    fun aSmallKeyboardInsetKeepsTheClosedReserveAndAFullOneTakesTheKeyboards() {
        val closed = 64.dp
        assertEquals(closed, suggestionsBottomReserve(keyboard = 0.dp, closed = closed))
        assertEquals(closed, suggestionsBottomReserve(keyboard = 20.dp, closed = closed))
        assertEquals(300.dp, suggestionsBottomReserve(keyboard = 300.dp, closed = closed))
    }
}
