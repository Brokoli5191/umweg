package app.brokoli5191.umweg.feature.settings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A city's name and its data sets' names in a script the hand font lacks are set at the fallback
 * font's own size (Material's), not at the hand font's larger one: a span over them. The city is
 * made up.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class OtherScriptCreditsTest {
    @get:Rule
    val compose = createComposeRule()

    /** The size spans of [text], as it is laid out. */
    private fun spans(text: String): List<AnnotatedString.Range<SpanStyle>> {
        val node = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        return layouts.single().layoutInput.text.spanStyles
    }

    @Test
    fun aCitysNameAndItsDataSetsInAnotherScriptAreSetAtTheFallbacksSize() {
        // "Kelmarini" and "Trees of Kelmarini".
        val pack = CityPacks.parsePack(
            """
            {
              "id": "kelmarini",
              "names": { "en": "Κελμαρίνη" },
              "languages": ["en"],
              "area": { "type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 1], [0, 0]]] },
              "timezone": "UTC",
              "sources": [
                {
                  "id": "trees", "type": "geojson-url", "url": "", "license": "CC BY 4.0",
                  "names": { "en": "Δέντρα της Κελμαρίνης" },
                  "fields": { "category": { "value": "tree" } }
                }
              ],
              "attribution": []
            }
            """.trimIndent(),
        )
        compose.setContent { UmwegTheme { CityCredits(pack) } }
        compose.waitForIdle()
        // Material's sizes for the title (titleMedium) and the source's name (bodyLarge).
        val smaller = SpanStyle(fontSize = 16.sp)
        // The title is lowercase.
        assertEquals(listOf(AnnotatedString.Range(smaller, 0, 9)), spans("κελμαρίνη"))
        assertEquals(listOf(AnnotatedString.Range(smaller, 0, 21)), spans("Δέντρα της Κελμαρίνης"))
    }
}
