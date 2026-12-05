package app.brokoli5191.umweg.core.data.poi

import app.brokoli5191.umweg.core.data.net.QueryTooBigException
import app.brokoli5191.umweg.core.data.net.SourceUnavailableException
import app.brokoli5191.umweg.core.data.net.fetch
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.poi.Article
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.PoiBatch
import app.brokoli5191.umweg.core.wander.poi.STONE_GROUP
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.util.Locale
import kotlin.math.floor

/**
 * OpenStreetMap places through the Overpass API (docs/DATA_SOURCES.md): one bounded query per
 * corridor with a server-side timeout.
 */
class OverpassPoiSource(private val client: Call.Factory, baseUrl: String, private val limit: Int = 2000) : PoiSource {
    override val id = "osm"

    private val endpoint = interpreter(baseUrl)

    override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
        val body = client.fetch(post(endpoint, placesQuery(box, limit))).successBody(SOURCE)
        val language = languages.firstOrNull()
        val elements = parse(body)
        return PoiBatch(places = elements.mapNotNull { it.toPoi(language) }, truncated = elements.size >= limit)
    }
}

/**
 * OpenStreetMap trees and tree rows, for areas without a city tree inventory. A tree row is
 * turned into a tree every [ROW_SPACING_METERS] along its line.
 */
class OverpassTreeSource(private val client: Call.Factory, baseUrl: String, private val limit: Int = 5000) : PoiSource {
    override val id = "osm-trees"

    private val endpoint = interpreter(baseUrl)

    override suspend fun fetch(box: BoundingBox, languages: List<String>): PoiBatch {
        val body = client.fetch(post(endpoint, treesQuery(box, limit))).successBody(SOURCE)
        val elements = parse(body)
        return PoiBatch(trees = treesOf(elements), truncated = elements.size >= limit)
    }

    /** Stretches are made of many trees: the credit links the license, not one element. */
    override fun treeCredit(languages: List<String>) =
        Attribution(source = SourceKind.OpenStreetMap, license = "ODbL", link = "https://www.openstreetmap.org/copyright")

    companion object {
        const val ROW_SPACING_METERS = 10.0
    }
}

private const val SOURCE = "Overpass"

/** How long Overpass may run a query, in seconds. It answers only once the query is done. */
const val OVERPASS_QUERY_TIMEOUT_SECONDS = 25

/**
 * How long a client has to wait for an answer, in seconds: a query that runs to its timeout,
 * plus the way there and back. OkHttp's default of 10 s would drop every slow answer.
 */
const val OVERPASS_READ_TIMEOUT_SECONDS = OVERPASS_QUERY_TIMEOUT_SECONDS + 10

private val json = Json { ignoreUnknownKeys = true }

private fun interpreter(baseUrl: String) =
    baseUrl.toHttpUrl().newBuilder().addPathSegments("api/interpreter").build()

private fun post(endpoint: okhttp3.HttpUrl, query: String): Request =
    Request.Builder().url(endpoint).post(FormBody.Builder().add("data", query).build()).build()

private fun header(box: BoundingBox): String =
    "[out:json][timeout:$OVERPASS_QUERY_TIMEOUT_SECONDS][maxsize:16777216][bbox:${f(box.south)},${f(box.west)},${f(box.north)},${f(box.east)}];"

private fun f(value: Double) = String.format(Locale.ROOT, "%.6f", value)

/** The tags of docs/SPEC.md, section 4. Unnamed heritage objects, old buildings and parks are left out. */
internal fun placesQuery(box: BoundingBox, limit: Int): String = """
    ${header(box)}
    (
    nwr["tourism"="artwork"];
    nwr["historic"];
    nwr["memorial"];
    nwr["heritage"]["name"];
    nwr["amenity"="fountain"];
    node["natural"="tree"]["denotation"="natural_monument"];
    way["building"]["start_date"~"^~?(1[0-8][0-9][0-9]|[1-9][0-9]{0,2})([^0-9]|$)"]["name"];
    nwr["leisure"="park"]["name"];
    );
    out tags center qt $limit;
""".trimIndent()

internal fun treesQuery(box: BoundingBox, limit: Int): String = """
    ${header(box)}
    (
    node["natural"="tree"];
    way["natural"="tree_row"];
    );
    out geom qt $limit;
""".trimIndent()

