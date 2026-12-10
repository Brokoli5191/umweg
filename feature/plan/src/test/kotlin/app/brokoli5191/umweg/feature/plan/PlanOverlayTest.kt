package app.brokoli5191.umweg.feature.plan

import app.brokoli5191.umweg.core.design.map.MapStop
import app.brokoli5191.umweg.core.design.stop.glyph
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the plan's map is given to draw (flow A in docs/SPEC.md), around a walk planned again. */
class PlanOverlayTest {
    private val direct = listOf(Here, There)
    private val detour = listOf(Here, LatLon(48.205, 16.375), There)
    private val statue = poi("osm:statue", Category.Art, LatLon(48.205, 16.375))
    private val stone = poi("osm:stone", Category.Historic, LatLon(48.2025, 16.3725), name = null).copy(group = "stolperstein|gasse|1")
    private val planned = PlanUiState(
        destination = place("Fairground"),
        route = RouteState.Ready(route(detour), baselineSeconds = 500.0),
        baseline = direct,
        routeRevision = 4,
        routeToken = 7L,
        stops = listOf(statue),
        stones = listOf(stone),
    )

    private fun overlay(state: PlanUiState) = planOverlay(state) { "label ${it.id}" }

    @Test
    fun aWalkComesWithItsRevisionItsStopsAndTheStonesOnIt() {
        val overlay = overlay(planned)
        assertEquals(detour, overlay.route)
        assertEquals(4, overlay.routeRevision)
        assertEquals(7L, overlay.routeToken)
        assertEquals(direct, overlay.baseline)
        assertEquals(There, overlay.destination)
        // The stones are drawn like the stops, and tapped like them (by id): they pop in as the pen reaches them.
        assertEquals(
            listOf(
                MapStop("osm:statue", statue.position, Category.Art.glyph, "label osm:statue"),
                MapStop("osm:stone", stone.position, Category.Historic.glyph, "label osm:stone"),
            ),
            overlay.stops,
        )
    }

    @Test
    fun theSameWalkPlannedAgainIsANewRevision() {
        // Drawn in again: the map tells the routes that come apart by their revision, not by their path.
        val again = overlay(planned.copy(routeRevision = 5))
        assertEquals(overlay(planned).route, again.route)
        assertEquals(5, again.routeRevision)
    }

    @Test
    fun whileTheWalkIsPlannedAgainOnlyTheDirectWalkShows() {
        // As the view model has it then: the last walk for its numbers, no stops or stones, the direct walk.
        val overlay = overlay(planned.copy(replanning = true, stops = emptyList(), stones = emptyList()))
        assertTrue(overlay.route.isEmpty())
        assertTrue(overlay.stops.isEmpty())
        assertEquals(direct, overlay.baseline)
        assertEquals(There, overlay.destination)
        // Never stops without their route, whatever the state holds.
        assertTrue(overlay(planned.copy(replanning = true)).stops.isEmpty())
    }

    @Test
    fun aFailedPlanShowsTheDirectWalkWithoutARouteOrStops() {
        val overlay = overlay(planned.copy(route = RouteState.Failed(RouteFailure.Unavailable)))
        assertTrue(overlay.route.isEmpty())
        assertTrue(overlay.stops.isEmpty())
        assertEquals(direct, overlay.baseline)
    }
}
