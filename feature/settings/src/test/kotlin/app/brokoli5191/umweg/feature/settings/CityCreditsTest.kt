package app.brokoli5191.umweg.feature.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.design.R as DesignR
import app.brokoli5191.umweg.core.design.text.unbreakable
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A city's credits say each notice once, with the source first and its license after it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CityCreditsTest {
    @get:Rule
    val compose = createComposeRule()

    private fun pack(attribution: String) = CityPacks.parsePack(
        """
        {
          "id": "brightwater",
          "names": { "en": "Brightwater" },
          "languages": ["en"],
          "area": { "type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 1], [0, 0]]] },
          "timezone": "UTC",
          "sources": [
            {
              "id": "trees", "type": "geojson-url", "url": "", "license": "CC BY 4.0",
              "names": { "en": "Brightwater street trees" },
              "notice": "Data: Brightwater open data",
              "fields": { "category": { "value": "tree" } }
            }
          ],
          "attribution": [$attribution]
        }
        """.trimIndent(),
    )

    @Test
    fun aNoticeTheAttributionRepeatsIsLeftOut() {
        val pack = pack("""{ "text": "Data: Brightwater open data", "license": "CC BY 4.0" }""")
        assertNull(pack.sources.single().shownNotice(pack))
        compose.setContent { UmwegTheme { CityCredits(pack) } }
        compose.onAllNodesWithText("CC BY 4.0".unbreakable()).assertCountEquals(2)
        compose.onAllNodesWithText("Data: Brightwater open data", substring = true).assertCountEquals(1)
    }

    @Test
    fun aNoticeOfItsOwnComesBeforeTheLicense() {
        val pack: CityPack = pack("""{ "text": "Contains public sector information", "license": "OGL" }""")
        assertEquals("Data: Brightwater open data", pack.sources.single().shownNotice(pack))
        compose.setContent { UmwegTheme { CityCredits(pack) } }
        compose.onNodeWithText("Data: Brightwater open data" + ApplicationProvider.getApplicationContext<android.content.Context>().getString(DesignR.string.parts_separator) + "CC BY 4.0".unbreakable()).assertExists()
    }

    @Test
    fun aLicenseNameIsOneUnitOfNoBreakSpacesAndHyphens() {
        val pack = pack("""{ "text": "Street trees", "license": "CC BY-SA 4.0" }""")
        compose.setContent { UmwegTheme { CityCredits(pack) } }
        // Neither a space nor a hyphen is left to end a line at.
        compose.onNodeWithText("CC\u00A0BY\u2011SA\u00A04.0").assertExists()
        compose.onNodeWithText("CC BY-SA 4.0", substring = true).assertDoesNotExist()
    }
}