@Serializable
private class OverpassResponse(
    // Null if missing: an answer without the list is not an Overpass answer.
    val elements: List<Element>? = null,
    /** "runtime error: …" when the query broke off on the server; the elements are then incomplete. */
    val remark: String? = null,
)

@Serializable
internal class Element(
    val type: String,
    val id: Long,
    val lat: Double? = null,
    val lon: Double? = null,
    val center: Point? = null,
    val geometry: List<Point?>? = null,
    val tags: Map<String, String> = emptyMap(),
)

@Serializable
internal class Point(val lat: Double, val lon: Double)

/** What a runtime error says when the query was too big for the server. */
private val TOO_BIG = listOf("timed out", "out of memory")

/**
 * The elements of an answer. A query that ran out of time or memory comes back with HTTP 200
 * and a runtime error in `remark`, with no or only some of the elements; it counts as no
 * answer, so the cache keeps what it has.
 *
 * @throws SourceUnavailableException if the body is not an Overpass answer.
 * @throws QueryTooBigException if it reports a runtime error of a query that timed out or ran out
 *   of memory; any other runtime error (a busy server) is a [SourceUnavailableException].
 */
internal fun parse(body: String): List<Element> {
    val response = try {
        json.decodeFromString(OverpassResponse.serializer(), body)
    } catch (e: IllegalArgumentException) { // SerializationException is one
        throw SourceUnavailableException("$SOURCE answered something unreadable", e)
    }
    response.remark?.takeIf { it.trimStart().startsWith("runtime error", ignoreCase = true) }?.let {
        val tooBig = TOO_BIG.any { phrase -> it.contains(phrase, ignoreCase = true) }
        throw if (tooBig) QueryTooBigException("$SOURCE: $it") else SourceUnavailableException("$SOURCE: $it")
    }
    return response.elements ?: throw SourceUnavailableException("$SOURCE answered without elements")
}

private fun Element.position(): LatLon? =
    (if (lat != null && lon != null) LatLon(lat, lon) else null) ?: center?.let { LatLon(it.lat, it.lon) }

/** Which category an OpenStreetMap object belongs to, or null if it is none of ours. */
internal fun categoryOf(tags: Map<String, String>): Category? {
    val historic = tags["historic"]?.takeUnless { it == "no" }
    return when {
        tags["natural"] == "tree" -> if (tags["denotation"] == "natural_monument") Category.Tree else null
        tags["tourism"] == "artwork" -> Category.Art
        tags["amenity"] == "fountain" -> Category.Fountain
        historic != null && historic in CURIOSITIES -> Category.Curiosity
        historic != null || "memorial" in tags || "heritage" in tags -> Category.Historic
        tags["leisure"] == "park" -> Category.Park
        "building" in tags && (yearIn(tags["start_date"]) ?: Int.MAX_VALUE) < 1900 -> Category.Historic
        else -> null
    }
}

/** Small oddities among the historic objects. */
private val CURIOSITIES = setOf("boundary_stone", "milestone", "highwater_mark")

internal fun Element.toPoi(language: String?): Poi? {
    val position = position() ?: return null
    val category = categoryOf(tags) ?: return null
    // A blank `name:<lang>` is as good as none.
    val name = language?.let { tags.filled("name:$it") } ?: tags.filled("name")
    val description = tags.written("description", language)
        // A memorial's inscription says what it commemorates; a description, where there is one, says it better.
        ?: if (tags["historic"] == "memorial" || "memorial" in tags) tags.written("inscription", language, ::lineBreaks)?.copy(inscription = true) else null
    return Poi(
        id = "osm:$type/$id",
        category = category,
        position = position,
        attribution = Attribution(
            source = SourceKind.OpenStreetMap,
            license = "ODbL",
            link = "https://www.openstreetmap.org/$type/$id",
            notice = "© OpenStreetMap contributors",
        ),
        name = name,
        wikidata = tags["wikidata"]?.takeIf { WIKIDATA.matches(it) },
        article = tags["wikipedia"]?.let(::article),
        text = description,
        image = tags["wikimedia_commons"]?.let(::commonsImage),
        year = yearIn(tags["start_date"]),
        group = if (tags["memorial"] == "stolperstein") stoneGroup(tags) else null,
    )
}

