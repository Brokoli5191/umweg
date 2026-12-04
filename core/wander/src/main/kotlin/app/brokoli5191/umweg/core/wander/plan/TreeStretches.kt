package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.Text
import app.brokoli5191.umweg.core.wander.poi.TreePoint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Tree-lined stretches (docs/SPEC.md, section 4). Single trees are no stops; a street lined
 * with trees is. Without a street network at hand, trees are chained into rows as street trees
 * stand: straight, evenly spaced, alone in their line. Rows along both sides of a street are one
 * stretch, and so are rows that go on in line across a side street. A stretch at least
 * [MIN_LENGTH_METERS] long, its rows with at least one tree per [MAX_SPACING_METERS], is a stop;
 * trees that stand around in all directions (a park, a wood) make none.
 *
 * Each stretch is a [Candidate] of category tree: its position, the waypoint of its glyph, is
 * the midpoint, and the walk follows it from end to end. The species is its text when the
 * trees are of one kind.
 */
object TreeStretches {
    /** docs/SPEC.md: a stretch of at least 120 m … */
    const val MIN_LENGTH_METERS = 120.0

    /** … with at least one tree per 12 m, in each of its rows: where side streets cross, there are none. */
    const val MAX_SPACING_METERS = 12.0

    /** The widest gap within a row: a missing tree, a driveway. */
    const val MAX_GAP_METERS = 25.0

    /** How far a tree may stand off the line its row follows. */
    const val MAX_OFFSET_METERS = 4.0

    /**
     * Planted in a line: how far, on average, a tree of a row stands off the line between its
     * two neighbors. Trees that only happen to be near each other wander more.
     */
    const val MAX_WIGGLE_METERS = 2.0

    /**
     * A row is straight: where a tree stands further than this off the line between the row's
     * ends (a corner, a bend), the row is cut in two. So a stretch's ends stay on its street.
     */
    const val MAX_BEND_METERS = 5.0

    /** A row counts from this length on: the trees of one block, between two side streets. */
    const val MIN_ROW_METERS = 50.0

    /** A row stands alone: other trees within [MAX_OFFSET_METERS] of it, per tree in it, at most. */
    const val MAX_CROWD = 0.25

    /** The sharpest turn from one tree to the next. */
    const val MAX_TURN_DEGREES = 20.0

    /** Trees around a row within this distance decide whether it lines a street. */
    const val AREA_RADIUS_METERS = 35.0

    /**
     * How evenly the trees around a row spread in all directions, from 0 (a line) to 1 (a
     * disc). Above this, the row runs through a park or a wood.
     */
    const val MAX_ROUNDNESS = 0.5

    /** Rows along the two sides of a street stand at most this far apart. */
    const val MERGE_DISTANCE_METERS = 30.0

    /** A row goes on across a side street up to this wide … */
    const val MAX_CROSSING_METERS = 40.0

    /** … in line: the ends that face each other at most this far off the other's line. */
    const val MAX_IN_LINE_OFFSET_METERS = 10.0

    /** A longer stretch is cut into equal parts, so its midpoint stays near what is passed. */
    const val MAX_STRETCH_METERS = 400.0

    /** Most of the trees whose species is known share it: it names the stretch. */
    const val SAME_SPECIES_SHARE = 0.8

    /**
     * The stretches among [trees]. [credit] names the source of a tree; a stretch takes the
     * source of most of its trees, and one whose trees have none is left out.
     */
    fun find(trees: List<TreePoint>, credit: (TreePoint) -> Attribution?): List<Candidate> {
        if (trees.size < 2) return emptyList()
        val frame = LocalFrame(LatLon(trees.sumOf { it.position.lat } / trees.size, trees.sumOf { it.position.lon } / trees.size))
        val sorted = trees.sortedBy { it.id }
        val points = sorted.map { frame.point(it.position) }
        val rows = Rows(points, Grid(points, MAX_GAP_METERS)).find()
        return merge(rows, points)
            .filter { it.length >= MIN_LENGTH_METERS }
            .flatMap { split(it, points) }
            .mapNotNull { stretch -> stretch.toCandidate(sorted, frame, credit) }
    }

    /**
     * The botanical name in [raw], without a cultivar in quotes or a name in brackets:
     * `Tilia cordata 'Greenspire' (common name)` is `Tilia cordata`. Null if nothing is left.
     */
    internal fun speciesName(raw: String): String? = raw.replace(NOT_THE_SPECIES, " ").replace(SPACES, " ").trim().ifEmpty { null }

