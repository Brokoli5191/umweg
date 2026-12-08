package app.brokoli5191.umweg.core.design.map

import androidx.compose.animation.core.EaseOut
import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.lengthMeters
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos

// How routes and their glyphs come onto the map (docs/SPEC.md, section 2, "Motion"), as pure
// functions of the time since they started. With the system's animations off (`animate` false),
// the first frame is already the last.

/**
 * The plan map's draw-in: a pen draws [route] from the start to the destination in [penMillis] for
 * its length, slow as it sets down and as it comes to the flag; each of [stops] pops in when the pen
 * reaches it along the line.
 */
internal class PenDrawIn(route: List<LatLon>, stops: List<MapStop>, private val animate: Boolean) {
    private val pen = penMillis(route.lengthMeters())

    /** When the pen reaches each stop, by id, in ms. */
    private val reaches: Map<String, Float> = stops.map { it.id }
        .zip(alongFractions(route, stops.map { it.position })) { id, along -> id to penReachMillis(along, pen) }
        .toMap()

    /** When the line is drawn and the last stop has settled, in ms. */
    val totalMillis: Float = maxOf(pen, (reaches.values.maxOrNull() ?: 0f) + PopMillis)

    /** What is drawn [elapsedMillis] after the pen set down. */
    fun frame(elapsedMillis: Float): PenFrame {
        if (!animate) return PenFrame(reveal = 1f, pops = reaches.mapValues { 1f }, done = true)
        val pops = buildMap {
            for ((id, at) in reaches) if (elapsedMillis >= at) put(id, ((elapsedMillis - at) / PopMillis).coerceAtMost(1f))
        }
        return PenFrame(penFraction(elapsedMillis, pen), pops, done = elapsedMillis >= totalMillis)
    }
}

/**
 * One frame of a [PenDrawIn]: the line up to [reveal] of its length; the stops the pen has reached,
 * by id, with how far each has popped in (1: settled; the others are not drawn yet); and whether
 * this is the last frame.
 */
internal data class PenFrame(val reveal: Float, val pops: Map<String, Float>, val done: Boolean)

/**
 * How long the pen takes to draw a route of [lengthMeters]: a little longer for a longer walk,
 * which has more turns and more stops to pop in, between 1 and 2 s. The camera fits the whole
 * route on screen whatever its length, so the pen covers about the same distance on screen.
 */
internal fun penMillis(lengthMeters: Double): Float =
    (PEN_BASE_MILLIS + PEN_MILLIS_PER_KM * lengthMeters / 1_000).toFloat().coerceIn(PEN_MIN_MILLIS, PEN_MAX_MILLIS)

/**
 * How much of the route the pen has drawn after [elapsedMillis] of [penMillis]: half a cosine
 * wave, so it sets down softly at the start, moves evenly through the middle and slows into the
 * destination instead of shooting past the flag.
 */
internal fun penFraction(elapsedMillis: Float, penMillis: Float): Float {
    val t = (elapsedMillis / penMillis).coerceIn(0f, 1f)
    return ((1 - cos(PI * t)) / 2).toFloat()
}

/** When the pen reaches [fraction] of the route: the inverse of [penFraction]. */
internal fun penReachMillis(fraction: Float, penMillis: Float): Float =
    (acos(1 - 2 * fraction.coerceIn(0f, 1f).toDouble()) / PI).toFloat() * penMillis

/**
 * How far along [route] each of [points] lies, as a share of its length (MapLibre's
 * `line-progress`): at its nearest on the first pass that comes about as near to the point as the
 * route comes at all (within [FIRST_PASS_METERS]), so a place on a street walked there and back
 * counts on the way there. All 0 for a route without length.
 */
internal fun alongFractions(route: List<LatLon>, points: List<LatLon>): List<Float> {
    val box = BoundingBox.around(route) ?: return points.map { 0f }
    val frame = LocalFrame(LatLon((box.south + box.north) / 2, (box.west + box.east) / 2))
    val path = route.map(frame::point)
    val starts = DoubleArray(path.size)
    for (i in 1 until path.size) starts[i] = starts[i - 1] + (path[i] - path[i - 1]).length
    val total = starts.last()
    if (path.size < 2 || total <= 0.0) return points.map { 0f }
    return points.map { point ->
        val p = frame.point(point)
        val off = DoubleArray(path.size - 1)
        val along = DoubleArray(path.size - 1)
        for (i in 0 until path.size - 1) {
            val ab = path[i + 1] - path[i]
            // Infix calls bind looser than arithmetic: keep the parentheses.
            val t = if (ab.length == 0.0) 0.0 else (((p - path[i]) dot ab) / (ab dot ab)).coerceIn(0.0, 1.0)
            off[i] = (path[i] + ab * t - p).length
            along[i] = starts[i] + t * ab.length
        }
        val near = off.min() + FIRST_PASS_METERS
        // The first pass is the first run of segments that near; its nearest point counts.
        var best = off.indexOfFirst { it <= near }
        var i = best + 1
        while (i < off.size && off[i] <= near) {
            if (off[i] < off[best]) best = i
            i++
        }
        (along[best] / total).toFloat()
    }
}

/** The walk's draw-in of a new route (a re-route): [RevealMillis], ease-out. */
internal fun revealFraction(elapsedMillis: Float, animate: Boolean = true): Float =
    if (animate) EaseOut.transform((elapsedMillis / RevealMillis).coerceIn(0f, 1f)) else 1f

/**
 * How far the new stop that is [order]th among them has popped in, [elapsedMillis] after they
 * came onto the walk's map: one after another, the ones past [PopStaggerLimit] together.
 * Below 0, not yet (drawn at size 0); 1 or more, settled.
 */
internal fun staggeredPop(elapsedMillis: Float, order: Int, animate: Boolean = true): Float =
    if (animate) (elapsedMillis - PopStaggerMillis * order.coerceAtMost(PopStaggerLimit)) / PopMillis else 1f

/** How long [count] new stops take to pop in on the walk's map. */
internal fun staggerMillis(count: Int): Int = PopMillis + PopStaggerMillis * (count - 1).coerceIn(0, PopStaggerLimit)

/** How long the walk's route line takes to draw in. */
internal const val RevealMillis = 900

/** How long one stop takes to pop in, and on the walk's map how much later the next one starts. */
internal const val PopMillis = 420
internal const val PopStaggerMillis = 70

/** Past this many stops, the rest pop in together, so a long list does not drag on. */
internal const val PopStaggerLimit = 12

/** The pen's time: [PEN_BASE_MILLIS] and [PEN_MILLIS_PER_KM] of the route, within the bounds. */
private const val PEN_BASE_MILLIS = 700.0
private const val PEN_MILLIS_PER_KM = 150.0
private const val PEN_MIN_MILLIS = 1_000f
private const val PEN_MAX_MILLIS = 2_000f

/** How much further from a place than its nearest pass the route may come and still count as reaching it. */
private const val FIRST_PASS_METERS = 10.0
