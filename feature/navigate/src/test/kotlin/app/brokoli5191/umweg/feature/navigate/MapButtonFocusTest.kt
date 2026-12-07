package app.brokoli5191.umweg.feature.navigate

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Keyboard focus on the round map buttons draws a whole, round ink ring outside the button, in
 * every look, and changes nothing inside it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class MapButtonFocusTest {
    @get:Rule
    val compose = createComposeRule()

    private val actions = object : NavigateActions {
        override fun onEnd() = Unit
        override fun onShowOthersChange(show: Boolean) = Unit
        override fun onFollowChange(follow: Boolean) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    @Test
    fun focusDrawsARoundInkRingInEveryLook() {
        var palette by mutableStateOf(Palette.Light)
        lateinit var inputMode: InputModeManager
        val turn = Maneuver(ManeuverKind.Left, "Turn left.", 100.0, 80.0, pathIndex = 1)
        val state = NavigateUiState(
            route = listOf(TestWalk.start, TestWalk.end),
            destination = TestWalk.end,
            position = Fix(TestWalk.start, bearing = 0f, accuracyMeters = 5f),
            next = UpcomingManeuver(index = 1, maneuver = turn, distanceMeters = 120.0),
            remainingMeters = 3_080.0,
            remainingSeconds = 41 * 60.0,
            arrivalMillis = 1_780_324_500_000L,
            extra = ExtraTime.Left(372.0),
            following = false,
        )
        compose.setContent {
            inputMode = LocalInputModeManager.current
            CompositionLocalProvider(LocalInspectionMode provides true) {
                UmwegTheme(palette) { Box(Modifier.size(411.dp, 891.dp)) { NavigateScreen(state, actions) } }
            }
        }
        compose.waitForIdle()
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        for (look in Palette.entries) {
            palette = look
            compose.waitForIdle()
            for (name in listOf("Other places", "Back to your location")) {
                val delta = compose.focusDelta({ compose.onNode(hasContentDescription(name)) }, { compose.onNode(hasContentDescription("End walk")) }, look.colors.ink, look.colors.paper, margin = 24, round = true)
                val b = compose.onNode(hasContentDescription(name)).fetchSemanticsNode().boundsInRoot
                // A ring round the circle, not four arcs of it: the whole circumference, in dp.
                assertInkRing("$look '$name'", delta, (Math.PI * b.width / 2f).toFloat(), 2f)
            }
        }
    }
}
