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
    fun quartersAreCutInHalfBothWays() {
        val quarters = Cells.quarters(block(3, 3))
        assertEquals(listOf(4, 2, 2, 1), quarters.map { it.cells.size })
    }
}
