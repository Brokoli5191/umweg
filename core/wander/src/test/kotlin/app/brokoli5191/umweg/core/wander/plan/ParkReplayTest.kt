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
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Research: how often the planner sends a walk through a park, on the places of the recorded
 * walks (`live/walk*.json`) and the parks around them (`live/parks.json`), for ways of treating
 * parks. Writes a table to build/park-replay.txt.
 */
class ParkReplayTest {
    private class Park(val id: String, val name: String?, val center: LatLon, val outline: String, val ring: List<LatLon>, val area: Double, val tags: Map<String, String>) {
        val box: BoundingBox = checkNotNull(BoundingBox.around(ring))
    }

    /** [names]: the name of the park a place stands for, by the place's id. */
    private class Walk(val name: String, val circuity: Double, val baseline: Route, val candidates: List<Candidate>, val scores: Map<String, Double>, val stretches: Set<Pair<LatLon, LatLon>>, val added: Int, val matched: Int, val names: Map<String, String>)

    private fun point(e: JsonElement) = e.jsonArray.let { LatLon(it[0].jsonPrimitive.double, it[1].jsonPrimitive.double) }

    private fun resource(name: String) = checkNotNull(javaClass.getResourceAsStream("/live/$name")) { "missing fixture $name" }.reader().readText()

    private val parks: List<Park> by lazy {
        Json.parseToJsonElement(resource("parks.json")).jsonObject.getValue("parks").jsonArray.map { e ->
            val o = e.jsonObject
            val outline = o.getValue("outline").jsonPrimitive.content
            Park(
                id = o.getValue("id").jsonPrimitive.content,
                name = o.getValue("tags").jsonObject["name"]?.jsonPrimitive?.content,
                center = point(o.getValue("center")),
                outline = outline,
                ring = Polyline.decode(outline),
                area = o.getValue("areaSquareMeters").jsonPrimitive.double,
                tags = o.getValue("tags").jsonObject.mapValues { it.value.jsonPrimitive.content },
            )
        }
    }

    /**
     * A recorded walk with its places. A named park takes the place nearest to its middle within
     * [MATCH_METERS] (a park's place sits at the middle of its bounding box, as Overpass gives it,
     * and edits since the walk was recorded move that a little); a named park with no such place
     * is added at its category's weight, historic if it is tagged so.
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
        val parkNames = mutableMapOf<String, String>()
        for (park in parks.filter { it.name != null && it.center in box }.sortedByDescending { it.area }) {
            val nearest = recorded.indices.filter { recorded[it].ends == null && it !in parkOf }.minByOrNull { recorded[it].poi.position.distanceTo(park.center) }
            if (nearest != null && recorded[nearest].poi.position.distanceTo(park.center) <= MATCH_METERS) {
                parkOf[nearest] = park
                parkNames[recorded[nearest].poi.id] = "${park.name}"
            } else {
                parkNames[park.id] = "${park.name}"
                val historic = listOf("historic", "heritage", "memorial").any { it in park.tags }
                scores[park.id] = if (historic) 1.0 else 0.7
                added += Candidate(Poi(park.id, if (historic) Category.Historic else Category.Park, park.center, ATTRIBUTION, park = ParkArea(park.outline, park.tags["opening_hours"])))
            }
        }
        val candidates = recorded.mapIndexed { i, c ->
            parkOf[i]?.let { park -> c.copy(poi = c.poi.copy(park = ParkArea(park.outline, park.tags["opening_hours"]))) } ?: c
        } + added
        return Walk(name, json.getValue("circuity").jsonPrimitive.double, baseline, candidates, scores, recorded.mapNotNull { it.ends }.toSet(), added.size, parkOf.size, parkNames)
    }

    /**
     * As in LiveWalksTest: straight lines times circuity, a tree-lined stretch at its own length,
     * the detour 7 % longer than estimated. A way through a park winds like the streets.
     */
    private class FakeRouter(start: LatLon, end: LatLon, private val baseline: Route, private val circuity: Double, private val stretches: Set<Pair<LatLon, LatLon>>) : Router {
        var calls = 0
        val durations = mutableListOf<Double>()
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
            val length = baseline.lengthMeters + 1.07 * detour
            durations += length / speed
            return Route(positions, length, length / speed, emptyList())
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

    /** How much of [path] lies inside a park (any, named or not), in meters. */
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
                .flatMap { inside(a, b, it.ring) }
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

    /** The parts of the segment from [a] to [b] inside [ring], as fractions of its length. */
    private fun inside(a: LatLon, b: LatLon, ring: List<LatLon>): List<Pair<Double, Double>> {
        val frame = LocalFrame(a)
        val d = frame.point(b)
        val points = ring.map(frame::point)
        val ts = mutableListOf(0.0, 1.0)
        for (i in 0 until points.size - 1) {
            val p = points[i]
            val e = points[i + 1] - p
            val den = d cross e
            if (abs(den) < 1e-12) continue
            val t = (p cross e) / den
            val s = (p cross d) / den
            if (t > 0.0 && t < 1.0 && s >= 0.0 && s < 1.0) ts += t
        }
        ts.sort()
        return ts.zipWithNext().filter { (t0, t1) -> t1 > t0 && contains(points, d * ((t0 + t1) / 2)) }
    }

