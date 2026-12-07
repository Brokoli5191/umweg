package app.brokoli5191.umweg.feature.settings

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.design.component.LinkKind
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Link rows say where they go, lists use the UI's language, and a license name breaks only where it may. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class AccessibleLinksTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun clickLabel(text: String) =
        compose.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.OnClick].label

    @Test
    fun aRowAtASiteOpensInTheBrowser() {
        compose.setContent { UmwegTheme { CreditLine(Credit("Photon", listOf("Search"), "https://photon.example")) } }
        assertEquals("open in browser", clickLabel("Photon"))
    }

    @Test
    fun aRowAtALicenseOpensTheLicense() {
        compose.setContent { UmwegTheme { CreditLine(Credit("Glyphs", listOf("Drawn by hand"), "https://license.example", LinkKind.License)) } }
        assertEquals("open the license", clickLabel("Glyphs"))
    }

    @Test
    fun theWikipediaArtworkAndFontRowsOpenTheirLicense() {
        compose.setContent {
            UmwegTheme {
                AttributionScreen(SettingsUiState(repoUrl = "https://code.example"), onLicenses = {}, onBack = {})
            }
        }
        assertEquals("open the license", clickLabel(context.getString(R.string.credits_artwork)))
        assertEquals("open the license", clickLabel("Umweg Hand"))
        assertEquals("open in browser", clickLabel(context.getString(R.string.credits_code)))
        assertEquals("open in browser", clickLabel("Photon"))
        assertEquals("open the license", clickLabel(context.getString(app.brokoli5191.umweg.core.design.R.string.source_wikipedia)))
    }

    @Test
    fun theFontLicenseNeverBreaksInsideAWordAtTheLargestFont() {
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    AttributionScreen(SettingsUiState(), onLicenses = {}, onBack = {})
                }
            }
        }
        // The part of the line that holds the license: the one with a layout.
        val node = compose.onNode(hasText("Font License", substring = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        val layout = layouts.single()
        val text = layout.layoutInput.text.text
        assertTrue("the license is on more than one line: ${layout.lineCount}", layout.lineCount > 1)
        for (line in 0 until layout.lineCount - 1) {
            val last = text[layout.getLineEnd(line, visibleEnd = false) - 1]
            assertTrue("line $line of \"$text\" ends in '$last', inside a word", last == ' ' || last == '\n' || last == '-')
        }
    }

    @Test
    @Config(qualifiers = "tr")
    fun cityNamesAreJoinedInTheUiLanguageOnATurkishPhone() {
        val packs = listOf("Wien", "Graz").map { name ->
            CityPacks.parsePack(
                """
                {
                  "id": "${name.lowercase()}", "names": { "en": "$name" }, "languages": ["en"],
                  "area": { "type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 1], [0, 0]]] },
                  "timezone": "UTC", "sources": [], "attribution": []
                }
                """.trimIndent(),
            )
        }
        var shown = ""
        compose.setContent { UmwegTheme { shown = cityNames(packs) } }
        assertEquals("Wien and Graz", shown)
    }

    @Test
    fun theSemanticsTextOfTheLicenseRowIsTheNodeText() {
        // Guards the test above: the row's text holds the credit's detail whole.
        compose.setContent { UmwegTheme { AttributionScreen(SettingsUiState(), onLicenses = {}, onBack = {}) } }
        val node = compose.onNode(hasText("Font License", substring = true)).fetchSemanticsNode()
        assertTrue(node.config[SemanticsProperties.Text].any { it.text.replace("\u00A0", " ").contains("SIL Open Font License 1.1") })
    }
}
