package app.brokoli5191.umweg.core.design.shape

import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class HandDrawnOutlineTest {
    private val size = Size(240f, 56f)

    @Test
    fun sameSeedDrawsTheSameLine() {
        assertEquals(points(seed = 3), points(seed = 3))
        assertNotEquals(points(seed = 3), points(seed = 4))
    }

    @Test
    fun staysInsideTheBounds() {
        for (seed in 0 until 50) {
            for (p in points(seed)) {
                assertTrue("seed $seed: $p", p.x >= INSET - 0.01f && p.x <= size.width - INSET + 0.01f)
                assertTrue("seed $seed: $p", p.y >= INSET - 0.01f && p.y <= size.height - INSET + 0.01f)
            }
        }
    }

    @Test
    fun wobblesButStaysSmooth() {
        val points = points(seed = 11)
        val steps = points.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }
        // Evenly sampled: no gaps or jumps along the outline.
        assertTrue(steps.max() < 3f * steps.min())
    }

    @Test
    fun closedOutlineRepeatsNoPoint() {
        val points = points(seed = 5)
        assertEquals(points.size, points.toSet().size)
    }

    @Test
    fun overshootRunsPastTheStart() {
        val closed = points(seed = 5)
        val open = handDrawnPillPoints(size, WOBBLE, INSET, seed = 5, overshoot = 0.05f)
        assertTrue(open.size > closed.size)
        assertEquals(closed.first(), open.first())
    }

    private fun points(seed: Int) = handDrawnPillPoints(size, WOBBLE, INSET, seed, overshoot = 0f)

    private companion object {
        const val WOBBLE = 2f
        const val INSET = 1f
    }
}
