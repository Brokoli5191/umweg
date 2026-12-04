package app.brokoli5191.umweg.core.city

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CityPacksTest {
    /** Two made-up towns side by side: west from 0° to 1°, east from 1° to 2° of longitude. */
    private fun town(id: String, west: Int, trees: Boolean) = CityPacks.parsePack(
        """
        {
          "id": "$id",
          "names": {"en": "$id"},
          "languages": ["en"],
          "area": {"type": "Polygon", "coordinates": [[[$west, 0], [${west + 1}, 0], [${west + 1}, 1], [$west, 1], [$west, 0]]]},
          "timezone": "Etc/UTC",
          "sources": [{
            "id": "data", "type": "geojson-url", "names": {"en": "Data"}, "url": "https://example.org/$id.geojson",
            "license": "CC0", "fields": {"category": ${if (trees) """{"value": "tree"}""" else """{"field": "kind", "map": {"statue": "art"}}"""}}
          }]
        }
        """,
    )

    private val packs = CityPacks(listOf(town("westtown", west = 0, trees = true), town("easttown", west = 1, trees = false)))

    @Test
    fun theTownYouAreInIsActive() {
        assertEquals(listOf("westtown"), packs.active(position = LatLon(0.5, 0.5)).map { it.id })
        assertEquals(listOf("easttown"), packs.active(position = LatLon(0.5, 1.5)).map { it.id })
        assertEquals(emptyList<String>(), packs.active(position = LatLon(5.0, 5.0)).map { it.id })
    }

    @Test
    fun aWalkAcrossTheBorderUsesBothTowns() {
        val route = BoundingBox(south = 0.4, west = 0.9, north = 0.6, east = 1.1)
        assertEquals(listOf("westtown", "easttown"), packs.active(box = route).map { it.id })
    }

    @Test
    fun packsKnowWhetherTheyBringTrees() {
        assertTrue(packs.all[0].hasTrees)
        assertFalse(packs.all[1].hasTrees)
    }

    @Test
    fun namesFollowTheLanguageOrder() {
        val pack = CityPacks.parsePack(
            """
            {"id": "x", "names": {"de": "Ixstadt", "en": "Ix City"}, "languages": ["de"],
             "area": {"type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 0]]]}, "timezone": "Etc/UTC"}
            """,
        )
        assertEquals("Ix City", pack.name(listOf("en", "de")))
        assertEquals("Ixstadt", pack.name(listOf("fr")))
    }
}
