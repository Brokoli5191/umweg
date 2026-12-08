package app.brokoli5191.umweg.feature.navigate

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.em
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The walk banner's instruction with a street in a script the hand font lacks sets the street at
 * the fallback font's own size (Material's), not at the hand font's larger one: a span over it.
 * The street is made up.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp")
class OtherScriptBannerTest {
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
    fun aStreetInAnotherScriptIsSetAtTheFallbacksSize() {
        // "Onto Kelmarinis Street": the instruction as a router writes it, the street in Greek.
        val instruction = "Turn left onto Οδός Κελμαρίνης."
        val state = NavigateUiState(
            route = listOf(TestWalk.start, TestWalk.end),
            destination = TestWalk.end,
            position = Fix(TestWalk.start, bearing = 0f, accuracyMeters = 5f),
            next = UpcomingManeuver(index = 1, maneuver = Maneuver(ManeuverKind.Left, instruction, 100.0, 80.0, pathIndex = 1), distanceMeters = 120.0),
            remainingMeters = 3_080.0,
            remainingSeconds = 41 * 60.0,
            arrivalMillis = 1_780_324_500_000L,
            extra = ExtraTime.Left(372.0),
        )
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                UmwegTheme { NavigateScreen(state, actions) }
            }
        }
        compose.waitForIdle()
        val node = compose.onNode(hasText(instruction) and hasAnyAncestor(hasTestTag(BannerTag)), useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        // The street and the full stop after it, which Roboto draws on after a Greek letter.
        val street = instruction.indexOf("Οδός")
        assertEquals(
            listOf(AnnotatedString.Range(SpanStyle(fontSize = (1f / HandFont.SIZE_SCALE).em), street, instruction.length)),
            layouts.single().layoutInput.text.spanStyles,
        )
    }
}
