package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.Corridor
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.ParkArea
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
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Parks on the places of the three recorded walks (`live/walk*.json`) and the parks around them
 * (`live/parks.json`, recorded from an Overpass mirror): the walks, and short walks cut from
 * them, planned at every level of the slider as the planner does it, and as it would with the
 * ways of treating parks it was chosen from. The comparison is written to build/park-replay.txt.
 *
 * The router is a fake that walks straight lines, so "through a park" means a straight line
 * through the park's outline: what the planner aims at, not the walk Valhalla finds. Its
 * lengths are Valhalla's, as measured on the first walks of 34 of these plans (see [FakeRouter]).
 */
class ParkReplayTest {
    private class Park(val id: String, val name: String?, val center: LatLon, val outlines: List<String>, val area: Double, val tags: Map<String, String>) {
        val rings: List<List<LatLon>> = outlines.map { Polyline.decode(it) }
        val box: BoundingBox = checkNotNull(BoundingBox.around(rings.flatten()))
        val ground = ParkArea(outlines, tags["opening_hours"])
    }

    /**
     * A recorded walk. [candidates] carry their parks; [parks] are the parks by the id of the place
     * that stands for them; [stretches] are the ends of its tree-lined stretches.
     */
    private class Walk(
        val circuity: Double,
        val baseline: Route,
        val candidates: List<Candidate>,
        val scores: Map<String, Double>,
        val stretches: Set<Pair<LatLon, LatLon>>,
        val parks: Map<String, Park>,
    )

    private fun point(e: JsonElement) = e.jsonArray.let { LatLon(it[0].jsonPrimitive.double, it[1].jsonPrimitive.double) }

    private fun resource(name: String) = checkNotNull(javaClass.getResourceAsStream("/live/$name")) { "missing fixture $name" }.reader().readText()

    private val parks: List<Park> by lazy {
        Json.parseToJsonElement(resource("parks.json")).jsonObject.getValue("parks").jsonArray.map { e ->
            val o = e.jsonObject
            Park(
                id = o.getValue("id").jsonPrimitive.content,
                name = o.getValue("tags").jsonObject["name"]?.jsonPrimitive?.content,
                center = point(o.getValue("center")),
                outlines = o.getValue("outlines").jsonArray.map { it.jsonPrimitive.content },
                area = o.getValue("areaSquareMeters").jsonPrimitive.double,
                tags = o.getValue("tags").jsonObject.mapValues { it.value.jsonPrimitive.content },
            )
        }
    }

    /**
     * A recorded walk with its places. A named park (the app asks only for those) takes the place
     * nearest to its middle within [MATCH_METERS]: a park's place sits at the middle of its
     * bounding box, as Overpass gives it, and edits since the walk was recorded move that a
     * little. A named park with no such place is added at its category's weight, historic if it
     * is tagged so.
     */
    private fun load(name: String): Walk {
        val json = Json.parseToJsonElement(resource("$name.json")).jsonObject
        val base = json.getValue("baseline").jsonObject
        val baseline = Route(base.getValue("path").jsonArray.map(::point), base.getValue("lengthMeters").jsonPrimitive.double, base.getValue("durationSeconds").jsonPrimitive.double, emptyList())
        val scores = mutableMapOf<String, Double>()
        val recorded = json.getValue("candidates").jsonArray.map { element ->
            val o = element.jsonObject
            val id = o.getValue("id").jsonPrimitive.content
            scores[id] = o.getValue("score").jsonPrimitive.double
            Candidate(Poi(id, Category.Art, point(o.getValue("pos")), ATTRIBUTION), o["ends"]?.jsonArray?.let { point(it[0]) to point(it[1]) })
        }
        val box = checkNotNull(BoundingBox.around(recorded.map { it.poi.position }))
        val parkOf = mutableMapOf<Int, Park>()
        val added = mutableListOf<Candidate>()
        val parkFor = mutableMapOf<String, Park>()
        for (park in parks.filter { it.name != null && it.center in box }.sortedWith(compareByDescending<Park> { it.area }.thenBy { it.id })) {
            val nearest = recorded.indices.filter { recorded[it].ends == null && it !in parkOf }.minByOrNull { recorded[it].poi.position.distanceTo(park.center) }
            if (nearest != null && recorded[nearest].poi.position.distanceTo(park.center) <= MATCH_METERS) {
                parkOf[nearest] = park
                parkFor[recorded[nearest].poi.id] = park
            } else {
                val historic = listOf("historic", "heritage", "memorial").any { it in park.tags }
                scores[park.id] = if (historic) 1.0 else 0.7
                parkFor[park.id] = park
                added += Candidate(Poi(park.id, if (historic) Category.Historic else Category.Park, park.center, ATTRIBUTION, park = park.ground))
            }
        }
        val candidates = recorded.mapIndexed { i, c -> parkOf[i]?.let { c.copy(poi = c.poi.copy(park = it.ground)) } ?: c } + added
        return Walk(json.getValue("circuity").jsonPrimitive.double, baseline, candidates, scores, recorded.mapNotNull { it.ends }.toSet(), parkFor)
    }

