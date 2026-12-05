package app.brokoli5191.umweg.core.data.cache

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * A fixed grid of 0.01° cells (about 1.1 km north to south). The cache remembers per cell and
 * source when it was fetched, so a new corridor only asks for the cells it lacks.
 */
internal object Cells {
    const val SIZE_DEGREES = 0.01

    /** The cell of a static file that covers everything. */
    const val WHOLE = -1L

    private const val COLUMNS = 36_000L

    fun of(row: Long, column: Long): Long = row * COLUMNS + column

    fun row(lat: Double): Long = floor((lat + 90.0) / SIZE_DEGREES).toLong()

    fun column(lon: Double): Long = floor((lon + 180.0) / SIZE_DEGREES).toLong()

    /** Every cell [box] touches. */
    fun covering(box: BoundingBox): List<Long> {
        val rows = row(box.south)..row(box.north)
        val columns = column(box.west)..column(box.east)
        return rows.flatMap { r -> columns.map { c -> of(r, c) } }
    }

    /** The grid-aligned box around [cells]. */
    fun bounds(cells: Collection<Long>): BoundingBox {
        val rows = cells.map { it / COLUMNS }
        val columns = cells.map { it % COLUMNS }
        return BoundingBox(
            south = rows.min() * SIZE_DEGREES - 90.0,
            west = columns.min() * SIZE_DEGREES - 180.0,
            north = (rows.max() + 1) * SIZE_DEGREES - 90.0,
            east = (columns.max() + 1) * SIZE_DEGREES - 180.0,
        )
    }

    /** A grid-aligned rectangle of cells, fetched with one request. */
    data class Block(val box: BoundingBox, val cells: List<Long>)

    /** [block] cut in half both ways: up to four blocks, each at least one cell. */
    fun quarters(block: Block): List<Block> = split(block, 4)

    /**
     * [block] cut into at least [parts] blocks of about the same number of cells, as far as it
     * has cells: each side is cut into ceil(sqrt([parts])) runs of rows or columns (at most one
     * per row or column), so the blocks form a grid. Never fewer than the quarters.
     */
    fun split(block: Block, parts: Int): List<Block> {
        val rows = block.cells.map { it / COLUMNS }.distinct().sorted()
        val columns = block.cells.map { it % COLUMNS }.distinct().sorted()
        val k = ceil(sqrt(parts.coerceAtLeast(4).toDouble())).toInt()
        return runs(rows, k).flatMap { r ->
            runs(columns, k).map { c ->
                val all = r.flatMap { row -> c.map { column -> of(row, column) } }
                Block(bounds(all), all)
            }
        }
    }

    /** [lines] cut into min([k], size) runs of about the same length: line `i` goes to run `i * k / size`. */
    private fun runs(lines: List<Long>, k: Int): List<List<Long>> {
        val count = minOf(k, lines.size)
        return lines.withIndex().groupBy({ it.index * count / lines.size }, { it.value }).values.toList()
    }

    /**
     * [cells] grouped into rectangles of at most [maxCells] × [maxCells]; rectangles without any
     * of [cells] are left out. A rectangle may hold cells that are still fresh; they are fetched
     * again with it.
     */
    fun blocks(cells: Collection<Long>, maxCells: Int): List<Block> {
        if (cells.isEmpty()) return emptyList()
        val wanted = cells.toSet()
        val rows = cells.map { it / COLUMNS }
        val columns = cells.map { it % COLUMNS }
        return (rows.min()..rows.max()).chunked(maxCells).flatMap { r ->
            (columns.min()..columns.max()).chunked(maxCells).mapNotNull { c ->
                val all = r.flatMap { row -> c.map { column -> of(row, column) } }
                if (all.none { it in wanted }) null else Block(bounds(all), all)
            }
        }
    }
}
