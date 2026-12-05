package app.brokoli5191.umweg.feature.settings

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.design.text.unbreakable
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The credit lines keep a license name, and "Overpass API", on one line. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CreditTextTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun aLicenseNameHasNoSpaceOrHyphenToBreakAt() {
        assertEquals("CC BY‑SA 4.0", "CC BY-SA 4.0".unbreakable())
        assertEquals("GPL‑3.0", "GPL-3.0".unbreakable())
    }

    @Test
    fun theWikipediaLineEndsInItsWholeLicenseName() {
        compose.setContent { UmwegTheme { CreditLine(WikimediaCredits.first().resolve()) } }
        compose.onNodeWithText("Texts about places. CC BY‑SA 4.0").assertExists()
    }

    @Test
    fun theLicenseNamesInTheResourcesAreNotLeftToBreak() {
        // The strings with a license in them take it as an argument; none keeps a plain one.
        for (id in listOf(R.string.credits_openstreetmap_detail, R.string.credits_wikipedia_detail, R.string.credits_wikidata_detail, R.string.credits_code_detail)) {
            val text = context.getString(id, "X")
            assertFalse(text, Regex("""CC[  ]BY|ODbL|CC0|GPL""").containsMatchIn(text))
        }
    }

    @Test
    fun overpassApiStaysTogether() {
        assertTrue(context.getString(R.string.credits_fossgis_detail).contains("Overpass API"))
    }

    @Test
    @Config(qualifiers = "de")
    fun overpassApiStaysTogetherInGerman() {
        assertTrue(context.getString(R.string.credits_fossgis_detail).contains("Overpass API"))
    }
}
