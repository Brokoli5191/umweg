package app.brokoli5191.umweg.feature.navigate

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.format.Formats
import app.brokoli5191.umweg.core.design.format.UnitSystem
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The walk banner's instruction with a street in a script the hand font lacks sets the street at
 * the fallback font's own size (Material's), not at the hand font's larger one: a span over it.
 * So do the distance to the turn, the time left and the extra time, which are written for the
 * phone's locale: on a phone in Arabic or Russian, with the app in English, in Arabic-Indic digits
 * or with a Cyrillic unit. The street is made up.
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

    /** A walk 120 m before a left turn, 41 minutes and 3,080 m from its end, with 6 minutes of detours ahead. */
    private fun walk(instruction: String = "Turn left.") = NavigateUiState(
        route = listOf(TestWalk.start, TestWalk.end),
        destination = TestWalk.end,
        position = Fix(TestWalk.start, bearing = 0f, accuracyMeters = 5f),
        next = UpcomingManeuver(index = 1, maneuver = Maneuver(ManeuverKind.Left, instruction, 100.0, 80.0, pathIndex = 1), distanceMeters = 120.0),
        remainingMeters = 3_080.0,
        remainingSeconds = 41 * 60.0,
        arrivalMillis = 1_780_324_500_000L,
        extra = ExtraTime.Left(372.0),
    )

    private fun show(state: NavigateUiState) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                UmwegTheme { NavigateScreen(state, actions) }
            }
        }
        compose.waitForIdle()
    }

    /** The spans of the text of the node [matcher] finds, as it is laid out. */
    private fun spans(matcher: SemanticsMatcher): List<AnnotatedString.Range<SpanStyle>> {
        val node = compose.onNode(matcher, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        return layouts.single().layoutInput.text.spanStyles
    }

    @Test
    fun aStreetInAnotherScriptIsSetAtTheFallbacksSize() {
        // "Onto Kelmarinis Street": the instruction as a router writes it, the street in Greek.
        val instruction = "Turn left onto Οδός Κελμαρίνης."
        show(walk(instruction))
        // The street and the full stop after it, which Roboto draws on after a Greek letter.
        val street = instruction.indexOf("Οδός")
        assertEquals(
            listOf(AnnotatedString.Range(SpanStyle(fontSize = 16.sp), street, instruction.length)),
            spans(hasText(instruction) and hasAnyAncestor(hasTestTag(BannerTag))),
        )
    }

    @Test
    @Config(qualifiers = "ar-w411dp-h891dp")
    fun inArabicTheDistanceToTheTurnIsSetAtMaterialsSize() {
        show(walk())
        val distance = Formats.distance(120.0, Locale.forLanguageTag("ar"), UnitSystem.Metric)
        // All of it: digits and a unit the hand font lacks, and the no-break space between them.
        assertEquals(
            "$distance, Material's size for the distance (headlineSmall)",
            listOf(AnnotatedString.Range(SpanStyle(fontSize = 24.sp), 0, distance.length)),
            spans(hasText(distance) and hasAnyAncestor(hasTestTag(BannerTag))),
        )
    }

    @Test
    @Config(qualifiers = "ar-w411dp-h891dp")
    fun inArabicTheExtraTimeIsSetAtMaterialsSize() {
        show(walk())
        // The app's "+%1${'$'}s" around the time written for the phone's locale.
        val extra = RuntimeEnvironment.getApplication().getString(R.string.nav_extra, Formats.duration(372.0, Locale.forLanguageTag("ar")))
        assertEquals(
            "$extra, Material's size for the extra time (bodyLarge)",
            listOf(AnnotatedString.Range(SpanStyle(fontSize = 16.sp), 0, extra.length)),
            spans(hasText(extra)),
        )
    }

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp")
    fun inRussianTheTimeLeftIsSetAtMaterialsSize() {
        show(walk())
        val timeLeft = Formats.duration(41 * 60.0, Locale.forLanguageTag("ru"))
        // All of it: the Cyrillic unit, and the hand font's digits and no-break space before it.
        assertEquals(
            "$timeLeft, Material's size for the time left (titleLarge)",
            listOf(AnnotatedString.Range(SpanStyle(fontSize = 22.sp), 0, timeLeft.length)),
            spans(hasText(timeLeft)),
        )
    }
}
