package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))
    private fun at(x: Double, y: Double) = frame.latLon(Vec(x, y))

    private val start = at(0.0, 0.0)
    private val end = at(1000.0, 0.0)
    private val estimator = Estimator(start, end, baselineMeters = 1_250.0, circuity = 1.25)

    private fun point(id: String, x: Double, y: Double) =
        Candidate(Poi(id, Category.Art, at(x, y), Attribution(SourceKind.OpenStreetMap, "ODbL")))

    @Test
    fun insertionCostIsTheDetourTimesCircuityAndAStretchAtItsLength() {
        // 300 + 728 instead of 1000 m in a straight line.
        val point = estimator.cheapestInsertion(emptyList(), point("p", 300.0, 200.0))
        assertEquals(1.25 * (360.555 + 728.011 - 1000), point.added, 0.5)
        assertEquals(1_250.0 + point.added, estimator.total(point.into(emptyList())), 0.01)

        // A 200 m stretch beside the way, entered from the side nearer the start.
        val stretch = Candidate(
            Poi("s", Category.Tree, at(500.0, 20.0), Attribution(SourceKind.CityData, "CC BY 4.0")),
            ends = at(600.0, 20.0) to at(400.0, 20.0),
        )
        val insertion = estimator.cheapestInsertion(emptyList(), stretch)
        assertEquals(at(400.0, 20.0), insertion.visit.entry)
        assertEquals(1.25 * (400.5 + 400.5 - 1000) + 200, insertion.added, 0.5)
    }

    @Test
    fun theGreedyStopsAtTheBudgetAndAtEightStops() {
        val onTheWay = (1..12).map { point("p$it", it * 75.0, 5.0) }
        assertEquals(WanderPlanner.MAX_STOPS, select(onTheWay, estimator, 2_000.0, { 1.0 }, WanderPlanner.MAX_STOPS, WanderPlanner.MAX_WAYPOINTS).size)

        // The off-way place is worth more, but only the cheap one fits a tight budget.
        val cheap = point("cheap", 500.0, 50.0)
        val dear = point("dear", 300.0, 200.0)
        val picked = select(listOf(dear, cheap), estimator, 1_300.0, { if (it.id == "dear") 5.0 else 1.0 }, 8, 8)
        assertEquals(listOf(cheap), picked.map { it.candidate })
    }

    @Test
    fun aStretchTakesTwoOfTheWaypoints() {
        val points = (1..6).map { point("p$it", it * 120.0, 5.0) }
        val stretches = (1..4).map { i ->
            Candidate(
                Poi("s$i", Category.Tree, at(i * 200.0, 10.0), Attribution(SourceKind.CityData, "CC BY 4.0")),
                ends = at(i * 200.0 - 25, 10.0) to at(i * 200.0 + 25, 10.0),
            )
        }
        val picked = select(points + stretches, estimator, 5_000.0, { 1.0 }, WanderPlanner.MAX_STOPS, WanderPlanner.MAX_WAYPOINTS)
        assertEquals(WanderPlanner.MAX_WAYPOINTS, picked.sumOf { it.candidate.waypoints })
        assertEquals(7, picked.size)
    }

    @Test
    fun stopsFollowTheWayAndTwoOptUncrossesTheZigZag() {
        val p = point("p", 400.0, 300.0)
        val q = point("q", 450.0, -300.0)
        val r = point("r", 500.0, 300.0)
        val zigZag = listOf(Visit(r), Visit(p), Visit(q))
        val ordered = order(zigZag, start, end, estimator)
        assertEquals(listOf("q", "p", "r"), ordered.map { it.candidate.poi.id })
        val byAxis = listOf(Visit(p), Visit(q), Visit(r))
        assertTrue(estimator.total(ordered) < estimator.total(byAxis) - 100)
    }
}
