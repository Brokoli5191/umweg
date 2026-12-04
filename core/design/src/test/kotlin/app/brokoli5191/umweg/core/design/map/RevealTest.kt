package app.brokoli5191.umweg.core.design.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RevealTest {
    @Test
    fun theTransparentPartStartsAtTheFraction() {
        assertEquals(0f, revealStop(0f))
        assertEquals(0.4f, revealStop(0.4f))
        assertEquals(0f, revealStop(-0.1f))
    }

    @Test
    fun aCompleteRevealShowsTheWholeLine() {
        // line-progress never exceeds 1, so nothing is cut off, not even the last pixel.
        assertTrue(revealStop(1f) > 1f)
        assertTrue(revealStop(1.2f) > 1f)
    }
}
