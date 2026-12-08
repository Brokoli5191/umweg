package app.brokoli5191.umweg.core.design.stop

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The text a screen reader is given for an inscription is the flowed text: the sheet's text node
 * holds the text the sheet draws, not the plaque's rows, and an extract is as it is. A place that
 * came from the cache, with the rows as the tags had them, is the same. (How TalkBack speaks a
 * line break was not observed; this test checks the text it is given.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en")
class InscriptionSpeechTest {
    @get:Rule
    val compose = createComposeRule()

    private fun spoken(text: Text): List<String> {
        val place = Poi("p", Category.Historic, LatLon(48.0, 16.0), Attribution(SourceKind.OpenStreetMap), name = "Tafel", text = text)
        compose.setContent { UmwegTheme { StopDetails(place) } }
        return compose.onAllNodes(SemanticsMatcher("the text") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains("Hier stand") } == true
        }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }.map { it.text }
    }

    @Test
    fun anInscriptionIsReadAsOneFlowingSentence() {
        val rows = "Hier stand eine um 1900 nach Plänen des \nArchitekten Jakob Gartner \nerbaute Synagoge, \nzerstört am 10.November 1938."
        assertEquals(
            listOf("Hier stand eine um 1900 nach Plänen des Architekten Jakob Gartner erbaute Synagoge, zerstört am 10.November 1938."),
            spoken(Text(rows, "de", inscription = true)),
        )
    }

    @Test
    fun anExtractIsReadAsItIs() {
        val extract = "Hier stand eine Synagoge.\nZweiter Absatz"
        assertEquals(listOf(extract), spoken(Text(extract, "de")))
    }
}
