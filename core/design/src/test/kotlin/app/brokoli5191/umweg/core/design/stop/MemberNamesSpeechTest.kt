package app.brokoli5191.umweg.core.design.stop

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Member
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The zero-width space after a hyphen is for line breaking: a screen reader gets the names as they are. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en")
class MemberNamesSpeechTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theNamesOfABundleAreSpokenWithoutTheZeroWidthSpace() {
        val bundle = Poi(
            "b", Category.Historic, LatLon(48.0, 16.0), Attribution(SourceKind.OpenStreetMap),
            members = listOf(Member("1", "Anna Roth-Weber"), Member("2", "Karl Nussbaum-Weitzenegger")),
        )
        compose.setContent { UmwegTheme { StopDetails(bundle) } }
        val spoken = compose.onAllNodes(SemanticsMatcher("the names") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains("Roth-") } == true
        }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }.map { it.text }
        assertEquals(1, spoken.size)
        assertTrue(spoken.single(), spoken.single().contains("Anna Roth-Weber"))
        assertFalse("U+200B in $spoken", spoken.single().contains('\u200B'))
    }
}
