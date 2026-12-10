package app.brokoli5191.umweg.core.design.map

import kotlin.math.hypot
import kotlin.math.log2
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Whether a fit is flown or the camera stays (see [movesHardly]): in a 1000 × 2000 px view, with
 * 8 px of leeway. The fit takes what is at one point of the view to another and zooms around it.
 */
class MovesHardlyTest {
    private val width = 1_000f
    private val height = 2_000f
    private val middleX = 500f
    private val middleY = 1_000f

    /** How far the corners are from the middle of the view. */
    private val corner = hypot(middleX, middleY).toDouble()

    private fun hardly(fromX: Float, fromY: Float, toX: Float, toY: Float, zoomChange: Double = 0.0) =
        movesHardly(width, height, fromX, fromY, toX, toY, zoomChange, stillPx = 8f)

    /** The zoom that moves a point [distance] px from its center by [px]. */
    private fun zoomMoving(px: Double, distance: Double = corner) = log2(1 + px / distance)

    @Test
    fun aCameraWhereTheFitWouldPutItStays() {
        assertTrue(hardly(middleX, middleY, middleX, middleY))
    }

    @Test
    fun aShiftUpToTheLeewayStaysAndALongerOneIsFlown() {
        // 7.8 px, then 8.5 px.
        assertTrue(hardly(middleX, middleY, middleX + 6, middleY + 5))
        assertFalse(hardly(middleX, middleY, middleX + 6, middleY + 6))
    }

    @Test
    fun aZoomIsMeasuredAtTheCornersWhereItMovesTheMapMost() {
        assertTrue(hardly(middleX, middleY, middleX, middleY, zoomMoving(7.0)))
        assertFalse(hardly(middleX, middleY, middleX, middleY, zoomMoving(9.0)))
        // Out as well as in: the corners come 6.96 px and 8.93 px nearer.
        assertTrue(hardly(middleX, middleY, middleX, middleY, -zoomMoving(7.0)))
        assertFalse(hardly(middleX, middleY, middleX, middleY, -zoomMoving(9.0)))
    }

    @Test
    fun aZoomAroundAPointNearAnEdgeMovesTheFarCornerMost() {
        // Hardly seen around the middle, twice that around the top left, where the far corner is twice as far.
        val zoom = zoomMoving(6.0)
        assertTrue(hardly(middleX, middleY, middleX, middleY, zoom))
        assertFalse(hardly(0f, 0f, 0f, 0f, zoom))
    }

    @Test
    fun aShiftAndAZoomAddUpWhereTheyMoveTheSameWay() {
        // Each alone moves no point more than 5 px; together the bottom right corner moves 8.5 px.
        assertTrue(hardly(middleX, middleY, middleX + 5, middleY))
        assertTrue(hardly(middleX, middleY, middleX, middleY, zoomMoving(5.0)))
        assertFalse(hardly(middleX, middleY, middleX + 5, middleY, zoomMoving(5.0)))
    }
}
