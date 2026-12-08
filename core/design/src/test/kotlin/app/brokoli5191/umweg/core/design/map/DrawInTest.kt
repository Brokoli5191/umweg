package app.brokoli5191.umweg.core.design.map

import app.brokoli5191.umweg.core.design.glyph.Glyph
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.lengthMeters
import kotlin.math.cos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How a route and its glyphs come onto the map, over time and with the system's animations off. */
class DrawInTest {
    private val start = LatLon(48.2, 16.37)

    /** [meters] north of [start], and [east] meters east. */
    private fun at(meters: Double, east: Double = 0.0) =
        LatLon(start.lat + meters / 111_195.0, start.lon + east / (111_195.0 * cos(Math.toRadians(start.lat))))

    /** A straight route north from [start], [meters] long, with a point every 10 m. */
    private fun north(meters: Double): List<LatLon> = List((meters / 10).toInt() + 1) { i -> at(i * 10.0) }

    private fun stop(id: String, position: LatLon) = MapStop(id, position, Glyph.CatArt, id)

    @Test
    fun thePenTakesALittleLongerForALongerWalkBetweenOneAndTwoSeconds() {
        assertEquals(1_000f, penMillis(0.0))
        assertEquals(1_000f, penMillis(2_000.0))
        assertEquals(1_300f, penMillis(4_000.0), 0.01f)
        assertEquals(1_600f, penMillis(6_000.0), 0.01f)
        assertEquals(2_000f, penMillis(9_000.0))
        assertEquals(2_000f, penMillis(40_000.0))
        val times = (0..20).map { penMillis(it * 500.0) }
        assertEquals(times.sorted(), times)
    }

    @Test
    fun thePenGoesFromTheStartToTheDestinationSlowAtBothEnds() {
        val pen = 1_200f
        assertEquals(0f, penFraction(0f, pen))
        assertEquals(0.5f, penFraction(pen / 2, pen), 1e-6f)
        assertEquals(1f, penFraction(pen, pen))
        assertEquals(1f, penFraction(3 * pen, pen))
        val drawn = (0..120).map { penFraction(it * 10f, pen) }
        assertEquals(drawn.sorted(), drawn)
        // It sets down softly and slows into the flag: the first and the last tenth of the time
        // draw less than a quarter of what the tenth in the middle draws.
        val middle = penFraction(0.55f * pen, pen) - penFraction(0.45f * pen, pen)
        assertTrue(penFraction(0.1f * pen, pen) < middle / 4)
        assertTrue(1f - penFraction(0.9f * pen, pen) < middle / 4)
    }

    @Test
    fun theReachTimeIsWhenThePenGetsThere() {
        val pen = 1_500f
        for (fraction in listOf(0f, 0.1f, 0.25f, 0.5f, 0.77f, 1f)) {
            assertEquals(fraction, penFraction(penReachMillis(fraction, pen), pen), 1e-4f)
        }
        assertEquals(0f, penReachMillis(0f, pen))
        assertEquals(pen, penReachMillis(1f, pen), 1e-3f)
    }

    @Test
    fun aPlaceIsReachedWhereTheRouteFirstComesNearIt() {
        val route = north(1_000.0)
        val beside = at(250.0, east = 10.0)
        val fractions = alongFractions(route, listOf(route.first(), route.last(), beside))
        assertEquals(0f, fractions[0], 1e-4f)
        assertEquals(1f, fractions[1], 1e-4f)
        // Where it passes nearest, not where it first comes within reach.
        assertEquals(0.25f, fractions[2], 1e-4f)
        // There and back along one street: on the way there.
        assertEquals(0.125f, alongFractions(route + route.reversed().drop(1), listOf(beside)).single(), 0.001f)
        // A route without length has every place at its start.
        assertEquals(listOf(0f), alongFractions(listOf(start, start), listOf(beside)))
        assertEquals(listOf(0f), alongFractions(emptyList(), listOf(beside)))
    }

