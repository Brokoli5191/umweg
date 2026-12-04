package app.brokoli5191.umweg.core.design.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class InkTrackTest {
    private fun track(curl: Float) = InkTrack(width = WIDTH, turns = 4, curl = curl, jitter = JITTER, seed = 7)

    @Test
    fun almostStraightAtZero() {
        val points = track(0f).points(400)
        assertTrue(points.all { abs(it.y) <= JITTER + 0.001f })
        assertTrue(points.zipWithNext().all { (a, b) -> b.x > a.x })
    }

    @Test
    fun endsOnTheCenterLine() {
        for (curl in listOf(0f, 0.3f, 1f)) {
            val track = track(curl)
            assertEquals(0f, track.at(0f).x, 0.001f)
            assertEquals(WIDTH, track.at(1f).x, 0.001f)
            assertTrue(abs(track.at(0f).y) <= JITTER && abs(track.at(1f).y) <= JITTER)
        }
    }

    @Test
    fun wavesBelowTheCuspAndLoopsAbove() {
        fun loops(curl: Float) = track(curl).points(800).zipWithNext().any { (a, b) -> b.x < a.x }
        assertTrue(!loops(InkTrack.CUSP_CURL - 0.05f))
        assertTrue(loops(1f))
    }

    @Test
    fun curlsMoreAsItIsPulled() {
        fun height(curl: Float) = track(curl).points(400).let { p -> p.maxOf { it.y } - p.minOf { it.y } }
        val heights = listOf(0f, 0.1875f, 0.375f, 0.625f, 1f).map(::height)
        assertTrue("$heights", heights.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun outOfRangePullIsClamped() {
        assertEquals(track(1f).at(0.5f), track(1.2f).at(0.5f))
        assertEquals(track(0.5f).at(1f), track(0.5f).at(1.1f))
    }

    private companion object {
        const val WIDTH = 300f
        const val JITTER = 0.6f
    }
}