    /** A run of trees along a line: [axis] at length 1 through [center], from [from] to [to] along it. */
    private class Stretch(val trees: List<Int>, val center: Vec, val axis: Vec, val from: Double, val to: Double) {
        val length: Double get() = to - from

        fun point(along: Double): Vec = center + axis * along

        fun along(p: Vec): Double = (p - center) dot axis

        /** How far [p] is off the line. */
        fun off(p: Vec): Double = abs(axis cross (p - center))

        fun toCandidate(trees: List<TreePoint>, frame: LocalFrame, credit: (TreePoint) -> Attribution?): Candidate? {
            val members = this.trees.map { trees[it] }
            val attribution = members.mapNotNull(credit).groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return null
            // Cultivars of one species are one kind; the commonest spelling names it.
            val species = members.mapNotNull { tree -> tree.species?.let(::speciesName) }
            val kind = species.groupBy { it.lowercase() }.values.maxByOrNull { it.size }
            val named = kind
                ?.takeIf { species.size * 2 >= members.size && it.size >= SAME_SPECIES_SHARE * species.size }
                ?.groupingBy { it }?.eachCount()?.maxByOrNull { it.value }?.key
            val start = frame.latLon(center + axis * from)
            val end = frame.latLon(center + axis * to)
            val middle = frame.latLon(center + axis * ((from + to) / 2))
            return Candidate(
                poi = Poi(
                    id = "$ID_PREFIX${members.minOf { it.id }}",
                    category = Category.Tree,
                    position = middle,
                    attribution = attribution,
                    text = named?.let { Text(it) },
                ),
                ends = start to end,
            )
        }
    }

    /**
     * Rows of one street are one stretch. Two at a time, each pair checked against the line of
     * all the trees merged so far, so a chain of almost parallel rows cannot drift around a corner.
     */
    private fun merge(rows: List<List<Int>>, points: List<Vec>): List<Stretch> {
        val groups = rows.mapTo(mutableListOf()) { line(it, points) }
        do {
            var merged = false
            var i = 0
            while (i < groups.size) {
                var j = i + 1
                while (j < groups.size) {
                    if (oneStreet(groups[i], groups[j])) {
                        groups[i] = line(groups[i].trees + groups[j].trees, points)
                        groups.removeAt(j)
                        merged = true
                        // The grown group may now meet one it passed.
                        j = i + 1
                    } else {
                        j++
                    }
                }
                i++
            }
        } while (merged)
        return groups
    }

    /** The straight line that fits [trees] best, from the first to the last tree along it. */
    private fun line(trees: List<Int>, points: List<Vec>): Stretch {
        val members = trees.map { points[it] }
        val (center, axis, _) = principal(members)
        val along = members.map { (it - center) dot axis }
        return Stretch(trees, center, axis, along.min(), along.max())
    }

    /**
     * True if [a] and [b] line one street, about parallel: on its two sides, close and side by
     * side for half the shorter; or one after the other in line, across a side street.
     */
    private fun oneStreet(a: Stretch, b: Stretch): Boolean {
        val angle = Math.toDegrees(abs(atan2(a.axis cross b.axis, a.axis dot b.axis)))
        if (minOf(angle, 180 - angle) > MAX_PARALLEL_DEGREES) return false
        val bFirst = b.point(b.from)
        val bLast = b.point(b.to)
        val from = minOf(a.along(bFirst), a.along(bLast))
        val to = maxOf(a.along(bFirst), a.along(bLast))
        val overlap = minOf(a.to, to) - maxOf(a.from, from)
        if (a.off(b.center) <= MERGE_DISTANCE_METERS && overlap >= OVERLAP_SHARE * minOf(a.length, to - from)) return true
        // In line: the ends that face each other.
        val after = from + to > a.from + a.to
        val aEnd = a.point(if (after) a.to else a.from)
        val bEnd = if ((a.along(bFirst) < a.along(bLast)) == after) bFirst else bLast
        return (aEnd - bEnd).length <= MAX_CROSSING_METERS &&
            a.off(bEnd) <= MAX_IN_LINE_OFFSET_METERS &&
            b.off(aEnd) <= MAX_IN_LINE_OFFSET_METERS
    }