    @Test
    fun eachStopPopsInWhenThePenReachesItNotOnATimer() {
        val route = north(2_000.0)
        val quarter = stop("quarter", at(500.0, east = 8.0))
        val stops = listOf(stop("end", route.last()), quarter, stop("start", route.first()))
        val drawIn = PenDrawIn(route, stops, animate = true)
        val pen = penMillis(route.lengthMeters())
        val atQuarter = penReachMillis(alongFractions(route, listOf(quarter.position)).single(), pen)
        assertEquals(penReachMillis(0.25f, pen), atQuarter, 1f)

        // Before the pen sets down there is no line; the stop at the start begins to pop (at size 0).
        val first = drawIn.frame(0f)
        assertEquals(0f, first.reveal)
        assertEquals(mapOf("start" to 0f), first.pops)
        // Not drawn until the line reaches it, then from size 0, halfway, settled.
        assertFalse("quarter" in drawIn.frame(atQuarter - 5f).pops)
        val reached = drawIn.frame(atQuarter)
        assertEquals(0.25f, reached.reveal, 0.005f)
        assertEquals(0f, reached.pops.getValue("quarter"))
        assertEquals(0.5f, drawIn.frame(atQuarter + PopMillis / 2f).pops.getValue("quarter"), 1e-4f)
        assertEquals(1f, drawIn.frame(atQuarter + 2 * PopMillis).pops.getValue("quarter"))
        // The destination's stop pops as the line arrives; the draw-in ends once it has settled.
        assertFalse("end" in drawIn.frame(pen - 20f).pops)
        assertEquals(pen + PopMillis, drawIn.totalMillis, 0.01f)
        assertFalse(drawIn.frame(drawIn.totalMillis - 1f).done)
        val last = drawIn.frame(drawIn.totalMillis)
        assertTrue(last.done)
        assertEquals(1f, last.reveal)
        assertEquals(mapOf("end" to 1f, "quarter" to 1f, "start" to 1f), last.pops)
    }

    @Test
    fun withAnimationsOffTheRouteAndItsGlyphsAreThereAtOnce() {
        val route = north(1_500.0)
        val stops = listOf(stop("a", at(300.0)), stop("b", at(1_400.0)))
        val first = PenDrawIn(route, stops, animate = false).frame(0f)
        assertTrue(first.done)
        // The whole line, not a part of it.
        assertTrue(revealStop(first.reveal) > 1f)
        // Every glyph at its full size and upright.
        assertEquals(setOf("a", "b"), first.pops.keys)
        assertTrue(first.pops.values.all { popScale(it) == 1f && popWobble(it) == 0f })

        // The walk's draw-in too.
        assertTrue(revealStop(revealFraction(0f, animate = false)) > 1f)
        for (order in listOf(0, 3, 30)) {
            assertEquals(1f, popScale(staggeredPop(0f, order, animate = false)))
            assertEquals(0f, popWobble(staggeredPop(0f, order, animate = false)))
        }
    }

    @Test
    fun theWalksDrawInKeepsItsTiming() {
        assertEquals(0f, revealFraction(0f))
        assertEquals(1f, revealFraction(RevealMillis.toFloat()))
        // Ease-out: more than half drawn at half the time.
        assertTrue(revealFraction(RevealMillis / 2f) > 0.6f)
        // New stops one after another, 70 ms apart, the 13th and later with the 12th.
        assertEquals(0f, staggeredPop(0f, 0))
        assertEquals(0f, staggeredPop(PopStaggerMillis.toFloat(), 1))
        assertEquals(staggeredPop(800f, PopStaggerLimit), staggeredPop(800f, PopStaggerLimit + 9))
        assertEquals(PopMillis, staggerMillis(1))
        assertEquals(PopMillis + 4 * PopStaggerMillis, staggerMillis(5))
        assertEquals(PopMillis + PopStaggerLimit * PopStaggerMillis, staggerMillis(40))
        assertEquals(1f, staggeredPop(staggerMillis(5).toFloat(), 4))
    }
}
