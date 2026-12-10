package app.brokoli5191.umweg.feature.plan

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
import androidx.compose.ui.unit.sp
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A suggestion's name and address in a script the hand font lacks are set at the fallback font's
 * own size (Material's), not at the hand font's larger one: a span over the Greek. The place is
 * made up.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp")
class OtherScriptSuggestionsTest {
    @get:Rule
    val compose = createComposeRule()

    // Material's sizes for the name (bodyLarge) and the address (bodyMedium).
    private val body = SpanStyle(fontSize = 16.sp)
    private val address = SpanStyle(fontSize = 14.sp)

    /** The size spans of the suggestion text [text], as it is laid out. */
    private fun spans(text: String): List<AnnotatedString.Range<SpanStyle>> {
        val node = compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag(SuggestionsTag)), useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        return layouts.single().layoutInput.text.spanStyles
    }

    @Test
    fun aSuggestionsNameAndAddressInAnotherScriptAreSetAtTheFallbacksSize() {
        // "Kelmarini Square", "Valtou Street 12", "Kelmarini".
        val place = Place("made-up:1", "Πλατεία Κελμαρίνης", listOf("Οδός Βάλτου 12", "Κελμαρίνη"), LatLon(47.0, 9.0))
        val latin = Place("made-up:2", "Kelmarin Hof", listOf("Ufer 5"), LatLon(47.01, 9.0))
        val state = PlanUiState(destinationQuery = "Κελμ", editing = PlanField.Destination, suggestions = listOf(place, latin), suggestionsFor = "Κελμ")
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                UmwegTheme { PlanScreen(state, NoActions, onStart = {}, onSettings = {}) }
            }
        }
        compose.waitForIdle()
        assertEquals(listOf(AnnotatedString.Range(body, 0, place.name.length)), spans(place.name))
        val line = "Οδός Βάλτου 12, Κελμαρίνη"
        assertEquals(listOf(AnnotatedString.Range(address, 0, line.length)), spans(line))
        // The hand font's own letters: no span.
        assertEquals(emptyList<AnnotatedString.Range<SpanStyle>>(), spans(latin.name))
    }

    private object NoActions : PlanActions {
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
}
