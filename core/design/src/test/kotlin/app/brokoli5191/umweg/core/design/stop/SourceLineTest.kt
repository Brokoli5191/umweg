package app.brokoli5191.umweg.core.design.stop

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.component.LinkKind
import app.brokoli5191.umweg.core.design.component.linkClickLabel
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A link row says what it opens: "open in browser", or "open the license". */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SourceLineTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun clickLabel(text: String) =
        compose.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.OnClick].label

    @Test
    fun aSourceLineOpensAPageInTheBrowser() {
        compose.setContent { UmwegTheme { SourceLine(listOf("from Wikipedia"), "https://example.org/page") } }
        assertEquals("open in browser", clickLabel("from Wikipedia"))
        assertEquals(context.getString(R.string.link_open_page), clickLabel("from Wikipedia"))
    }

    @Test
    fun aLicenseLinkSaysItOpensTheLicense() {
        compose.setContent { UmwegTheme { androidx.compose.material3.Text(linkClickLabel(LinkKind.License)) } }
        compose.onNodeWithText("open the license").assertExists()
    }

    @Test
    @Config(qualifiers = "de")
    fun theGermanLabelsSayWhereTheyGo() {
        assertEquals("im Browser öffnen", context.getString(R.string.link_open_page))
        assertEquals("Lizenz öffnen", context.getString(R.string.link_open_license))
    }
}
