package app.brokoli5191.umweg.core.wander.poi

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StonesTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))
    private val route = listOf(frame.latLon(Vec(0.0, 0.0)), frame.latLon(Vec(500.0, 0.0)), frame.latLon(Vec(500.0, 400.0)))

    private fun poi(id: String, x: Double, y: Double, group: String? = null) =
        Poi(id, Category.Historic, frame.latLon(Vec(x, y)), Attribution(SourceKind.OpenStreetMap, "ODbL"), group = group)

    @Test
    fun onlyStonesAndTheirBundlesAreStones() {
        assertTrue(poi("a", 0.0, 0.0, STONE_GROUP).isStone)
        assertTrue(poi("b", 0.0, 0.0, "$STONE_GROUP|hauptstrasse|1").isStone)
        assertFalse(poi("c", 0.0, 0.0).isStone)
        assertFalse(poi("d", 0.0, 0.0, "other|x").isStone)
    }

    @Test
    fun stonesOffTheRouteAreLeftOutAndEverythingElseStays() {
        val onRoute = poi("on", 250.0, 9.0, "$STONE_GROUP|a|1")
        val atTheLimit = poi("limit", 300.0, STONE_ON_ROUTE_METERS - 1, STONE_GROUP)
        val off = poi("off", 250.0, 60.0, "$STONE_GROUP|b|2")
        val aroundTheCorner = poi("corner", 560.0, 200.0, STONE_GROUP)
        val synagogue = poi("synagogue", 250.0, 60.0)
        val all = listOf(off, onRoute, synagogue, atTheLimit, aroundTheCorner)
        assertEquals(setOf("on", "limit", "synagogue"), alongRoute(all, route).map { it.id }.toSet())
        assertEquals(listOf("synagogue", "on"), alongRoute(listOf(synagogue, off, onRoute), route).map { it.id })
    }
}