    /** [stretch] cut into equal parts of at most [MAX_STRETCH_METERS]. */
    private fun split(stretch: Stretch, points: List<Vec>): List<Stretch> {
        val parts = ceil(stretch.length / MAX_STRETCH_METERS).toInt().coerceAtLeast(1)
        if (parts == 1) return listOf(stretch)
        val step = stretch.length / parts
        val byPart = stretch.trees.groupBy { tree ->
            floor((((points[tree] - stretch.center) dot stretch.axis) - stretch.from) / step).toInt().coerceIn(0, parts - 1)
        }
        return (0 until parts).mapNotNull { part ->
            val members = byPart[part] ?: return@mapNotNull null
            Stretch(members, stretch.center, stretch.axis, stretch.from + part * step, stretch.from + (part + 1) * step)
        }
    }

    private const val ID_PREFIX = "trees:"

    /** Rows of one street run within this angle of each other. */
    private const val MAX_PARALLEL_DEGREES = 15.0

    /** … and side by side for at least this share of the shorter one. */
    private const val OVERLAP_SHARE = 0.5

    /** Fewer trees around a point say nothing about the shape they make. */
    internal const val MIN_AREA_TREES = 5

    private val NOT_THE_SPECIES = Regex("""\([^)]*\)|\[[^\]]*]|'[^']*'|‘[^’]*’|"[^"]*"|“[^”]*”""")
    private val SPACES = Regex("""\s+""")
}

/**
 * Rows of trees: chains grown from every tree that stands in a line with its neighbors, cut
 * where they bend, kept if they look planted.
 */
private class Rows(private val points: List<Vec>, private val grid: Grid) {
    private val used = BooleanArray(points.size)
    private val maxTurn = Math.toRadians(TreeStretches.MAX_TURN_DEGREES)

    fun find(): List<List<Int>> {
        val rows = mutableListOf<List<Int>>()
        for (seed in points.indices) {
            if (used[seed]) continue
            val heading = heading(seed) ?: continue
            val inChain = hashSetOf(seed)
            val forward = grow(seed, heading, inChain)
            val backward = grow(seed, -heading, inChain)
            for (row in straight(backward.asReversed() + seed + forward)) {
                if (accept(row)) {
                    row.forEach { used[it] = true }
                    rows += row
                }
            }
        }
        return rows
    }

    /**
     * [chain] cut where it bends, until each piece keeps within [TreeStretches.MAX_BEND_METERS]
     * of the line between its ends (Douglas–Peucker); the tree in the bend ends the first piece.
     */
    private fun straight(chain: List<Int>): List<List<Int>> {
        if (chain.size < 3) return listOf(chain)
        val first = points[chain.first()]
        val last = points[chain.last()]
        var bend = -1
        var furthest = TreeStretches.MAX_BEND_METERS
        for (i in 1 until chain.size - 1) {
            val off = offLine(first, last, points[chain[i]])
            if (off > furthest) {
                bend = i
                furthest = off
            }
        }
        if (bend < 0) return listOf(chain)
        return straight(chain.subList(0, bend + 1)) + straight(chain.subList(bend + 1, chain.size))
    }

    /** The axis and roundness of the trees around [tree], or null if there are too few to tell. */
    private fun shape(tree: Int): Pair<Vec, Double>? {
        val around = grid.within(points[tree], TreeStretches.AREA_RADIUS_METERS).map { points[it] }
        if (around.size < TreeStretches.MIN_AREA_TREES) return null
        val (_, axis, roundness) = principal(around)
        return axis to roundness
    }

    /** The direction of the line [tree] stands in, or null if its neighbors make no line. */
    private fun heading(tree: Int): Vec? = shape(tree)?.takeIf { it.second <= TreeStretches.MAX_ROUNDNESS }?.first

    /** The trees ahead of [from] in [direction], nearest first, as long as they keep to a line. */
    private fun grow(from: Int, direction: Vec, inChain: MutableSet<Int>): List<Int> {
        val out = mutableListOf<Int>()
        var at = from
        var heading = direction
        while (true) {
            var next = -1
            var nextAhead = Double.MAX_VALUE
            var nextOff = Double.MAX_VALUE
            for (j in grid.within(points[at], TreeStretches.MAX_GAP_METERS)) {
                if (used[j] || j in inChain) continue
                val d = points[j] - points[at]
                val ahead = d dot heading
                val off = abs(d cross heading)
                if (ahead < MIN_STEP_METERS || off > TreeStretches.MAX_OFFSET_METERS || atan2(off, ahead) > maxTurn) continue
                if (ahead < nextAhead || (ahead == nextAhead && off < nextOff)) {
                    next = j
                    nextAhead = ahead
                    nextOff = off
                }
            }
            if (next < 0) return out
            heading = (heading * (1 - SMOOTHING) + (points[next] - points[at]).unit() * SMOOTHING).unit()
            inChain += next
            out += next
            at = next
        }
    }

