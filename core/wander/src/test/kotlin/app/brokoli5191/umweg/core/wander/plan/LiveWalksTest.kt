package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.Waypoint
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * The detour slider on the places of three real walks (`src/test/resources/live/walk*.json`:
 * the direct walk, the places around it with the scores the app gave them, and how streets
 * wind there). The places lie so densely that, with costs counted per meter, the same eight
 * stops won at every level and the slider changed nothing.
 */
class LiveWalksTest {
    private class Walk(
        val start: LatLon,
        val end: LatLon,
        val circuity: Double,
        val baseline: Route,
        val candidates: List<Candidate>,
        val scores: Map<String, Double>,
    )

    private fun point(e: JsonElement) = e.jsonArray.let { LatLon(it[0].jsonPrimitive.double, it[1].jsonPrimitive.double) }

    private fun load(name: String): Walk {
        val text = checkNotNull(javaClass.getResourceAsStream("/live/$name")) { "missing fixture $name" }.reader().readText()
        val json = Json.parseToJsonElement(text).jsonObject
        val base = json.getValue("baseline").jsonObject
        val baseline = Route(
            path = base.getValue("path").jsonArray.map(::point),
            lengthMeters = base.getValue("lengthMeters").jsonPrimitive.double,
            durationSeconds = base.getValue("durationSeconds").jsonPrimitive.double,
            maneuvers = emptyList(),
        )
        val scores = mutableMapOf<String, Double>()
        val candidates = json.getValue("candidates").jsonArray.map { element ->
            val o = element.jsonObject
            val id = o.getValue("id").jsonPrimitive.content
            scores[id] = o.getValue("score").jsonPrimitive.double
            val poi = Poi(id, Category.Art, point(o.getValue("pos")), Attribution(SourceKind.OpenStreetMap, "ODbL"))
            Candidate(poi, o["ends"]?.jsonArray?.let { point(it[0]) to point(it[1]) })
        }
        return Walk(point(json.getValue("start")), point(json.getValue("end")), json.getValue("circuity").jsonPrimitive.double, baseline, candidates, scores)
    }

    /**
     * Walks straight lines at the direct walk's speed. Its length is the baseline plus the
     * estimator's detour times [DETOUR_FACTOR]: the direct part is exact and only the detour is
     * longer than estimated, as real streets are.
     */
    private class FakeRouter(private val walk: Walk) : Router {
        var requests = 0
        private val speed = walk.baseline.lengthMeters / walk.baseline.durationSeconds
        private val direct = walk.start.distanceTo(walk.end)

        override suspend fun route(waypoints: List<Waypoint>): Route {
            requests++
            val positions = waypoints.map { it.position }
            var detour = -walk.circuity * direct
            for ((a, b) in positions.zipWithNext()) {
                val stretch = walk.candidates.any { c -> c.ends?.let { (it.first == a && it.second == b) || (it.first == b && it.second == a) } == true }
                // A stretch is walked along its street, at its own length.
                detour += if (stretch) a.distanceTo(b) else walk.circuity * a.distanceTo(b)
            }
            val length = walk.baseline.lengthMeters + DETOUR_FACTOR * detour
            return Route(positions, length, length / speed, emptyList())
        }
    }

    private data class Result(val percent: Int, val plan: WanderPlan, val budgetSeconds: Double, val requests: Int)

    private suspend fun plans(walk: Walk) = LEVELS.map { percent ->
        val router = FakeRouter(walk)
        val plan = WanderPlanner(router).plan(walk.start, walk.end, walk.baseline, percent / 100.0, walk.candidates, { walk.scores[it.id] ?: 1.0 }, walk.circuity)
        Result(percent, plan, walk.baseline.durationSeconds * (1 + percent / 100.0), router.requests)
    }

    private fun checkSlider(name: String) = runTest {
        val walk = load(name)
        val results = plans(walk)
        for (r in results) {
            assertTrue("$name +${r.percent} %: fell back to the direct walk", r.plan.isDetour)
            assertTrue("$name +${r.percent} %: over its budget", r.plan.route.durationSeconds <= r.budgetSeconds + 1e-6)
        }
        val extra = results.map { it.plan.extraSeconds }
        for ((smaller, bigger) in extra.zipWithNext()) {
            assertTrue("$name: the extra time shrank, $extra", bigger >= smaller - 1e-6)
        }
        assertTrue("$name: +80 % is not clearly more than +15 %, $extra", extra.last() >= 1.5 * extra.first())
        // The stops of a level are not all the stops of the next one.
        val stops = results.map { r -> r.plan.stops.map { it.poi.id }.toSet() }
        assertTrue("$name: the same stops at every level", stops.distinct().size > 1)
        // No two stops in one spot.
        for (r in results) {
            val spots = r.plan.stops.map { it.poi.position }
            for (i in spots.indices) for (k in i + 1 until spots.size) {
                assertTrue("$name +${r.percent} %: two stops within ${SAME_STOP_METERS.toInt()} m", spots[i].distanceTo(spots[k]) >= SAME_STOP_METERS)
            }
        }
        assertFalse(results.any { it.plan.stops.isEmpty() })
        // The walk goes out to the side, not back behind the start or around the destination.
        val frame = LocalFrame(walk.start)
        val axis = frame.point(walk.end)
        val length = sqrt(axis dot axis)
        for (r in results) {
            val outside = r.plan.stops.count { stop ->
                val along = (frame.point(stop.poi.position) dot axis) / length
                along < -SAME_STOP_METERS || along > length + SAME_STOP_METERS
            }
            assertTrue("$name +${r.percent} %: $outside stops behind the start or past the destination", outside <= MAX_OUTSIDE)
        }
        assertEquals(LEVELS.size, results.size)
    }

    @Test
    fun theSliderChangesTheWalkOnTheFirstWalk() = checkSlider("walk1.json")

    @Test
    fun theSliderChangesTheWalkOnTheSecondWalk() = checkSlider("walk2.json")

    @Test
    fun theSliderChangesTheWalkOnTheThirdWalk() = checkSlider("walk4.json")

    private companion object {
        val LEVELS = listOf(15, 30, 50, 80)
        const val DETOUR_FACTOR = 1.07

        /**
         * Stops that may lie behind the start or past the destination (more than
         * [SAME_STOP_METERS] along the line). On the third walk two places of a high score lie
         * past the destination and are worth it at +80 %; the other stops of every level are
         * beside the way. With the dearer place winning ties, up to six were out there.
         */
        const val MAX_OUTSIDE = 2
    }
}
