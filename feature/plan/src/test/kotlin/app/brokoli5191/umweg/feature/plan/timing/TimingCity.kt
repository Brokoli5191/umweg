package app.brokoli5191.umweg.feature.plan.timing

import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.city.SourceSpec
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.route.Route
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A walk recorded in a city (core/wander/src/test/resources/live/): its ends, the direct walk
 * the router gave, how streets wind there, and the places around it as the app scored them.
 */
internal class LiveWalk(
    val name: String,
    val start: LatLon,
    val end: LatLon,
    val circuity: Double,
    val baseline: Route,
    val candidates: List<Recorded>,
) {
    /** A recorded candidate: a place, or a tree-lined stretch with its [ends]. */
    class Recorded(val id: String, val position: LatLon, val score: Double, val ends: Pair<LatLon, LatLon>?)

    companion object {
        fun read(file: File): LiveWalk {
            val json = Json.parseToJsonElement(file.readText()).jsonObject
            fun point(e: JsonElement) = e.jsonArray.let { LatLon(it[0].jsonPrimitive.double, it[1].jsonPrimitive.double) }
            val base = json.getValue("baseline").jsonObject
            val baseline = Route(
                path = base.getValue("path").jsonArray.map(::point),
                lengthMeters = base.getValue("lengthMeters").jsonPrimitive.double,
                durationSeconds = base.getValue("durationSeconds").jsonPrimitive.double,
                maneuvers = emptyList(),
            )
            val candidates = json.getValue("candidates").jsonArray.map { element ->
                val o = element.jsonObject
                Recorded(
                    id = o.getValue("id").jsonPrimitive.content,
                    position = point(o.getValue("pos")),
                    score = o.getValue("score").jsonPrimitive.double,
                    ends = o["ends"]?.jsonArray?.let { point(it[0]) to point(it[1]) },
                )
            }
            return LiveWalk(
                file.nameWithoutExtension,
                point(json.getValue("start")),
                point(json.getValue("end")),
                json.getValue("circuity").jsonPrimitive.double,
                baseline,
                candidates,
            )
        }
    }
}

/**
 * A park around the recorded walks (core/wander/src/test/resources/live/parks.json, recorded
 * from an Overpass mirror): a way or a relation, its rings and its tags.
 */
internal class RecordedPark(val type: String, val id: Long, val rings: List<List<LatLon>>, val tags: Map<String, String>) {
    val bounds: BoundingBox = checkNotNull(BoundingBox.around(rings.flatten()))

    /** The middle of [bounds], as Overpass's `out center` gives it. */
    val center = LatLon((bounds.south + bounds.north) / 2, (bounds.west + bounds.east) / 2)

    companion object {
        fun read(file: File): List<RecordedPark> =
            Json.parseToJsonElement(file.readText()).jsonObject.getValue("parks").jsonArray.map { e ->
                val o = e.jsonObject
                val (type, id) = o.getValue("id").jsonPrimitive.content.removePrefix("osm:").split('/')
                RecordedPark(
                    type = type,
                    id = id.toLong(),
                    rings = o.getValue("outlines").jsonArray.map { Polyline.decode(it.jsonPrimitive.content) },
                    tags = o.getValue("tags").jsonObject.mapValues { it.value.jsonPrimitive.content } + ("leisure" to "park"),
                )
            }
    }
}

/**
 * What the fake services of the timing harness answer with, made from a [LiveWalk] and the
 * city [pack] it lies in: the recorded places where they were (all of them, or some, by
 * [density]), sorted into the sources by the score the app gave them (an article with a
 * picture scored 1.35, a fountain 0.8, …), the trees of the recorded tree-lined stretches, and
 * more of everything up to the [density] of places and trees per cell. Deterministic for a
 * [seed].
 *
 * A recorded park place within [PARK_MATCH_METERS] of the middle of one of [recordedParks]
 * becomes that park, with its ground and its opening hours; the named parks of [recordedParks]
 * with no recorded place are added. Overpass answers with their ground if [parkGrounds], else
 * as points at their middle.
 */