    private fun accept(row: List<Int>): Boolean {
        if (row.size < 3) return false
        val length = row.zipWithNext { a, b -> (points[b] - points[a]).length }.sum()
        if (length < TreeStretches.MIN_ROW_METERS || length / (row.size - 1) > TreeStretches.MAX_SPACING_METERS) return false
        val wiggle = sqrt((1 until row.size - 1).sumOf { i -> offLine(points[row[i - 1]], points[row[i + 1]], points[row[i]]).let { it * it } } / (row.size - 2))
        if (wiggle > TreeStretches.MAX_WIGGLE_METERS) return false
        val members = row.toHashSet()
        val crowd = row.flatMapTo(hashSetOf()) { grid.within(points[it], TreeStretches.MAX_OFFSET_METERS) }.count { it !in members }
        if (crowd > TreeStretches.MAX_CROWD * row.size) return false
        // Through a park, the trees around the row spread every way. Near the ends of a row
        // there may be too few trees to tell; those samples do not count.
        val shapes = row.indices.filter { it % SAMPLE_EVERY == 0 }.mapNotNull { shape(row[it]) }
        val round = shapes.count { it.second > TreeStretches.MAX_ROUNDNESS }
        return round * 2 <= shapes.size
    }

    /** How far [p] stands off the line through [a] and [b]. */
    private fun offLine(a: Vec, b: Vec, p: Vec): Double {
        val ab = b - a
        val length = ab.length
        return if (length == 0.0) (p - a).length else abs(ab cross (p - a)) / length
    }

    private companion object {
        const val MIN_STEP_METERS = 1.0

        /** How much each step turns the heading: follows a curve, ignores a tree out of line. */
        const val SMOOTHING = 0.3

        const val SAMPLE_EVERY = 4
    }
}

/** A hash grid for neighbor lookups. */
private class Grid(private val points: List<Vec>, private val cell: Double) {
    private val cells: Map<Long, List<Int>> = points.indices.groupBy { key(points[it]) }

    private fun key(p: Vec): Long = key(floor(p.x / cell).toLong(), floor(p.y / cell).toLong())

    private fun key(cx: Long, cy: Long): Long = (cx shl 32) xor (cy and 0xffffffffL)

    /** The points within [radius] of [p], [p]'s own included. */
    fun within(p: Vec, radius: Double): List<Int> {
        val reach = ceil(radius / cell).toLong()
        val cx = floor(p.x / cell).toLong()
        val cy = floor(p.y / cell).toLong()
        val out = mutableListOf<Int>()
        for (x in cx - reach..cx + reach) {
            for (y in cy - reach..cy + reach) {
                cells[key(x, y)]?.forEach { if ((points[it] - p).length <= radius) out += it }
            }
        }
        return out
    }
}

/**
 * The principal axis of [points] (center, axis at length 1) and their roundness: the smaller
 * spread over the larger, 0 for a line, 1 for a disc.
 */
private fun principal(points: List<Vec>): Triple<Vec, Vec, Double> {
    val center = Vec(points.sumOf { it.x } / points.size, points.sumOf { it.y } / points.size)
    var xx = 0.0
    var xy = 0.0
    var yy = 0.0
    for (p in points) {
        val d = p - center
        xx += d.x * d.x
        xy += d.x * d.y
        yy += d.y * d.y
    }
    // Eigenvalues of the 2×2 covariance; the axis is the eigenvector of the larger one.
    val trace = xx + yy
    val gap = sqrt(((xx - yy) / 2).let { it * it } + xy * xy)
    val large = trace / 2 + gap
    val small = trace / 2 - gap
    val angle = 0.5 * atan2(2 * xy, xx - yy)
    val axis = Vec(cos(angle), sin(angle))
    val roundness = if (large <= 0.0) 1.0 else (small / large).coerceIn(0.0, 1.0)
    return Triple(center, axis, roundness)
}
