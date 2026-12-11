package app.brokoli5191.umweg.feature.plan.timing

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import java.io.IOException
import java.util.Collections
import java.util.Locale
import java.util.zip.CRC32
import kotlin.math.abs
import kotlin.math.min
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

/**
 * The router and the place sources of a plan, answered from a [TimingCity] after about as long
 * as the live services take (the request is never sent). How long, is drawn from a hash of what
 * the request asks for, so the same question always takes the same time, whatever else the
 * request carries (the router's costing options, the outputs of a query, the parameters of a
 * version of the app):
 *
 * - the router: 0.3–0.8 s, by the waypoints;
 * - Overpass: 1–5 s, by the box and whether it asks for places or trees;
 * - a wiki's GeoSearch: 0.25–0.35 s, by the language, the box and the page of the answer;
 * - the city's WFS: 1.1–1.4 s to the first byte, by the layer and the box, then 0.25 ms per
 *   feature (5,789 trees took 2.84 s on 2026-12-07, 1.26 s of it to the first byte).
 *
 * The router walks straight lines between the waypoints, and its walks are as long as
 * Valhalla's were in 34 live plans: the model of `ParkReplayTest` in core/wander ([walkedMeters]).
 * The direct walk is the recorded one.
 *
 * The answer is built first and the delay counts from the request, so the time to build it is
 * part of the delay. A cancelled call stops waiting and fails, as a real one does. Every exchange
 * is logged with when it began and ended, and whether its answer was cut off at the limit the
 * request asked for.
 *
 * What the fakes flatter: each answer takes its time whatever else is asked at once, so asking
 * more at a time looks cheaper here than it is on a busy server; Overpass's slots per client
 * and its cool-down after a heavy query are not modelled, nor is a mobile network's latency.
 * A fake wiki answers within 0.35 s, so the app never makes its five-second pause after a wiki
 * answer that took more than a second.
 *
 * @param latency false: answer at once.
 */
internal class FakeServices(private val city: TimingCity, private val walk: LiveWalk, private val latency: Boolean = true) : Interceptor {
    enum class Service { Router, Overpass, Wikipedia, CityTrees, CityArt }

    /** What a request to the router asked for. */
    enum class Walk { Direct, ThroughStops, AroundParks }

    /**
     * One request and its answer; times by [System.nanoTime]. For the router, [walk] says what
     * it asked for and [walkSeconds] how long the walk it answered takes.
     */
    class Exchange(
        val service: Service,
        val startNanos: Long,
        val endNanos: Long,
        val items: Int,
        val bytes: Int,
        val cancelled: Boolean,
        val cutOff: Boolean,
        val walk: Walk? = null,
        val walkSeconds: Double? = null,
    )

    private val log = Collections.synchronizedList(mutableListOf<Exchange>())

    fun exchanges(): List<Exchange> = synchronized(log) { log.toList() }

    private val cityHost = city.treeSpec.url.toHttpUrl().host