    private fun contains(points: List<Vec>, p: Vec): Boolean {
        var result = false
        var j = points.size - 1
        for (i in points.indices) {
            val a = points[i]
            val b = points[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) result = !result
            j = i
        }
        return result
    }

    private enum class Variant(val label: String, val crossed: Boolean, val bySize: Boolean, val kept: Boolean) {
        Now("parks as places (now)", crossed = false, bySize = false, kept = false),
        Crossed("(a) a park crossed", crossed = true, bySize = false, kept = false),
        BySizePoint("(c) weighed by size, at its middle", crossed = false, bySize = true, kept = false),
        BySize("(a)+(c) crossed, weighed by size", crossed = true, bySize = true, kept = false),
        KeptPoint("(b) one stop for the best park, at its middle", crossed = false, bySize = false, kept = true),
        Kept("(a)+(b) one stop for the best park, crossed", crossed = true, bySize = false, kept = true),
    }

    private class Outcome(
        val walk: String,
        val meters: Double,
        val percent: Int,
        val variant: Variant,
        val parkMeters: Double,
        val directParkMeters: Double,
        val stops: Int,
        val parkStops: Int,
        val crossings: Int,
        val ratio: Double,
        val calls: Int,
        val withinBudget: Boolean,
        val parkIds: List<String>,
        val waypoints: List<LatLon>,
        val firstOver: Boolean,
        val baseline: Route,
    )

    @Test
    fun replay() = runTest {
        val outcomes = mutableListOf<Outcome>()
        val notes = mutableListOf<String>()
        for (name in listOf("walk1", "walk2", "walk4")) {
            val walk = load(name)
            notes += "$name: ${walk.matched} parks matched to a recorded place, ${walk.added} added"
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
                for (percent in listOf(15, 30, 50, 80)) {
                    for (variant in Variant.entries) outcomes += plan(walk, label, baseline, direct, percent, variant)
                }
            }
        }
        val out = File("build/park-replay.txt")
        out.parentFile.mkdirs()
        out.writeText(report(outcomes, notes))
        // The short walks' plans, for asking the real router.
        File("build/park-replay-plans.jsonl").writeText(
            outcomes.filter { it.meters in 1_000.0..3_000.0 && it.percent in setOf(15, 30, 50) && it.variant in setOf(Variant.Now, Variant.KeptPoint, Variant.Kept) }.joinToString("\n") { o ->
                val points = o.waypoints.joinToString(",") { "[${it.lat},${it.lon}]" }
                val parksChosen = o.parkIds.joinToString(",") { "\"$it\"" }
                "{\"walk\":\"${o.walk}\",\"percent\":${o.percent},\"variant\":\"${o.variant.name}\",\"baselineMeters\":${o.baseline.lengthMeters},\"baselineSeconds\":${o.baseline.durationSeconds},\"parks\":[$parksChosen],\"stops\":${o.stops},\"waypoints\":[$points]}"
            },
        )
    }

    private suspend fun plan(walk: Walk, label: String, baseline: Route, directParkMeters: Double, percent: Int, variant: Variant): Outcome {
        val start = baseline.path.first()
        val end = baseline.path.last()
        val detour = percent / 100.0
        val candidates = walk.candidates.map { c ->
            val park = c.poi.park
            when {
                park == null || c.ends != null -> c
                variant.crossed -> ParkCrossing.ends(park.ring, start, end)?.let { Candidate(c.poi, it) } ?: c
                else -> c
            }
        }
        val parkIds = candidates.filter { it.poi.park != null }.map { it.poi.id }.toSet()
        var score: (Poi) -> Double = { walk.scores[it.id] ?: 1.0 }
        if (variant.bySize) {
            val recorded = score
            score = { poi -> recorded(poi) * (poi.park?.let { sizeFactor(ParkCrossing.areaSquareMeters(it.ring)) } ?: 1.0) }
        }
        if (variant.kept) {
            best(candidates, start, end, baseline, detour, walk.circuity, score)?.let { kept ->
                val recorded = score
                score = { poi -> if (poi.id == kept.poi.id) KEPT_SCORE else recorded(poi) }
            }
        }
        val router = FakeRouter(start, end, baseline, walk.circuity, walk.stretches)
        val plan = WanderPlanner(router).plan(start, end, baseline, detour, candidates, score, walk.circuity)
        return Outcome(
            walk = label,
            meters = baseline.lengthMeters,
            percent = percent,
            variant = variant,
            parkMeters = parkMeters(if (plan.isDetour) plan.route.path else baseline.path),
            directParkMeters = directParkMeters,
            stops = plan.stops.size,
            parkStops = plan.stops.count { it.poi.id in parkIds },
            crossings = plan.stops.count { it.candidate.isCrossing },
            ratio = plan.route.lengthMeters / baseline.lengthMeters,
            calls = router.calls,
            withinBudget = plan.route.durationSeconds <= baseline.durationSeconds * (1 + detour) + 1e-6,
            parkIds = plan.stops.filter { it.poi.id in parkIds }.map { walk.names[it.poi.id] ?: it.poi.id },
            waypoints = if (plan.isDetour) plan.route.path else listOf(start, end),
            firstOver = router.durations.firstOrNull()?.let { it > baseline.durationSeconds * (1 + detour) + 1e-6 } ?: false,
            baseline = baseline,
        )
    }

