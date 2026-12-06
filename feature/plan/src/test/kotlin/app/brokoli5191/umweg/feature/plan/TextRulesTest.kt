package app.brokoli5191.umweg.feature.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.design.stop.StopSheet
import app.brokoli5191.umweg.core.design.stop.displayLabel
import app.brokoli5191.umweg.core.design.text.HandTitle
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text as PoiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Where words break (hyphens only where needed), and the stop sheet's handle, text and category. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class TextRulesTest {
    @get:Rule
    val compose = createComposeRule()

    private fun layoutOf(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and androidx.compose.ui.test.hasText(tag, substring = true), useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single()
    }

    /** Whether a line of the layout ends between two letters. */
    private fun TextLayoutResult.breaksInsideWord(text: String) = (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        end in 1 until text.length && text[end - 1].isLetter() && text[end].isLetter()
    }

    private fun scaled(scale: Float, content: @Composable () -> Unit) {
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(LocalDensity.current.density, fontScale = scale)) {
                    content()
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun aTitleThatFitsIsNeverHyphenated() {
        scaled(1f) { HandTitle("Dreifaltigkeitssäule") }
        val layout = layoutOf("dreifaltigkeitssäule")
        assertEquals(1, layout.lineCount)
        assertEquals(Hyphens.None, layout.layoutInput.style.hyphens)
    }

    @Test
    fun aTitleWithWordsToBreakAtSpacesIsNotHyphenated() {
        val title = "wie viel umweg darf es denn sein heute"
        scaled(2f) { Box(Modifier.width(200.dp)) { HandTitle(title) } }
        val layout = layoutOf("wie viel")
        assertTrue(layout.lineCount > 1)
        assertFalse(layout.breaksInsideWord(title))
        assertEquals(Hyphens.None, layout.layoutInput.style.hyphens)
    }

    @Test
    fun aTitleWithAWordWiderThanTheLineBreaksItAtAHyphen() {
        val word = "Donaudampfschifffahrtsgesellschaft"
        scaled(2f) { HandTitle("$word kapitaen") }
        val layout = layoutOf("donaudampf")
        assertTrue(layout.lineCount > 1)
        assertEquals(Hyphens.Auto, layout.layoutInput.style.hyphens)
    }

    @Test
    fun aLimitedTitleFillsItsLinesBeforeItIsCut() {
        val title = "Bürgermeister Schönfelder Gedächtnisplatz am Alten Schlachthof"
        scaled(1f) {
            Box(Modifier.width(220.dp)) {
                HandTitle(title, maxLines = 2, style = MaterialTheme.typography.titleMedium)
                // The title as it was set before: balanced, with hyphens.
                Text(title.lowercase(), maxLines = 2, style = MaterialTheme.typography.titleMedium.copy(hyphens = Hyphens.Auto), modifier = Modifier.width(220.dp))
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onAllNodesWithText(title.lowercase()).fetchSemanticsNodes().forEach { it.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) }
        val (mine, old) = layouts
        assertTrue("${mine.getLineEnd(1, visibleEnd = true)} vs ${old.getLineEnd(1, visibleEnd = true)}", mine.getLineEnd(1, visibleEnd = true) >= old.getLineEnd(1, visibleEnd = true))
        assertEquals(2, mine.lineCount)
    }

    // The summary.

    @Test
    @Config(qualifiers = "de-w411dp-h891dp")
    fun theGermanSummaryBreaksAtSpacesNotInsideUmweg() {
        val route = app.brokoli5191.umweg.core.wander.route.Route(listOf(LatLon(48.2, 16.37), LatLon(48.21, 16.38)), 3_412.0, 2_478.5, emptyList())
        val state = PlanUiState(route = RouteState.Ready(route, baselineSeconds = 1_000.0))
        scaled(1f) { PlanPanel(state, NoActions, onStart = {}) }
        val layout = layoutOf("Umweg")
        assertEquals(Hyphens.None, layout.layoutInput.style.hyphens)
        assertFalse(layout.breaksInsideWord(layout.layoutInput.text.text))
    }

    // The stop sheet.

    private fun poi(text: PoiText? = null, category: Category = Category.Notable) =
        Poi("osm:node/1", category, LatLon(48.2, 16.37), Attribution(SourceKind.OpenStreetMap), name = "Stephansdom", text = text)

    @Test
    fun theSheetsHandleDismissesWithAClickAndHasADismissAction() {
        var dismissed = 0
        scaled(1f) { StopSheet(poi(), onDismiss = { dismissed++ }) }
        val handle = compose.onNode(hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
        handle.assertExists()
        handle.performClick()
        compose.waitUntil(5_000) { dismissed > 0 }
        assertEquals(1, dismissed)
    }

    @Test
    fun theDescriptionCarriesItsLanguageForTheScreenReaderAndTheHyphenation() {
        scaled(1f) { StopSheet(poi(PoiText("Ein sehr langer Absatz über den Dom.", language = "de")), onDismiss = {}) }
        val node = compose.onNode(androidx.compose.ui.test.hasText("Ein sehr langer", substring = true)).fetchSemanticsNode()
        val text = node.config[SemanticsProperties.Text].single()
        assertTrue(text.spanStyles.any { it.item.localeList?.localeList?.firstOrNull()?.language == "de" })
        assertEquals("de", layoutOf("Ein sehr").layoutInput.style.localeList?.firstOrNull()?.language)
    }

    @Test
    fun theCategoryOnTheSheetStartsWithACapital() {
        scaled(1f) { Text(Category.Historic.displayLabel()) }
        compose.onNode(androidx.compose.ui.test.hasText("History")).assertExists()
    }

    @Test
    @Config(qualifiers = "de-w360dp-h640dp")
    fun theGermanCategoryKeepsItsCapitalAndGainsOneWhereItHadNone() {
        scaled(1f) { Text(Category.Notable.displayLabel()) }
        assertNotNull(compose.onNode(androidx.compose.ui.test.hasText("Einen Blick wert")).fetchSemanticsNode())
    }
}

private object NoActions : PlanActions {
    override fun onQueryChange(field: PlanField, text: String) = Unit
    override fun onEditingChange(field: PlanField?) = Unit
    override fun onPlacePicked(place: app.brokoli5191.umweg.core.data.geocode.Place) = Unit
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
