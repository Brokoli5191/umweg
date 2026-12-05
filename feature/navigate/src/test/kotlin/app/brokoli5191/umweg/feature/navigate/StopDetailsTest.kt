package app.brokoli5191.umweg.feature.navigate

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.brokoli5191.umweg.core.design.stop.StopDetails
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The stop sheet's content: the category is named once (the hand font title is lower case). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StopDetailsTest {
    @get:Rule
    val compose = createComposeRule()

    private fun poi(name: String?) =
        Poi("osm:node/1", Category.Fountain, TestWalk.start, Attribution(SourceKind.OpenStreetMap), name = name)

    @Test
    fun aPlaceWithoutANameShowsItsCategoryOnce() {
        compose.setContent { UmwegTheme { StopDetails(poi(name = null)) } }
        assertEquals(1, compose.onAllNodesWithText("fountain").fetchSemanticsNodes().size)
    }

    @Test
    fun aNamedPlaceShowsItsNameAndItsCategory() {
        compose.setContent { UmwegTheme { StopDetails(poi(name = "Tarnwick")) } }
        compose.onNodeWithText("tarnwick").assertExists()
        // The category line is running text, capitalised; the title is lowercase.
        assertEquals(1, compose.onAllNodesWithText("Fountain").fetchSemanticsNodes().size)
    }
}