internal class TimingCity(
    walk: LiveWalk,
    pack: CityPack,
    val density: Density = Density.Center,
    seed: Long = 1,
    recordedParks: List<RecordedPark> = emptyList(),
    val parkGrounds: Boolean = true,
) {
    /**
     * How full the city is: one in how many of the recorded places and stretches it has, and
     * how many places and trees a cell has in all, the recorded ones counted, where those leave
     * room.
     */
    enum class Density(val keepOneIn: Int, val osmPerCell: Int, val articlesPerCell: Int, val artworksPerCell: Int, val treesPerCell: Int) {
        /**
         * The recorded city's center: every recorded place, and about the density of the cells
         * next to the center. Measured on 2026-12-07: the app's Overpass query found 1,270
         * places in six 0.01° cells of the center and 1,893 in fifteen cells next to them; the
         * tree inventory has 5,789 and 14,333 trees in the same cells. A cell with many recorded
         * places has more than that.
         */
        Center(keepOneIn = 1, osmPerCell = 130, articlesPerCell = 40, artworksPerCell = 8, treesPerCell = 950),

        /**
         * Made up: a tenth of the center, as at the edge of a city or in a small town. One in
         * ten recorded places and stretches, drawn, and a tenth of the places and trees per
         * cell, so that no answer for a block of the cache comes near a source's limit.
         */
        Sparse(keepOneIn = 10, osmPerCell = 13, articlesPerCell = 4, artworksPerCell = 1, treesPerCell = 95),
    }

    class OsmPlace(val id: Long, val position: LatLon, val tags: Map<String, String>)

    class Article(val pageId: Long, val title: String, val position: LatLon, val item: String, val image: String?)

    /** A feature of a city source, with the properties its field mapping reads. */
    class Feature(val id: Long, val position: LatLon, val properties: Map<String, String>)

    /** The pack's first language, the app language of the harness. */
    val language: String = pack.languages.first()

    val osm = mutableListOf<OsmPlace>()

    /** The parks mapped as areas. */
    val parks = mutableListOf<RecordedPark>()

    /** By wiki language. */
    val articles = mutableMapOf<String, MutableList<Article>>()

    /** By the id of the pack's source (`SourceSpec.id`). */
    val features = mutableMapOf<String, MutableList<Feature>>()

    /** The cells that hold places: those of the recorded places and the direct walk, and one more all around. */
    val region: BoundingBox

    val treeSpec: SourceSpec = pack.sources.first { it.fields.category.yieldsTrees }
    val artSpec: SourceSpec = pack.sources.first { !it.fields.category.yieldsTrees }

    init {
        var nextId = 1_000_000L
        val artType = artSpec.fields.category.map.entries.first { it.value == Category.Art }.key
        val plaqueType = artSpec.fields.category.map.entries.first { it.value == Category.Historic }.key
        val counts = mutableMapOf<Pair<String, Long>, Int>()
        fun count(source: String, at: LatLon) {
            counts[source to cellOf(at)] = (counts[source to cellOf(at)] ?: 0) + 1
        }

        fun osmPlace(at: LatLon, tags: Map<String, String>) {
            osm += OsmPlace(nextId++, at, tags)
            count(OSM, at)
        }
        fun article(language: String, title: String, at: LatLon, item: String, image: String?) {
            articles.getOrPut(language) { mutableListOf() } += Article(nextId++, title, at, item, image)
            count("wiki:$language", at)
        }
        fun artwork(at: LatLon, title: String, type: String) {
            val fields = artSpec.fields
            val properties = buildMap {
                fields.id?.let { put(it, "$nextId") }
                fields.name?.field?.let { put(it, title) }
                fields.category.field?.let { put(it, type) }
            }
            features.getOrPut(artSpec.id) { mutableListOf() } += Feature(nextId++, at, properties)
            count(artSpec.id, at)
        }
        fun tree(at: LatLon, species: String) {
            val fields = treeSpec.fields
            val properties = buildMap {
                fields.id?.let { put(it, "$nextId") }
                fields.species?.let { put(it, species) }
                fields.year?.let { put(it, "1990") }
            }
            features.getOrPut(treeSpec.id) { mutableListOf() } += Feature(nextId++, at, properties)
        }
        val described = "description:$language"
        val named = recordedParks.filter { it.tags["name"] != null }.sortedWith(compareBy<RecordedPark> { it.type }.thenBy { it.id })
        val matched = mutableSetOf<RecordedPark>()
        fun park(at: LatLon, tags: Map<String, String>) {
            val match = named.filter { it !in matched && it.center.distanceTo(at) <= PARK_MATCH_METERS }.minByOrNull { it.center.distanceTo(at) }
            if (match == null) {
                osmPlace(at, tags)
            } else {
                matched += match
                parks += RecordedPark(match.type, match.id, match.rings, tags + match.tags.filterKeys { it == "opening_hours" })
                count(OSM, match.center)
            }
        }

        val kept = Random(seed * 7_919)
        for ((i, c) in walk.candidates.withIndex()) {
            if (density.keepOneIn > 1 && kept.nextInt(density.keepOneIn) != 0) continue
            if (c.ends != null) {
                // A row of trees of one kind from one end to the other.
                val length = c.ends.first.distanceTo(c.ends.second)
                val n = floor(length / ROW_SPACING_METERS).toInt()
                for (k in 0..n) tree(lerp(c.ends.first, c.ends.second, if (n == 0) 0.0 else k.toDouble() / n), SPECIES[0])
                continue
            }
            val name = "Place ${c.id}"
            when {
                near(c.score, 1.35) -> article(language, name, c.position, "Q$nextId", "Picture_${c.id}.jpg")
                near(c.score, 1.125) -> article(language, name, c.position, "Q$nextId", null)
                near(c.score, 0.9) -> article("en", name, c.position, "Q$nextId", null)
                near(c.score, 0.8) -> osmPlace(c.position, mapOf("amenity" to "fountain", "name" to name))
                near(c.score, 0.7) -> park(c.position, mapOf("leisure" to "park", "name" to name))
                near(c.score, 0.875) -> park(c.position, mapOf("leisure" to "park", "name" to name, described to "A park."))
                near(c.score, 1.25) -> osmPlace(c.position, mapOf("tourism" to "artwork", "name" to name, described to "An artwork."))
                c.score >= 1.45 -> osmPlace(
                    c.position,
                    mapOf("tourism" to "artwork", "name" to name, described to "An artwork.", "wikimedia_commons" to "File:Picture_${c.id}.jpg"),
                )
                // Every fourth plain one is in the city's register of public art.
                i % 4 == 0 -> artwork(c.position, name, artType)
                i % 2 == 0 -> osmPlace(c.position, mapOf("tourism" to "artwork", "name" to name))
                else -> osmPlace(c.position, mapOf("historic" to "memorial", "name" to name))
            }
        }

        val points = walk.candidates.map { it.position } + walk.baseline.path
        val r0 = row(points.minOf { it.lat }) - 1
        val r1 = row(points.maxOf { it.lat }) + 1
        val c0 = column(points.minOf { it.lon }) - 1
        val c1 = column(points.maxOf { it.lon }) + 1
        region = BoundingBox(r0 * CELL - 90, c0 * CELL - 180, (r1 + 1) * CELL - 90, (c1 + 1) * CELL - 180)
        for (park in named) {
            if (park !in matched && park.center in region) {
                parks += park
                count(OSM, park.center)
            }
        }
        for (row in r0..r1) for (column in c0..c1) {
            val random = Random(seed * 1_000_003 + row * 36_000 + column)
            val cell = row * COLUMNS + column
            val south = row * CELL - 90
            val west = column * CELL - 180
            fun inCell() = LatLon(south + random.nextDouble() * CELL, west + random.nextDouble() * CELL)
            fun missing(source: String, target: Int) = (target - (counts[source to cell] ?: 0)).coerceAtLeast(0)
            repeat(missing(OSM, density.osmPerCell)) { osmPlace(inCell(), mapOf("historic" to "memorial", "name" to "Plaque $nextId")) }
            repeat(missing("wiki:$language", density.articlesPerCell)) { article(language, "Article $nextId", inCell(), "Q$nextId", null) }
            repeat(missing(artSpec.id, density.artworksPerCell)) { artwork(inCell(), "Plaque $nextId", plaqueType) }
            // Street trees stand in short rows, in any direction, so that few of them make a stretch.
            var planted = 0
            while (planted < density.treesPerCell) {
                val frame = LocalFrame(inCell())
                val angle = random.nextDouble() * Math.PI
                val step = Vec(cos(angle), sin(angle)) * (8.0 + random.nextDouble() * 3.0)
                val trees = 6 + random.nextInt(10)
                val species = SPECIES[random.nextInt(SPECIES.size)]
                for (k in 0 until trees) tree(frame.latLon(step * k.toDouble()), species)
                planted += trees
            }
        }
        // A third of the articles in the local language are in English too, about the same item: the English copy is skipped.
        articles[language].orEmpty().filterIndexed { i, _ -> i % 3 == 0 }.forEach { a ->
            articles.getOrPut("en") { mutableListOf() } += Article(nextId++, a.title + " (en)", a.position, a.item, a.image)
        }
    }

    private fun near(a: Double, b: Double) = abs(a - b) < 0.006

    private fun lerp(a: LatLon, b: LatLon, t: Double) = LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)

    companion object {
        const val CELL = 0.01
        private const val COLUMNS = 36_000L
        const val OSM = "osm"
        const val ROW_SPACING_METERS = 9.0

        /** As in ParkReplayTest: edits since the walks were recorded moved a park's middle a little. */
        const val PARK_MATCH_METERS = 10.0

        val SPECIES = listOf("Tilia cordata", "Acer platanoides", "Platanus x hispanica", "Aesculus hippocastanum")

        fun row(lat: Double) = floor((lat + 90) / CELL).toLong()

        fun column(lon: Double) = floor((lon + 180) / CELL).toLong()

        fun cellOf(p: LatLon) = row(p.lat) * COLUMNS + column(p.lon)
    }
}