    /**
     * Straight lines times circuity, a stretch ([stretches]) at its own length, as the planner
     * estimates them; then as Valhalla walked the first walks of 34 of these plans (2026-12-08
     * and 2026-12-10, docs/DATA_SOURCES.md): the detour 7 % longer, and each waypoint between the
     * ends adding the way from the street to it and back. A waypoint adds one of the 34 walks'
     * means for that, [WAYPOINT_OVERHEADS], picked by its position.
     */
    private class FakeRouter(start: LatLon, end: LatLon, private val baseline: Route, private val circuity: Double, private val stretches: Set<Pair<LatLon, LatLon>>) : Router {
        var calls = 0
        var first: Route? = null
        private val speed = baseline.lengthMeters / baseline.durationSeconds
        private val direct = start.distanceTo(end)

        override suspend fun route(waypoints: List<Waypoint>): Route {
            calls++
            val positions = waypoints.map { it.position }
            var detour = -circuity * direct
            for ((a, b) in positions.zipWithNext()) {
                val stretch = (a to b) in stretches || (b to a) in stretches
                detour += if (stretch) a.distanceTo(b) else circuity * a.distanceTo(b)
            }
            val overhead = positions.drop(1).dropLast(1).sumOf { p ->
                WAYPOINT_OVERHEADS[Math.floorMod((p.lat * 1e6).toLong() * 31 + (p.lon * 1e6).toLong(), WAYPOINT_OVERHEADS.size.toLong()).toInt()]
            }
            val length = baseline.lengthMeters + 1.07 * detour + overhead
            return Route(positions, length, length / speed, emptyList()).also { if (first == null) first = it }
        }
    }

    /** The baseline path cut from [from] to [to] meters along it. */
    private fun cut(path: List<LatLon>, from: Double, to: Double): List<LatLon> {
        val out = mutableListOf<LatLon>()
        var along = 0.0
        for ((a, b) in path.zipWithNext()) {
            val seg = a.distanceTo(b)
            if (along + seg >= from && along <= to) {
                if (out.isEmpty()) out += a
                out += b
            }
            along += seg
        }
        return out
    }

    /** How much of [path] lies in a park, any park, named or not, in meters. */
    private fun parkMeters(path: List<LatLon>): Double {
        var total = 0.0
        for ((a, b) in path.zipWithNext()) {
            val length = a.distanceTo(b)
            if (length == 0.0) continue
            val south = minOf(a.lat, b.lat)
            val north = maxOf(a.lat, b.lat)
            val west = minOf(a.lon, b.lon)
            val east = maxOf(a.lon, b.lon)
            val parts = parks
                .filter { it.box.south <= north && it.box.north >= south && it.box.west <= east && it.box.east >= west }
                .flatMap { inside(a, b, it.rings) }
                .sortedBy { it.first }
            var covered = 0.0
            var reach = 0.0
            for ((from, to) in parts) {
                val start = maxOf(from, reach)
                if (to > start) covered += to - start
                reach = maxOf(reach, to)
            }
            total += covered * length
        }
        return total
    }