    /**
     * The park a walk keeps a stop for: of the parks in the corridor whose visit alone fits the
     * budget, the one with the most park (the square root of its area, a length) per meter of
     * detour.
     */
    private fun best(candidates: List<Candidate>, start: LatLon, end: LatLon, baseline: Route, detour: Double, circuity: Double, score: (Poi) -> Double): Candidate? {
        val budget = baseline.lengthMeters * (1 + detour)
        val corridor = Corridor.forBudget(start, end, budget, circuity)
        val estimator = Estimator(start, end, baseline.lengthMeters, circuity)
        val floor = costFloor(budget - baseline.lengthMeters, WanderPlanner.MAX_STOPS)
        return candidates
            .filter { c ->
                c.poi.park != null && score(c.poi) > 0 && c.poi.position in corridor &&
                    c.poi.position.distanceTo(start) > WanderPlanner.END_CLEARANCE_METERS && c.poi.position.distanceTo(end) > WanderPlanner.END_CLEARANCE_METERS
            }
            .map { it to estimator.cheapestInsertion(emptyList(), it) }
            .filter { (_, insertion) -> estimator.total(emptyList()) + insertion.added <= budget }
            .maxWithOrNull(compareBy<Pair<Candidate, Estimator.Insertion>> { (c, i) -> sqrt(ParkCrossing.areaSquareMeters(checkNotNull(c.poi.park).ring)) / maxOf(i.added, floor) }.thenBy { it.first.poi.id })
            ?.first
    }

    private fun sizeFactor(area: Double) = sqrt(area / 10_000.0).coerceIn(0.5, 3.0)

    private fun report(outcomes: List<Outcome>, notes: List<String>): String = buildString {
        append("PARK REPLAY\n")
        notes.forEach { append(it).append('\n') }
        fun table(title: String, set: List<Outcome>) {
            val perVariant = set.size / Variant.entries.size
            val directThrough = set.filter { it.variant == Variant.Now }.count { it.directParkMeters >= THROUGH_METERS }
            append("\n$title ($perVariant plans; the direct walk passes through a park in $directThrough)\n")
            append("| variant | through a park (>= ${THROUGH_METERS.toInt()} m) | park m (mean) | with a park stop | crossings | stops (mean) | length / direct | router calls (mean, max) | first walk over budget | within budget |\n")
            append("|---|---|---|---|---|---|---|---|---|---|\n")
            for (v in Variant.entries) {
                val o = set.filter { it.variant == v }
                if (o.isEmpty()) continue
                val through = o.count { it.parkMeters >= THROUGH_METERS }
                append(
                    String.format(
                        Locale.ROOT,
                        "| %s | %d / %d (%.0f %%) | %.0f | %d | %d | %.2f | %.3f | %.2f, %d | %d | %d |\n",
                        v.label, through, o.size, 100.0 * through / o.size, o.map { it.parkMeters }.average(), o.count { it.parkStops > 0 },
                        o.sumOf { it.crossings }, o.map { it.stops.toDouble() }.average(), o.map { it.ratio }.average(),
                        o.map { it.calls.toDouble() }.average(), o.maxOf { it.calls }, o.count { it.firstOver }, o.count { it.withinBudget },
                    ),
                )
            }
        }
        val short = outcomes.filter { it.meters in 1_000.0..3_000.0 }
        for (p in listOf(15, 30, 50)) table("short walks (1-3 km), +$p %", short.filter { it.percent == p })
        table("short walks (1-3 km), +15/30/50 %", short.filter { it.percent in setOf(15, 30, 50) })
        table("short walks (1-3 km), +80 %", short.filter { it.percent == 80 })
        table("longer walks (> 3 km), all levels", outcomes.filter { it.meters > 3_000.0 })
        append("\nparks chosen, short walks +15/30/50 %:\n")
        for (v in Variant.entries) {
            val chosen = short.filter { it.percent in setOf(15, 30, 50) && it.variant == v }.flatMap { it.parkIds }.groupingBy { it }.eachCount()
            append("${v.label}: ${chosen.entries.sortedByDescending { it.value }.take(12).joinToString { "${it.key} ${it.value}" }}\n")
        }
    }

    private companion object {
        const val MATCH_METERS = 10.0
        const val THROUGH_METERS = 50.0
        const val KEPT_SCORE = 1_000.0
        val ATTRIBUTION = Attribution(SourceKind.OpenStreetMap, "ODbL")
    }
}
