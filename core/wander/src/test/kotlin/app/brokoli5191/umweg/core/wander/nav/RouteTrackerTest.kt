package app.brokoli5191.umweg.core.wander.nav

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import app.brokoli5191.umweg.core.wander.route.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTrackerTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))
    private fun at(x: Double, y: Double) = frame.latLon(Vec(x, y))

    private fun maneuver(kind: ManeuverKind, pathIndex: Int) = Maneuver(kind, kind.name, 0.0, 0.0, pathIndex)

    private fun route(vararg points: Pair<Double, Double>, lengthMeters: Double, kinds: List<ManeuverKind>) = Route(
        path = points.map { (x, y) -> at(x, y) },
        lengthMeters = lengthMeters,
        durationSeconds = lengthMeters / 1.25,
        maneuvers = kinds.mapIndexed { i, kind -> maneuver(kind, i) },
    )

    @Test
    fun followsTheWalkAndCountsDownToTheNextManeuver() {
        // The router counts 330 m for a path 300 m long: what is left is a share of its figures.
        val route = route(
            0.0 to 0.0, 100.0 to 0.0, 100.0 to 100.0, 200.0 to 100.0,
            lengthMeters = 330.0,
            kinds = listOf(ManeuverKind.Depart, ManeuverKind.Left, ManeuverKind.Right, ManeuverKind.Arrive),
        )
        val tracker = RouteTracker(route)
        assertEquals(300.0, tracker.pathMeters, 0.5)

        val start = tracker.update(at(0.0, 0.0))
        assertEquals(1, start.next?.index)
        assertEquals(100.0, start.next!!.distanceMeters, 0.5)

        val walking = tracker.update(at(50.0, 3.0))
        assertEquals(50.0, walking.alongMeters, 0.5)
        assertEquals(3.0, walking.offMeters, 0.1)
        assertTrue(walking.onRoute)
        assertEquals(275.0, walking.remainingMeters, 0.5)
        assertEquals(220.0, walking.remainingSeconds, 0.5)
        assertEquals(ManeuverKind.Left, walking.next?.maneuver?.kind)
        assertEquals(50.0, walking.next!!.distanceMeters, 0.5)
        assertFalse(walking.arrived)

        val turned = tracker.update(at(100.0, 20.0))
        assertEquals(120.0, turned.alongMeters, 0.5)
        assertEquals(ManeuverKind.Right, turned.next?.maneuver?.kind)
        assertEquals(80.0, turned.next!!.distanceMeters, 0.5)

        val there = tracker.update(at(185.0, 100.0))
        assertTrue(there.arrived)
        assertEquals(ManeuverKind.Arrive, there.next?.maneuver?.kind)
        assertEquals(16.5, there.remainingMeters, 0.5)
        assertNull(tracker.update(at(200.0, 100.0)).next)
    }

    @Test
    fun aStreetWalkedOutAndBackIsFollowedPassByPass() {
        // Out to a stop at the end of a dead end, and back.
        val route = route(
            0.0 to 0.0, 100.0 to 0.0, 100.0 to 60.0, 100.0 to 0.0, 200.0 to 0.0,
            lengthMeters = 320.0,
            kinds = listOf(ManeuverKind.Depart, ManeuverKind.Left, ManeuverKind.UTurn, ManeuverKind.Left, ManeuverKind.Arrive),
        )
        val tracker = RouteTracker(route)
        val walk = listOf(
            (0.0 to 0.0) to 0.0,
            (50.0 to 0.0) to 50.0,
            (95.0 to 0.0) to 95.0,
            (100.0 to 10.0) to 110.0,
            (100.0 to 25.0) to 125.0,
            (100.0 to 40.0) to 140.0,
            // The walker has seen it and turns 20 m before the end: the way back.
            (100.0 to 32.0) to 188.0,
            (100.0 to 20.0) to 200.0,
            (100.0 to 5.0) to 215.0,
            (130.0 to 0.0) to 250.0,
        )
        for ((point, along) in walk) {
            val progress = tracker.update(at(point.first, point.second))
            assertEquals("at $point", along, progress.alongMeters, 0.5)
        }
        assertEquals(4, tracker.update(at(140.0, 0.0)).next?.index)
    }

    @Test
    fun aWalkerWhoSkipsAheadIsFoundFurtherOn() {
        // Up one street and down the next; the walker crosses straight over instead.
        val route = route(
            0.0 to 0.0, 0.0 to 300.0, 50.0 to 300.0, 50.0 to 0.0, 300.0 to 0.0,
            lengthMeters = 900.0,
            kinds = listOf(ManeuverKind.Depart, ManeuverKind.Right, ManeuverKind.Right, ManeuverKind.Left, ManeuverKind.Arrive),
        )
        val tracker = RouteTracker(route)
        tracker.update(at(0.0, 0.0))
        val across = tracker.update(at(50.0, 10.0))
        assertEquals(640.0, across.alongMeters, 0.5)
        assertTrue(across.onRoute)
        assertEquals(3, across.next?.index)
        assertEquals(10.0, across.next!!.distanceMeters, 0.5)
    }

    @Test
    fun offTheRouteTheDistanceFromItIsKnown() {
        val tracker = RouteTracker(route(0.0 to 0.0, 500.0 to 0.0, lengthMeters = 500.0, kinds = listOf(ManeuverKind.Depart, ManeuverKind.Arrive)))
        tracker.update(at(0.0, 0.0))
        val off = tracker.update(at(100.0, 45.0))
        assertEquals(100.0, off.alongMeters, 0.5)
        assertEquals(45.0, off.offMeters, 0.1)
        assertFalse(off.onRoute)
        assertFalse(off.arrived)
    }

    /** A straight route 800 m long with a point every 25 m, from Depart to Arrive. */
    private fun denseRoute() = Route(
        path = (0..32).map { at(it * 25.0, 0.0) },
        lengthMeters = 800.0,
        durationSeconds = 640.0,
        maneuvers = listOf(maneuver(ManeuverKind.Depart, 0), maneuver(ManeuverKind.Arrive, 32)),
    )

    private fun RouteTracker.walkTo(meters: Int) {
        for (m in 0..meters step 25) update(at(m.toDouble(), 0.0))
    }

    @Test
    fun aCoarseFixAtTheEndIsNotKept() {
        val tracker = RouteTracker(denseRoute())
        tracker.walkTo(600)
        // A 120 m fix lands at the end, where it is dropped by the caller.
        val coarse = tracker.update(at(795.0, 0.0), allowJump = false, mayArrive = false)
        assertTrue(coarse.arrived)
        // The next poor fix is matched where the walker is, not near the end.
        val next = tracker.update(at(610.0, 0.0), allowJump = false)
        assertEquals(610.0, next.alongMeters, 1.0)
        assertFalse(next.arrived)
    }

    @Test
    fun aCoarseFixPastTheEndDoesNotUseUpTheArrival() {
        val tracker = RouteTracker(denseRoute())
        tracker.walkTo(700)
        assertTrue(tracker.update(at(810.0, 0.0), allowJump = false, mayArrive = false).arrived)
        val approaching = tracker.update(at(790.0, 0.0))
        assertEquals(ManeuverKind.Arrive, approaching.next?.maneuver?.kind)
        assertEquals(10.0, approaching.next!!.distanceMeters, 1.0)
    }

    @Test
    fun aCoarseFixBeyondTheEndIsAtTheEndButNotKept() {
        val tracker = RouteTracker(denseRoute())
        tracker.walkTo(650)
        val coarse = tracker.update(at(850.0, 0.0), allowJump = false, mayArrive = false)
        assertTrue(coarse.atEnd)
        assertFalse(coarse.arrived)
        // A good fix behind it is matched where it is, not at the start of a window moved to the end.
        val next = tracker.update(at(760.0, 0.0))
        assertEquals(760.0, next.alongMeters, 1.0)
        assertEquals(ManeuverKind.Arrive, next.next?.maneuver?.kind)
        assertEquals(40.0, next.next!!.distanceMeters, 1.0)
    }

    @Test
    fun aGoodFixBesideTheEndIsNotKeptEither() {
        val tracker = RouteTracker(denseRoute())
        tracker.walkTo(650)
        // 40 m beside the end: at the end but not on the route, so no arrival, and the walk stays where it was.
        val beside = tracker.update(at(800.0, 40.0), mayArrive = true)
        assertTrue(beside.atEnd)
        assertFalse(beside.arrived)
        val next = tracker.update(at(700.0, 0.0), allowJump = false)
        assertEquals(700.0, next.alongMeters, 1.0)
        assertEquals(ManeuverKind.Arrive, next.next?.maneuver?.kind)
        assertEquals(100.0, next.next!!.distanceMeters, 1.0)
    }
}
