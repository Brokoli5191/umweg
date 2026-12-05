package app.brokoli5191.umweg.core.wander.nav

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import app.brokoli5191.umweg.core.wander.route.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the banner shows at the start of a route. */
class ShownManeuverTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))
    private fun at(x: Double) = frame.latLon(Vec(x, 0.0))

    private val depart = Maneuver(ManeuverKind.Depart, "Walk east.", 400.0, 320.0, pathIndex = 0)
    private val left = Maneuver(ManeuverKind.Left, "Turn left.", 400.0, 320.0, pathIndex = 1)
    private val arrive = Maneuver(ManeuverKind.Arrive, "You have arrived.", 0.0, 0.0, pathIndex = 2)

    /** East for 400 m to the turn, 400 m on to the end. */
    private val route = Route(listOf(at(0.0), at(400.0), at(800.0)), 800.0, 640.0, listOf(depart, left, arrive))

    /** The tracker's view of a walker [along] meters on, the turn [ahead] meters off. */
    private fun progress(along: Double, ahead: Double = 400.0 - along) =
        RouteProgress(along, 0.0, 800.0 - along, 640.0 - along * 0.8, UpcomingManeuver(1, left, ahead), arrived = false)

    @Test
    fun theStartInstructionStaysUpForTheFirst30MetersWithTheDistanceToTheTurn() {
        val shown = progress(along = 5.0).shownOn(route)
        assertEquals(0, shown?.index)
        assertEquals(depart, shown?.maneuver)
        assertEquals(395.0, shown?.distanceMeters ?: 0.0, 1e-9)
        assertEquals(depart, progress(along = 29.0).shownOn(route)?.maneuver)
    }

    @Test
    fun after30MetersTheNextManeuverTakesOver() {
        assertEquals(left, progress(along = 30.0).shownOn(route)?.maneuver)
        assertEquals(left, progress(along = 200.0).shownOn(route)?.maneuver)
    }

    @Test
    fun aTurnWithin100MetersOfTheStartTakesOverAtOnce() {
        assertEquals(left, progress(along = 5.0, ahead = 100.0).shownOn(route)?.maneuver)
        assertEquals(left, progress(along = 0.0, ahead = 40.0).shownOn(route)?.maneuver)
        // More than 100 m: the start instruction.
        assertEquals(depart, progress(along = 5.0, ahead = 100.5).shownOn(route)?.maneuver)
    }

    @Test
    fun withoutADepartManeuverOrANextOneNothingChanges() {
        val noDepart = route.copy(maneuvers = listOf(left, arrive))
        val near = progress(along = 5.0)
        assertEquals(near.next, near.shownOn(noDepart))
        val last = near.copy(next = null)
        assertNull(last.shownOn(route))
    }

    @Test
    fun theDepartManeuverItselfIsNotChanged() {
        val first = progress(along = 0.0).copy(next = UpcomingManeuver(0, depart, 0.0))
        assertEquals(first.next, first.shownOn(route))
    }
}