    private class Answer(
        val service: Service,
        val body: String,
        val items: Int,
        val millis: Double,
        val cutOff: Boolean = false,
        val walk: Walk? = null,
        val walkSeconds: Double? = null,
    )

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val started = System.nanoTime()
        val host = request.url.host
        val answer = when {
            host == ROUTER_HOST -> router(request)
            host == OVERPASS_HOST -> overpass(request)
            host.endsWith(WIKI_SUFFIX) -> wikipedia(request, host.removeSuffix(WIKI_SUFFIX))
            host == cityHost -> wfs(request)
            else -> throw IOException("no fake for $host")
        }
        val deadline = started + if (latency) (answer.millis * 1_000_000).toLong() else 0L
        try {
            waitUntil(deadline, chain.call())
        } catch (e: IOException) {
            log += Exchange(answer.service, started, System.nanoTime(), answer.items, answer.body.length, cancelled = true, cutOff = answer.cutOff, answer.walk, answer.walkSeconds)
            throw e
        }
        log += Exchange(answer.service, started, System.nanoTime(), answer.items, answer.body.length, cancelled = false, cutOff = answer.cutOff, answer.walk, answer.walkSeconds)
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(answer.body.toResponseBody(JSON))
            .build()
    }

    private fun waitUntil(deadline: Long, call: Call) {
        while (true) {
            if (call.isCanceled()) throw IOException("Canceled")
            val left = deadline - System.nanoTime()
            if (left <= 0) return
            Thread.sleep(min(left / 1_000_000 + 1, 10))
        }
    }

    /** 0 until 1, the same for the same [question]: what a request asks for, not how it is put. */
    private fun draw(question: String): Double {
        val crc = CRC32()
        crc.update(question.toByteArray())
        return crc.value.toDouble() / 0x1_0000_0000L
    }

    private fun bodyOf(request: Request): String {
        val body = request.body ?: return ""
        if (body is FormBody) return (0 until body.size).joinToString("&") { "${body.name(it)}=${body.value(it)}" }
        val buffer = Buffer()
        body.writeTo(buffer)
        return buffer.readUtf8()
    }

    private fun router(request: Request): Answer {
        val fields = Json.parseToJsonElement(bodyOf(request)).jsonObject
        val points = fields.getValue("locations").jsonArray.map {
            val o = it.jsonObject
            LatLon(o.getValue("lat").jsonPrimitive.double, o.getValue("lon").jsonPrimitive.double)
        }
        val baseline = walk.baseline
        val direct = points.size == 2 && same(points[0], walk.start) && same(points[1], walk.end)
        val (path, meters) = if (direct) baseline.path to baseline.lengthMeters else points to walkedMeters(walk, points)
        val seconds = meters / (baseline.lengthMeters / baseline.durationSeconds)
        val asked = when {
            "exclude_polygons" in fields -> Walk.AroundParks
            direct -> Walk.Direct
            else -> Walk.ThroughStops
        }
        val json = buildString {
            append("""{"trip":{"units":"kilometers","language":"en","legs":[{"shape":""")
            append(quote(Polyline.encode(path, 6)))
            append(""","maneuvers":[{"type":1,"instruction":"Go.","length":0.0,"time":0.0,"begin_shape_index":0},""")
            append("""{"type":4,"instruction":"There.","length":0.0,"time":0.0,"begin_shape_index":${path.size - 1}}]}],""")
            append(""""summary":{"length":${meters / 1000.0},"time":$seconds}}}""")
        }
        val question = points.joinToString(";") { "${it.lat},${it.lon}" }
        return Answer(Service.Router, json, points.size, 300 + 500 * draw("route $question"), walk = asked, walkSeconds = seconds)
    }

    private fun overpass(request: Request): Answer {
        val query = (request.body as FormBody).value(0)
        val (s, w, n, e) = BBOX.find(query)!!.destructured
        val box = BoundingBox(s.toDouble(), w.toDouble(), n.toDouble(), e.toDouble())
        val limit = LIMIT.find(query)!!.groupValues[1].toInt()
        val trees = "tree_row" in query
        val json = StringBuilder("""{"version":0.6,"elements":[""")
        var count = 0
        if (trees) {
            for (tree in inOrder(city.features.getValue(city.treeSpec.id), box) { it.position }.take(limit)) {
                if (count++ > 0) json.append(',')
                json.append("""{"type":"node","id":${tree.id},"lat":${tree.position.lat},"lon":${tree.position.lon},"tags":{"natural":"tree"}}""")
            }
        } else {
            // Parks with their ground come in outputs of their own; without, as points at their middle.
            val grounds = city.parkGrounds && "out tags geom" in query
            val points = city.osm + if (grounds) emptyList() else city.parks.map { TimingCity.OsmPlace(it.id, it.center, it.tags) }
            for (place in inOrder(points, box) { it.position }.take(limit)) {
                if (count++ > 0) json.append(',')
                json.append("""{"type":"node","id":${place.id},"lat":${place.position.lat},"lon":${place.position.lon},"tags":{""")
                place.tags.entries.joinTo(json, ",") { (k, v) -> "${quote(k)}:${quote(v)}" }
                json.append("}}")
            }
            if (grounds) {
                for (type in listOf("way", "relation")) {
                    val touching = city.parks.filter { it.type == type && it.bounds.touches(box) }.sortedBy { morton(it.center) }.take(limit)
                    for (park in touching) {
                        if (count++ > 0) json.append(',')
                        val b = park.bounds
                        json.append("""{"type":"$type","id":${park.id},"bounds":{"minlat":${b.south},"minlon":${b.west},"maxlat":${b.north},"maxlon":${b.east}},""")
                        if (type == "way") {
                            json.append(""""geometry":${geometryOf(park.rings.first())},""")
                        } else {
                            json.append(""""members":[""")
                            park.rings.joinTo(json, ",") { """{"type":"way","ref":0,"role":"outer","geometry":${geometryOf(it)}}""" }
                            json.append("],")
                        }
                        json.append(""""tags":{""")
                        park.tags.entries.joinTo(json, ",") { (k, v) -> "${quote(k)}:${quote(v)}" }
                        json.append("}}")
                    }
                }
            }
        }
        json.append("]}")
        val question = "overpass ${if (trees) "trees" else "places"} $s,$w,$n,$e"
        return Answer(Service.Overpass, json.toString(), count, 1000 + 4000 * draw(question), cutOff = count >= limit)
    }

    private fun wikipedia(request: Request, language: String): Answer {
        val url = request.url
        val (n, w, s, e) = url.queryParameter("ggsbbox")!!.split('|').map { it.toDouble() }
        val limit = url.queryParameter("ggslimit")!!.toInt()
        val inBox = inOrder(city.articles[language].orEmpty(), BoundingBox(s, w, n, e)) { it.position }
        val json = StringBuilder("""{"batchcomplete":true,""")
        if (inBox.size > limit) json.append(""""continue":{"ggsoffset":$limit,"continue":"ggsoffset||"},""")
        json.append(""""query":{"pages":[""")
        val pages = inBox.take(limit)
        pages.forEachIndexed { i, a ->
            if (i > 0) json.append(',')
            json.append("""{"pageid":${a.pageId},"ns":0,"title":${quote(a.title)},"index":${i + 1},""")
            json.append(""""coordinates":[{"lat":${a.position.lat},"lon":${a.position.lon},"primary":true,"type":"landmark","dim":100,"globe":"earth"}],""")
            json.append(""""pageprops":{"wikibase_item":${quote(a.item)}""")
            a.image?.let { json.append(""","page_image_free":${quote(it)}""") }
            json.append("}}")
        }
        json.append("]}}")
        val question = "wiki $language ${url.queryParameter("ggsbbox")} ${url.queryParameter("ggsoffset") ?: 0}"
        return Answer(Service.Wikipedia, json.toString(), pages.size, 250 + 100 * draw(question), cutOff = inBox.size >= limit)
    }

    private fun wfs(request: Request): Answer {
        val url = request.url
        val layer = url.queryParameter("typeName")
        val spec = if (layer == city.treeSpec.layer) city.treeSpec else city.artSpec
        val (w, s, e, n) = url.queryParameter("bbox")!!.split(',').take(4).map { it.toDouble() }
        val limit = url.queryParameter("maxFeatures")!!.toInt()
        val inBox = inOrder(city.features[spec.id].orEmpty(), BoundingBox(s, w, n, e)) { it.position }
        val features = inBox.take(limit)
        val json = StringBuilder("""{"type":"FeatureCollection","features":[""")
        features.forEachIndexed { i, f ->
            if (i > 0) json.append(',')
            json.append("""{"type":"Feature","id":"${spec.layer}.${f.id}","geometry":{"type":"Point","coordinates":[${f.position.lon},${f.position.lat}]},"properties":{""")
            f.properties.entries.joinTo(json, ",") { (k, v) -> "${quote(k)}:${quote(v)}" }
            json.append("}}")
        }
        json.append("""],"totalFeatures":${inBox.size},"numberMatched":${inBox.size},"numberReturned":${features.size}}""")
        val service = if (spec === city.treeSpec) Service.CityTrees else Service.CityArt
        val question = "wfs $layer ${url.queryParameter("bbox")}"
        return Answer(service, json.toString(), features.size, 1100 + 300 * draw(question) + 0.25 * features.size, cutOff = inBox.size >= limit)
    }

    /** What lies in [box], in an order like Overpass's `qt`: tile by tile, so a cut-off answer misses a corner, not a scatter. */
    private fun <T> inOrder(items: List<T>, box: BoundingBox, position: (T) -> LatLon): List<T> =
        items.filter { position(it) in box }.sortedBy { morton(position(it)) }

    private fun morton(p: LatLon): Long {
        val x = ((p.lon + 180) / 360 * 65_536).toLong().coerceIn(0, 65_535)
        val y = ((p.lat + 90) / 180 * 65_536).toLong().coerceIn(0, 65_535)
        var code = 0L
        for (bit in 15 downTo 0) code = (code shl 2) or (((y shr bit) and 1) shl 1) or ((x shr bit) and 1)
        return code
    }

    private fun same(a: LatLon, b: LatLon) = abs(a.lat - b.lat) < 1e-9 && abs(a.lon - b.lon) < 1e-9

    private fun BoundingBox.touches(other: BoundingBox) = south <= other.north && north >= other.south && west <= other.east && east >= other.west

    private fun geometryOf(ring: List<LatLon>) = ring.joinToString(",", "[", "]") { """{"lat":${it.lat},"lon":${it.lon}}""" }

    private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    companion object {
        const val ROUTER_HOST = "router.timing"
        const val OVERPASS_HOST = "overpass.timing"
        private const val WIKI_SUFFIX = ".wikipedia.timing"
        const val ROUTER_URL = "https://$ROUTER_HOST/"
        const val OVERPASS_URL = "https://$OVERPASS_HOST/"
        const val WIKI_URL = "https://%s$WIKI_SUFFIX/w/api.php"

        /** How much longer than estimated the router's detour is (docs/DATA_SOURCES.md). */
        const val DETOUR_FACTOR = 1.07

        /**
         * What a waypoint between the ends adds to the router's walk beyond [DETOUR_FACTOR] times
         * the estimated detour: the way from the street to the place and back. Each of Valhalla's
         * first walks of 34 plans (2026-12-08 and 2026-12-10), its mean; 78 m on average
         * (docs/DATA_SOURCES.md). The same list as `ParkReplayTest`'s, in core/wander.
         */
        private val WAYPOINT_OVERHEADS = listOf(
            121.0, 71.0, 79.0, 72.0, 63.0, 96.0, 115.0, 51.0, 23.0, 49.0, 121.0, 22.0, 126.0, 90.0, 72.0, 87.0, 79.0,
            20.0, 87.0, 96.0, 86.0, 76.0, 26.0, 66.0, 118.0, 56.0, 104.0, 92.0, 77.0, 109.0, 44.0, 75.0, 123.0, 56.0,
        )

        /**
         * The length of the router's walk through [points] on [walk]'s streets, as `ParkReplayTest`
         * models Valhalla: the direct walk as recorded, the detour in straight lines times the
         * walk's circuity, [DETOUR_FACTOR] times that, and for each waypoint between the ends one
         * of [WAYPOINT_OVERHEADS], picked by its position. Unlike there, a tree-lined stretch's
         * own leg counts at circuity too: the fake does not know which legs are stretches.
         */
        fun walkedMeters(walk: LiveWalk, points: List<LatLon>): Double {
            val detour = points.zipWithNext { a, b -> walk.circuity * a.distanceTo(b) }.sum() - walk.circuity * walk.start.distanceTo(walk.end)
            val overhead = points.drop(1).dropLast(1).sumOf { p ->
                WAYPOINT_OVERHEADS[Math.floorMod((p.lat * 1e6).toLong() * 31 + (p.lon * 1e6).toLong(), WAYPOINT_OVERHEADS.size.toLong()).toInt()]
            }
            return walk.baseline.lengthMeters + DETOUR_FACTOR * detour + overhead
        }

        private val JSON = "application/json".toMediaType()
        private val BBOX = Regex("""\[bbox:([-0-9.]+),([-0-9.]+),([-0-9.]+),([-0-9.]+)]""")
        private val LIMIT = Regex("""qt (\d+);""")

        fun seconds(nanos: Long) = String.format(Locale.ROOT, "%.2f", nanos / 1e9)
    }
}