    /** The parts of the segment from [a] to [b] in the park of [rings] (even-odd), as fractions of its length. */
    private fun inside(a: LatLon, b: LatLon, rings: List<List<LatLon>>): List<Pair<Double, Double>> {
        val frame = LocalFrame(a)
        val d = frame.point(b)
        val polygon = rings.map { ring -> ring.map(frame::point) }
        val ts = mutableListOf(0.0, 1.0)
        for (points in polygon) {
            for (i in 0 until points.size - 1) {
                val p = points[i]
                val e = points[i + 1] - p
                val den = d cross e
                if (abs(den) < 1e-12) continue
                val t = (p cross e) / den
                val s = (p cross d) / den
                if (t > 0.0 && t < 1.0 && s >= 0.0 && s < 1.0) ts += t
            }
        }
        ts.sort()
        return ts.zipWithNext().filter { (t0, t1) -> t1 > t0 && contains(polygon, d * ((t0 + t1) / 2)) }
    }

    private fun contains(polygon: List<List<Vec>>, p: Vec): Boolean {
        var result = false
        for (points in polygon) {
            var j = points.size - 1
            for (i in points.indices) {
                val a = points[i]
                val b = points[j]
                if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) result = !result
                j = i
            }
        }
        return result
    }

    /**
     * Where a walk would cross a park, for (a): in at one end of the longest chord through the
     * middle of its largest ring in the walk's direction, out at the other, each 15 m inside; at
     * least 40 m between them.
     */
    private fun crossing(park: Park, start: LatLon, end: LatLon): Pair<LatLon, LatLon>? {
        val ring = park.rings.maxBy { ring -> abs(signedArea(ring)) }.dropLast(1)
        if (ring.size < 3) return null
        val frame = LocalFrame(ring.first())
        val points = ring.map(frame::point)
        var area2 = 0.0
        var cx = 0.0
        var cy = 0.0
        for (i in points.indices) {
            val p = points[i]
            val q = points[(i + 1) % points.size]
            val c = p cross q
            area2 += c
            cx += (p.x + q.x) * c
            cy += (p.y + q.y) * c
        }
        if (abs(area2) < 1e-9) return null
        val centroid = Vec(cx / (3 * area2), cy / (3 * area2))
        val direction = (frame.point(end) - frame.point(start)).unit()
        if (direction.length == 0.0) return null
        val ts = mutableListOf<Double>()
        for (i in points.indices) {
            val a = points[i]
            val edge = points[(i + 1) % points.size] - a
            val den = direction cross edge
            if (abs(den) < 1e-9) continue
            val toA = a - centroid
            val s = (toA cross direction) / den
            if (s >= 0.0 && s < 1.0) ts += (toA cross edge) / den
        }
        ts.sort()
        val polygon = listOf(points + points.first())
        val best = ts.zipWithNext().filter { (t0, t1) -> contains(polygon, centroid + direction * ((t0 + t1) / 2)) }.maxByOrNull { it.second - it.first } ?: return null
        if (best.second - best.first - 30.0 < 40.0) return null
        return frame.latLon(centroid + direction * (best.first + 15.0)) to frame.latLon(centroid + direction * (best.second - 15.0))
    }

    private fun signedArea(ring: List<LatLon>): Double {
        if (ring.size < 3) return 0.0
        val frame = LocalFrame(ring.first())
        val points = ring.map(frame::point)
        return points.zipWithNext().sumOf { (p, q) -> p cross q } / 2
    }

    private enum class Variant(val label: String) {
        Now("parks as places, as before"),
        Crossed("(a) a park crossed like a tree-lined stretch"),
        BySize("(c) a park weighed by its size"),
        KeptMiddle("(b) one stop for the biggest park per meter of detour, at its middle"),
        Planner("(b) the planner: one stop for the deepest park per meter within half the allowance, at its deepest point"),
    }

    private class Outcome(
        val walk: String,
        val meters: Double,
        val percent: Int,
        val variant: Variant,
        val plan: WanderPlan,
        val parkMeters: Double,
        val directParkMeters: Double,
        val parkStops: List<PlannedStop>,
        val calls: Int,
        val firstOver: Boolean,
        val budgetSeconds: Double,
        val parkNames: List<String>,
        val allowance: Boolean,
    ) {
        /** The share of the extra distance the walk uses. */
        val reached: Double get() = (plan.route.lengthMeters - meters) / (meters * percent / 100.0)
    }

    @Test
    fun parks() = runTest {
        val outcomes = mutableListOf<Outcome>()
        val bare = mutableListOf<Outcome>()
        for (name in listOf("walk1", "walk2", "walk4")) {
            val walk = load(name)
            val speed = walk.baseline.lengthMeters / walk.baseline.durationSeconds
            val subs = mutableListOf(Triple("$name:whole", walk.baseline.path, walk.baseline.lengthMeters))
            val total = walk.baseline.path.zipWithNext().sumOf { (a, b) -> a.distanceTo(b) }
            for (length in listOf(1200.0, 1800.0, 2400.0)) {
                var from = 0.0
                while (from + length <= total) {
                    val path = cut(walk.baseline.path, from, from + length)
                    if (path.size >= 2) subs += Triple("$name:${from.toInt()}+${length.toInt()}", path, length)
                    from += 600.0
                }
            }
            for ((label, path, length) in subs) {
                val baseline = Route(path, length, length / speed, emptyList())
                val direct = parkMeters(path)
                for (percent in LEVELS) {
                    for (variant in Variant.entries) outcomes += plan(walk, label, baseline, direct, percent, variant)
                    // And as the planner was before it counted the waypoints' way from the street.
                    if (percent > 0) for (variant in listOf(Variant.Now, Variant.Planner)) bare += plan(walk, label, baseline, direct, percent, variant, waypointMeters = 0.0)
                }
            }
        }
        File("build").mkdirs()
        File("build/park-replay.txt").writeText(report(outcomes) + calls(outcomes + bare))
        File("build/park-replay-plans.jsonl").writeText(dump(outcomes))

        // The detour budget holds, whatever is done with parks.
        for (o in outcomes) assertTrue("${o.walk} +${o.percent} % ${o.variant}: over its budget", o.plan.route.durationSeconds <= o.budgetSeconds + 1e-6)
        val planner = outcomes.filter { it.variant == Variant.Planner }
        val now = outcomes.filter { it.variant == Variant.Now }
        // 0 % is the direct walk, with the same stops on the way as before.
        for ((p, n) in planner.filter { it.percent == 0 }.zip(now.filter { it.percent == 0 })) {
            assertFalse("${p.walk}: a detour at 0 %", p.plan.isDetour)
            assertEquals("${p.walk} at 0 %", n.plan.stops.map { it.poi.id }, p.plan.stops.map { it.poi.id })
        }
        // Short walks go through a park far more often, and a park stop leads into its park.
        val short = { set: List<Outcome> -> set.filter { it.meters in 1_000.0..3_000.0 && it.percent in setOf(15, 30, 50) } }
        val through = { set: List<Outcome> -> set.count { it.parkMeters >= THROUGH_METERS }.toDouble() / set.size }
        assertTrue("through a park: ${through(short(planner))} against ${through(short(now))}", through(short(planner)) >= through(short(now)) + 0.2)
        assertTrue("a park stop in ${short(planner).count { it.parkStops.isNotEmpty() }} of ${short(planner).size}", short(planner).count { it.parkStops.isNotEmpty() } >= 0.8 * short(planner).size)
        for (o in planner) for (stop in o.parkStops) assertTrue("${o.walk}: ${stop.poi.id} is not in its park", Parks.contains(checkNotNull(stop.poi.park).rings, stop.poi.position))
        // The router is asked about as often as with parks as places, on average: as Valhalla
        // walks, a few plans ask once more and others once less.
        val detours = planner.filter { it.percent > 0 }
        val calls = { set: List<Outcome> -> set.map { it.calls.toDouble() }.average() }
        val reached = { set: List<Outcome> -> set.map { it.reached }.average() }
        assertTrue("router calls ${calls(detours)} against ${calls(now.filter { it.percent > 0 })}", calls(detours) <= calls(now.filter { it.percent > 0 }) + 0.1)
        // Counting the waypoints' way from the street, the router's first walk fits far more often,
        // and the walks are hardly shorter for it.
        for (o in bare) assertTrue("${o.walk} +${o.percent} % ${o.variant}: over its budget", o.plan.route.durationSeconds <= o.budgetSeconds + 1e-6)
        val before = bare.filter { it.variant == Variant.Planner }
        assertTrue("router calls ${calls(detours)} against ${calls(before)}", calls(detours) <= calls(before) - 0.5)
        assertTrue("detour reached ${reached(detours)} against ${reached(before)}", reached(detours) >= reached(before) - 0.05)
    }

    /** The same plan twice is the same plan. */
    @Test
    fun plansStayTheSame() = runTest {
        val walk = load("walk2")
        for (percent in listOf(15, 50)) {
            val twice = (1..2).map { WanderPlanner(FakeRouter(walk.baseline.path.first(), walk.baseline.path.last(), walk.baseline, walk.circuity, walk.stretches)).plan(walk.baseline.path.first(), walk.baseline.path.last(), walk.baseline, percent / 100.0, walk.candidates, { walk.scores[it.id] ?: 1.0 }, walk.circuity) }
            assertEquals(twice[0].route.path, twice[1].route.path)
            assertEquals(twice[0].stops.map { it.poi.id }, twice[1].stops.map { it.poi.id })
            assertTrue(twice[0].stops.any { it.poi.park != null })
        }
    }

    private suspend fun plan(walk: Walk, label: String, baseline: Route, directParkMeters: Double, percent: Int, variant: Variant, waypointMeters: Double = WanderPlanner.WAYPOINT_METERS): Outcome {
        val start = baseline.path.first()
        val end = baseline.path.last()
        val detour = percent / 100.0
        val parkIds = walk.candidates.filter { it.poi.park != null }.map { it.poi.id }.toSet()
        val budgetMeters = baseline.lengthMeters * (1 + detour)
        val estimator = Estimator(start, end, baseline.lengthMeters, walk.circuity)
        val floor = costFloor(budgetMeters - baseline.lengthMeters, WanderPlanner.MAX_STOPS)
        val stripped = walk.candidates.map { if (it.poi.park == null) it else it.copy(poi = it.poi.copy(park = null)) }
        var score: (Poi) -> Double = { walk.scores[it.id] ?: 1.0 }
        val candidates = when (variant) {
            Variant.Now, Variant.KeptMiddle -> stripped
            Variant.Crossed -> stripped.map { c -> walk.parks[c.poi.id]?.let { crossing(it, start, end) }?.let { Candidate(c.poi, it) } ?: c }
            Variant.BySize -> stripped.also {
                val recorded = score
                score = { poi -> recorded(poi) * (walk.parks[poi.id]?.let { sqrt(it.area / 10_000.0).coerceIn(0.5, 3.0) } ?: 1.0) }
            }
            Variant.Planner -> walk.candidates
        }
        if (variant == Variant.KeptMiddle && detour > 0.0) {
            // The planner keeping that stop, emulated: a score no other place comes near.
            val corridor = Corridor.forBudget(start, end, budgetMeters, walk.circuity)
            val kept = candidates
                .filter { c -> c.poi.id in parkIds && c.poi.position in corridor && c.poi.position.distanceTo(start) > WanderPlanner.END_CLEARANCE_METERS && c.poi.position.distanceTo(end) > WanderPlanner.END_CLEARANCE_METERS }
                .map { it to estimator.cheapestInsertion(emptyList(), it).added }
                .filter { (_, added) -> estimator.total(emptyList()) + added <= budgetMeters }
                .maxWithOrNull(compareBy<Pair<Candidate, Double>> { (c, added) -> sqrt(walk.parks.getValue(c.poi.id).area) / maxOf(added, floor) }.thenByDescending { it.first.poi.id })
                ?.first
            if (kept != null) {
                val recorded = score
                score = { poi -> if (poi.id == kept.poi.id) 1_000.0 else recorded(poi) }
            }
        }
        val router = FakeRouter(start, end, baseline, walk.circuity, walk.stretches + candidates.mapNotNull { it.ends })
        val plan = WanderPlanner(router, waypointMeters).plan(start, end, baseline, detour, candidates, score, walk.circuity)
        val budgetSeconds = baseline.durationSeconds * (1 + detour)
        return Outcome(
            walk = label,
            meters = baseline.lengthMeters,
            percent = percent,
            variant = variant,
            plan = plan,
            parkMeters = parkMeters(plan.route.path),
            directParkMeters = directParkMeters,
            parkStops = plan.stops.filter { it.poi.park != null },
            calls = router.calls,
            firstOver = router.first?.let { it.durationSeconds > budgetSeconds + 1e-6 } ?: false,
            budgetSeconds = budgetSeconds,
            parkNames = plan.stops.filter { it.poi.id in parkIds }.map { walk.parks[it.poi.id]?.name ?: it.poi.id },
            allowance = waypointMeters > 0.0,
        )
    }

    /** Router calls per plan with a detour, with and without the waypoints' way from the street in the estimate. */
    private fun calls(outcomes: List<Outcome>): String = buildString {
        fun label(allowance: Boolean) = if (allowance) "+ ${WanderPlanner.WAYPOINT_METERS.toInt()} m a waypoint in the estimate" else "nothing for a waypoint in the estimate"
        append("\nRouter calls, plans with a detour (+15 to +80 %), router as Valhalla measured (see FakeRouter):\n")
        append("| | plans | router calls (mean, max) | asked once | first walk over budget | detour used (mean) | stops (mean) | waypoints off the line A-B (mean) | with a park stop |\n")
        append("|---|---|---|---|---|---|---|---|---|\n")
        for (allowance in listOf(false, true)) for (v in listOf(Variant.Now, Variant.Planner)) {
            val o = outcomes.filter { it.percent > 0 && it.variant == v && it.allowance == allowance }
            if (o.isEmpty()) continue
            append(
                String.format(
                    Locale.ROOT, "| %s, %s | %d | %.2f, %d | %d | %d | %.2f | %.2f | %.0f m | %d |\n",
                    v.label, label(allowance), o.size,
                    o.map { it.calls.toDouble() }.average(), o.maxOf { it.calls }, o.count { it.calls == 1 }, o.count { it.firstOver },
                    o.map { it.reached }.average(), o.map { it.plan.stops.size.toDouble() }.average(),
                    o.flatMap { offTheLine(it) }.average(), o.count { it.parkStops.isNotEmpty() },
                ),
            )
        }
        append("\nBy level, the planner (router calls / detour used / stops / waypoints off the line A-B / with a park stop):\n")
        for (allowance in listOf(false, true)) {
            append("- ${label(allowance)}:")
            for (percent in LEVELS.filter { it > 0 }) {
                val o = outcomes.filter { it.percent == percent && it.variant == Variant.Planner && it.allowance == allowance }
                if (o.isEmpty()) continue
                append(
                    String.format(
                        Locale.ROOT, " +%d %%: %.2f / %.2f / %.2f / %.0f m / %d;", percent,
                        o.map { it.calls.toDouble() }.average(), o.map { it.reached }.average(), o.map { it.plan.stops.size.toDouble() }.average(),
                        o.flatMap { offTheLine(it) }.average(), o.count { it.parkStops.isNotEmpty() },
                    ),
                )
            }
            append("\n")
        }
    }

    /** How far the waypoints of the walk lie from the straight line through its ends, in meters; none for the direct walk. */
    private fun offTheLine(o: Outcome): List<Double> {
        if (!o.plan.isDetour) return emptyList()
        val path = o.plan.route.path
        val frame = LocalFrame(path.first())
        val axis = frame.point(path.last())
        val length = sqrt(axis dot axis)
        if (length == 0.0) return emptyList()
        return path.drop(1).dropLast(1).map { abs(axis cross frame.point(it)) / length }
    }

    private fun report(outcomes: List<Outcome>): String = buildString {
        append("PARK REPLAY (fake router: straight lines, as long as Valhalla walked them; a park stop is a stop at a place that is a park)\n")
        fun table(title: String, set: List<Outcome>) {
            val now = set.filter { it.variant == Variant.Now }
            append("\n$title: ${now.size} plans; the direct walk goes ${THROUGH_METERS.toInt()} m or more through a park in ${now.count { it.directParkMeters >= THROUGH_METERS }}\n")
            append("| | through a park (${THROUGH_METERS.toInt()} m or more) | m in parks (mean) | with a park stop | stops (mean) | length / direct | router calls (mean, max) | first walk over budget |\n")
            append("|---|---|---|---|---|---|---|---|\n")
            for (v in Variant.entries) {
                val o = set.filter { it.variant == v }
                if (o.isEmpty()) continue
                val through = o.count { it.parkMeters >= THROUGH_METERS }
                append(
                    String.format(
                        Locale.ROOT,
                        "| %s | %d (%.0f %%) | %.0f | %d | %.2f | %.3f | %.2f, %d | %d |\n",
                        v.label, through, 100.0 * through / o.size, o.map { it.parkMeters }.average(),
                        o.count { it.parkNames.isNotEmpty() }, o.map { it.plan.stops.size.toDouble() }.average(),
                        o.map { it.plan.route.lengthMeters / it.plan.baseline.lengthMeters }.average(),
                        o.map { it.calls.toDouble() }.average(), o.maxOf { it.calls }, o.count { it.firstOver },
                    ),
                )
            }
        }
        val short = outcomes.filter { it.meters in 1_000.0..3_000.0 }
        for (p in listOf(15, 30, 50)) table("Short walks (1-3 km), +$p %", short.filter { it.percent == p })
        table("Short walks (1-3 km), +15, +30 and +50 %", short.filter { it.percent in setOf(15, 30, 50) })
        table("Short walks (1-3 km), +80 %", short.filter { it.percent == 80 })
        table("Longer walks (over 3 km), +15 to +80 %", outcomes.filter { it.meters > 3_000.0 && it.percent > 0 })
        append("\nParks stopped at, short walks at +15, +30 and +50 %:\n")
        for (v in Variant.entries) {
            val chosen = short.filter { it.percent in setOf(15, 30, 50) && it.variant == v }.flatMap { it.parkNames }.groupingBy { it }.eachCount()
            append("- ${v.label}: ${chosen.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).joinToString { "${it.key} ${it.value}" }}\n")
        }
    }

    /** The short walks' plans as JSON lines, for asking the real router. */
    private fun dump(outcomes: List<Outcome>): String =
        outcomes.filter { it.meters in 1_000.0..3_000.0 && it.percent in setOf(15, 30, 50) && it.variant in setOf(Variant.Now, Variant.KeptMiddle, Variant.Planner) }.joinToString("\n") { o ->
            val points = (if (o.plan.isDetour) o.plan.route.path else listOf(o.plan.baseline.path.first(), o.plan.baseline.path.last())).joinToString(",") { "[${it.lat},${it.lon}]" }
            val names = o.parkNames.joinToString(",") { "\"$it\"" }
            "{\"walk\":\"${o.walk}\",\"percent\":${o.percent},\"variant\":\"${o.variant.name}\",\"baselineMeters\":${o.plan.baseline.lengthMeters},\"baselineSeconds\":${o.plan.baseline.durationSeconds},\"parks\":[$names],\"stops\":${o.plan.stops.size},\"waypoints\":[$points]}"
        }

    private companion object {
        val LEVELS = listOf(0, 15, 30, 50, 80)
        const val MATCH_METERS = 10.0
        const val THROUGH_METERS = 50.0

        /**
         * What a waypoint added to Valhalla's first walks of 34 of these plans beyond 1.07 times
         * the estimated detour, each walk's mean (docs/DATA_SOURCES.md): 78 m on average.
         */
        val WAYPOINT_OVERHEADS = listOf(
            121.0, 71.0, 79.0, 72.0, 63.0, 96.0, 115.0, 51.0, 23.0, 49.0, 121.0, 22.0, 126.0, 90.0, 72.0, 87.0, 79.0,
            20.0, 87.0, 96.0, 86.0, 76.0, 26.0, 66.0, 118.0, 56.0, 104.0, 92.0, 77.0, 109.0, 44.0, 75.0, 123.0, 56.0,
        )
        val ATTRIBUTION = Attribution(SourceKind.OpenStreetMap, "ODbL")
    }
}