/** The text of [key] in [language] if the map has one, else the plain one. */
private fun Map<String, String>.written(key: String, language: String?, clean: (String) -> String = { it }): Text? =
    language?.let { lang -> filled("$key:$lang")?.let(clean)?.ifBlank { null }?.let { Text(it, lang) } }
        ?: filled(key)?.let(clean)?.ifBlank { null }?.let { Text(it) }

/**
 * An inscription with its line breaks (wiki.openstreetmap.org/wiki/Key:inscription): `|` is a
 * line break and `||` a paragraph break, which becomes an empty line. The spaces around a break
 * go, and no line is empty at the start or the end.
 */
internal fun lineBreaks(inscription: String): String =
    inscription.split("||").map { paragraph -> paragraph.split('|').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n") }
        .filter { it.isNotEmpty() }.joinToString("\n\n")

/** Where tags put an address as a street and a number, the first that has both wins. */
private val ADDRESS_TAGS = listOf("object", "addr", "memorial:addr")

/**
 * The key that puts the stumbling stones of one address together (see [bundle]): the street and
 * the house number, lowercase and without the spacing, after [STONE_GROUP]; just [STONE_GROUP]
 * for a stone without an address. After the street and number pairs, `memorial:addr` is read:
 * the whole address in one value ("Grindelallee 132", the common tag). Split into a street and
 * a number it gives the same key as the pairs, so stones tagged either way at one house meet
 * ("Via Roma, 12" has the street "via roma"; "3 - 5" is the number 3-5); a value without a
 * number at the end is used whole.
 */
internal fun stoneGroup(tags: Map<String, String>): String {
    for (prefix in ADDRESS_TAGS) {
        val street = tags.filled("$prefix:street") ?: continue
        val number = tags.filled("$prefix:housenumber") ?: continue
        return addressKey(street, number)
    }
    val address = tags.filled("memorial:addr") ?: return STONE_GROUP
    val (street, number) = splitAddress(address) ?: return "$STONE_GROUP|${address.normalized()}"
    return addressKey(street, number)
}

private fun addressKey(street: String, number: String) =
    "$STONE_GROUP|${street.normalized()}|${number.lowercase(Locale.ROOT).replace(WHITESPACE, "").replace('–', '-')}"

private fun String.normalized() = trim().lowercase(Locale.ROOT).replace(WHITESPACE, " ")

/**
 * "<street> <number>" as the street and the number, or null if the value has no number in the
 * shape of one. The number is the first word after the street's first word that starts with a
 * digit (44, 44a, 3-5, 12/3) and after which the value ends, or goes on only with a letter that
 * belongs to the number ("5 a" is 5a) and then ends, or goes on with a comma and a place
 * ("5, Wien"), which is dropped. A range is written with a dash, with or without spaces on
 * either side ("3 - 5", "3 -5", "3-5"). A comma is the writing's, not the street's: "Via Roma,12"
 * has the street "Via Roma". Read word by word, so a long value costs no more than its length.
 */
private fun splitAddress(value: String): Pair<String, String>? {
    val words = joinRanges(value.replace('–', '-').replace(",", " , ").trim().split(WHITESPACE).filter { it.isNotEmpty() })
    for (i in 1 until words.size) {
        if (!words[i].first().isDigit()) continue
        var number = words[i]
        var next = i + 1
        // A letter after a space belongs to the number: "5 a" is the same house as "5a".
        if (next < words.size && words[next].length == 1 && words[next][0].isLetter()) number += words[next++]
        if (next < words.size && words[next] != ",") continue
        val street = words.subList(0, i).joinToString(" ").replace(" ,", ",").trimEnd(',', ' ')
        return if (street.isEmpty()) null else street to number
    }
    return null
}

/** The words with a range written around a dash with spaces ("3", "-", "5" or "3 -5") joined: "3-5". */
private fun joinRanges(words: List<String>): List<String> {
    val joined = ArrayList<String>(words.size)
    var i = 0
    while (i < words.size) {
        var word = words[i++]
        while (i < words.size && word.first().isDigit() && (word.endsWith('-') && words[i].first().isDigit() || !word.endsWith('-') && words[i].startsWith('-') && (words[i].length == 1 || words[i][1].isDigit()))) {
            word += words[i++]
        }
        joined += word
    }
    return joined
}

private val WHITESPACE = Regex("\\s+")

private val WIKIDATA = Regex("Q[1-9][0-9]*")

/** The tag's value if it has one that is not blank. */
private fun Map<String, String>.filled(key: String): String? = this[key]?.takeIf { it.isNotBlank() }

/** `de:Title` → the article "Title" in the German Wikipedia; a `#Section` is dropped, and so is all but the first of several `;` values. */
internal fun article(tag: String): Article? {
    val (language, rawTitle) = tag.substringBefore(';').split(':', limit = 2).takeIf { it.size == 2 } ?: return null
    val title = rawTitle.substringBefore('#').trim()
    return if (language.matches(Regex("[a-z]{2,3}(-[a-z]+)?")) && title.isNotBlank()) Article(language, title) else null
}

/**
 * `File:Name.jpg` on Wikimedia Commons; the license is looked up when the place is opened. The
 * tag may hold several files separated by `;`: the first one is taken.
 */
internal fun commonsImage(tag: String): Image? {
    val file = tag.split(';').firstNotNullOfOrNull { value ->
        value.trim().removePrefix("File:").takeIf { it != value.trim() && it.isNotBlank() }?.trim()
    }?.replace(' ', '_') ?: return null
    // The page is opened, never shown as text, so percent-encoding costs nothing.
    val page = "https://commons.wikimedia.org/wiki/".toHttpUrl().newBuilder().addPathSegment("File:$file").build().toString()
    val url = "https://commons.wikimedia.org/wiki/Special:FilePath/".toHttpUrl().newBuilder()
        .addPathSegment(file).addQueryParameter("width", "960").build().toString()
    return Image(url = url, file = file, page = page)
}

/**
 * The trees of [elements]: tree nodes, and the trees along tree rows. Where the trees of a row
 * are also mapped as nodes (common), a point along the row that is within half a spacing of a
 * node is left out, so the tree is not counted twice.
 */
internal fun treesOf(elements: List<Element>): List<TreePoint> {
    val nodes = elements.filter { it.type == "node" }.flatMap { it.toTrees() }
    val known = TreeGrid(nodes.map { it.position })
    val rows = elements.filter { it.type == "way" }.flatMap { row ->
        row.toTrees().filterNot { known.near(it.position, OverpassTreeSource.ROW_SPACING_METERS / 2) }
    }
    return nodes + rows
}

/** Points in a grid of 0.0003° (at least 5 m wide up to 80° latitude), to find near ones without comparing all pairs. */
private class TreeGrid(points: List<LatLon>) {
    private val cells = points.groupBy { cell(it.lat) to cell(it.lon) }

    fun near(point: LatLon, meters: Double): Boolean {
        val lat = cell(point.lat)
        val lon = cell(point.lon)
        return (lat - 1..lat + 1).any { r ->
            (lon - 1..lon + 1).any { c -> cells[r to c].orEmpty().any { it.distanceTo(point) <= meters } }
        }
    }

    private fun cell(degrees: Double): Long = floor(degrees / CELL_DEGREES).toLong()

    private companion object {
        const val CELL_DEGREES = 0.0003
    }
}

private fun Element.toTrees(): List<TreePoint> {
    val species = tags["species"] ?: tags["genus"] ?: tags["taxon"]
    return when (type) {
        "node" -> position()?.let { listOf(TreePoint("osm-trees:node/$id", it, species)) }.orEmpty()
        "way" -> along(geometry.orEmpty().filterNotNull().map { LatLon(it.lat, it.lon) }, OverpassTreeSource.ROW_SPACING_METERS)
            .mapIndexed { i, p -> TreePoint("osm-trees:way/$id#$i", p, species) }
        else -> emptyList()
    }
}

/** Points every [spacing] meters along [line], starting at its first point. */
internal fun along(line: List<LatLon>, spacing: Double): List<LatLon> {
    if (line.isEmpty()) return emptyList()
    val points = mutableListOf(line.first())
    var carried = 0.0
    for ((a, b) in line.zipWithNext()) {
        val length = a.distanceTo(b)
        var at = spacing - carried
        while (at <= length) {
            val t = at / length
            points += LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
            at += spacing
        }
        carried = (carried + length) % spacing
    }
    return points
}
