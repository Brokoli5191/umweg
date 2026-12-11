package app.brokoli5191.umweg.core.data.cache

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CellsTest {
    private fun block(rows: Int, columns: Int): Cells.Block {
        val cells = Cells.covering(BoundingBox(48.2001, 16.3701, 48.2001 + 0.01 * (rows - 1), 16.3701 + 0.01 * (columns - 1)))
        return Cells.Block(Cells.bounds(cells), cells)
    }

    @Test
    fun splitsInPartsThatAreTheBlocksCellsExactlyOnce() {
        val whole = block(6, 6)
        for (parts in listOf(1, 2, 4, 5, 8, 9, 20, 100)) {
            val split = Cells.split(whole, parts)
            assertEquals("parts $parts", whole.cells.sorted(), split.flatMap { it.cells }.sorted())
            assertTrue("parts $parts", split.size >= 4)
            split.forEach { part -> assertEquals(Cells.bounds(part.cells), part.box) }
        }
    }

    @Test
    fun theNumberOfPartsFollowsTheCountUpToTheCells() {
        val whole = block(6, 6)
        assertEquals(4, Cells.split(whole, 4).size)
        // 5 to 9 parts: a grid of 3 × 3, blocks of 2 × 2 cells.
        assertEquals(9, Cells.split(whole, 8).size)
        assertTrue(Cells.split(whole, 8).all { it.cells.size == 4 })
        assertEquals(36, Cells.split(whole, 1000).size)
        // A long block is cut along its long side only as far as it goes.
        assertEquals(6, Cells.split(block(1, 6), 36).size)
        assertEquals(1, Cells.split(block(1, 1), 4).size)
    }

    @Test
    fun aBlockIsCutIntoAtLeastTheAskedPartsAsAlignedRectangles() {
        val whole = block(6, 6)
        for (parts in 10..25) {
            val split = Cells.split(whole, parts)
            assertTrue("parts $parts: ${split.size}", split.size >= parts)
            assertEquals(whole.cells.sorted(), split.flatMap { it.cells }.sorted())
            split.forEach { part ->
                assertEquals(Cells.bounds(part.cells), part.box)
                val rows = part.cells.map { it / 36_000L }.distinct()
                val columns = part.cells.map { it % 36_000L }.distinct()
                assertEquals(rows.size * columns.size, part.cells.size)
                assertEquals(rows.max() - rows.min() + 1, rows.size.toLong())
                assertEquals(columns.max() - columns.min() + 1, columns.size.toLong())
            }
        }
    }

    @Test
    fun aSingleRowOrColumnAndMorePartsThanCells() {
        for (whole in listOf(block(1, 7), block(7, 1))) {
            val split = Cells.split(whole, 4)
            assertEquals(2, split.size)
            assertEquals(whole.cells.sorted(), split.flatMap { it.cells }.sorted())
            val many = Cells.split(whole, 100)
            assertEquals(7, many.size)
            assertTrue(many.all { it.cells.size == 1 })
        }
        assertEquals(1, Cells.split(block(1, 1), 50).size)
        assertTrue(Cells.split(block(3, 2), 1000).all { it.cells.size == 1 })
    }

    @Test
    fun quartersAreCutInHalfBothWays() {
        val quarters = Cells.quarters(block(3, 3))
        assertEquals(listOf(4, 2, 2, 1), quarters.map { it.cells.size })
    }

    /** The cells of [block] less those for which [drop] says so, by their row and column within it. */
    private fun without(block: Cells.Block, drop: (row: Int, column: Int) -> Boolean): List<Long> {
        val rows = block.cells.map { it / 36_000L }.distinct().sorted()
        val columns = block.cells.map { it % 36_000L }.distinct().sorted()
        return block.cells.filterNot { drop(rows.indexOf(it / 36_000L), columns.indexOf(it % 36_000L)) }
    }

    private fun Cells.Block.isRectangle(): Boolean {
        val rows = cells.map { it / 36_000L }.distinct()
        val columns = cells.map { it % 36_000L }.distinct()
        return rows.size * columns.size == cells.size && Cells.bounds(cells) == box
    }

    @Test
    fun cellsThatFillTheirSquaresMakeOneRectangleEach() {
        val area = block(8, 13)
        val squares = Cells.squares(area.cells, 6)
        // 6 + 2 rows, 6 + 6 + 1 columns: the squares the cache always asked for.
        assertEquals(listOf(36, 36, 6, 12, 12, 2), squares.map { it.whole.cells.size })
        assertEquals(area.cells.sorted(), squares.flatMap { it.whole.cells }.sorted())
        assertTrue(squares.all { it.rectangles == listOf(it.whole) && it.whole.isRectangle() })
    }

    @Test
    fun aRingAroundFreshCellsIsFourRectanglesInTheWholeSquare() {
        // A detour that grows asks for a ring of cells around those it has.
        val area = block(6, 6)
        val ring = without(area) { row, column -> row in 1..4 && column in 1..4 }
        val square = Cells.squares(ring, 6).single()
        assertEquals(area, square.whole)
        assertEquals(ring.sorted(), square.rectangles.flatMap { it.cells }.sorted())
        assertTrue(square.rectangles.all { it.isRectangle() })
        // The bottom row, the two sides, the top row.
        assertEquals(listOf(6, 4, 4, 6), square.rectangles.map { it.cells.size })
    }

    @Test
    fun anLShapeIsTwoRectangles() {
        val area = block(4, 4)
        val shape = without(area) { row, column -> row >= 2 && column >= 2 }
        val square = Cells.squares(shape, 6).single()
        assertEquals(area, square.whole)
        assertEquals(listOf(8, 4), square.rectangles.map { it.cells.size })
        assertEquals(shape.sorted(), square.rectangles.flatMap { it.cells }.sorted())
        assertTrue(square.rectangles.all { it.isRectangle() })
    }

    @Test
    fun aRowWithAGapIsOneRectangleARunEach() {
        // One run per row and gap: a square with fresh cells inside a row needs more rectangles than rows.
        val area = block(2, 5)
        val gaps = without(area) { _, column -> column == 1 || column == 3 }
        val square = Cells.squares(gaps, 6).single()
        assertEquals(listOf(2, 2, 2), square.rectangles.map { it.cells.size })
    }
}
