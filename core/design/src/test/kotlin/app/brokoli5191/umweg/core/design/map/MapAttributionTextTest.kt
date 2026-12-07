package app.brokoli5191.umweg.core.design.map

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import app.brokoli5191.umweg.core.design.font.HandFont
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The basemap's credits are written over the map, and the map is not the hand font's place
 * (docs/SPEC.md, section 2, "Typography"): they are in the system sans, while the app's text
 * around them is in the hand font.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MapAttributionTextTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theCreditsOverTheMapAreInTheSystemSans() {
        var appText: FontFamily? = null
        compose.setContent {
            UmwegTheme {
                appText = MaterialTheme.typography.labelSmall.fontFamily
                MapAttribution("© OpenMapTiles © OpenStreetMap contributors")
            }
        }
        assertEquals("the app's small labels", HandFont.family, appText)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("OpenStreetMap", substring = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertEquals(FontFamily.Default, layouts.single().layoutInput.style.fontFamily)
    }
}
