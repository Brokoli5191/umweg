package app.brokoli5191.umweg.core.wander.nav

import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.plan.Candidate
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The announcer, the passing and off-route checks, and the extra-time countdown. */
class NavigationRulesTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))
    private fun at(x: Double, y: Double) = frame.latLon(Vec(x, y))

    private fun place(id: String, position: LatLon, ends: Pair<LatLon, LatLon>? = null) =
        Candidate(Poi(id, Category.Art, position, Attribution(SourceKind.OpenStreetMap, "ODbL")), ends)

    @Test
    fun aManeuverIsAnnouncedAt100AndAt30Meters() {
        val turn = Maneuver(ManeuverKind.Left, "turn left", 0.0, 0.0, 5)
        fun ahead(index: Int, meters: Double) = UpcomingManeuver(index, turn, meters)
        val announcer = Announcer()

        assertNull(announcer.update(ahead(1, 250.0)))
        assertEquals(100.0, announcer.update(ahead(1, 98.0))?.thresholdMeters)
        assertNull(announcer.update(ahead(1, 60.0)))
        assertEquals(30.0, announcer.update(ahead(1, 29.0))?.thresholdMeters)
        assertNull(announcer.update(ahead(1, 5.0)))
        // A fix that falls back does not announce the same maneuver again.
        assertNull(announcer.update(ahead(1, 50.0)))
        // The next one is close already: announced once, for the nearer threshold.
        assertEquals(30.0, announcer.update(ahead(2, 20.0))?.thresholdMeters)
        assertNull(announcer.update(ahead(2, 10.0)))
        assertNull(announcer.update(null))
    }

    @Test
    fun aStopIsPassedFrom40MetersUntil70() {
        val fountain = place("fountain", at(100.0, 0.0))
        // A tree-lined stretch: near along its whole length, not only at its middle.
        val avenue = place("avenue", at(360.0, 10.0), ends = at(260.0, 10.0) to at(460.0, 10.0))
        val detector = PassingDetector(listOf(fountain, avenue))

        assertEquals(Passing(emptyList(), emptyList()), detector.update(at(0.0, 0.0)))
        assertEquals(Passing(listOf(fountain), listOf(fountain)), detector.update(at(65.0, 0.0)))
        assertEquals(Passing(emptyList(), listOf(fountain)), detector.update(at(160.0, 0.0)))
        assertEquals(Passing(emptyList(), emptyList()), detector.update(at(175.0, 0.0)))
        assertEquals(Passing(listOf(avenue), listOf(avenue)), detector.update(at(310.0, 0.0)))
        // Back at the fountain: near again, but reached only once.
        assertEquals(Passing(emptyList(), listOf(fountain)), detector.update(at(110.0, 0.0)))

        detector.setStops(listOf(avenue))
        assertEquals(Passing(emptyList(), emptyList()), detector.update(at(110.0, 0.0)))
    }

    @Test
    fun aPoorFixLeavesAStopOnlyOnceItsCircleIsBeyondTheExitDistance() {
        val fountain = place("fountain", at(100.0, 0.0))
        val detector = PassingDetector(listOf(fountain))
        assertEquals(listOf(fountain), detector.update(at(100.0, 0.0), accuracyMeters = 10.0).near)

        // 150 m away with a 100 m circle: the nearest the walker can be is 50 m, so the stop stays.
        assertEquals(listOf(fountain), detector.update(at(250.0, 0.0), accuracyMeters = 100.0).near)
        // 200 m away with a 100 m circle: at least 100 m, beyond 70 m, so it goes.
        assertEquals(emptyList<Candidate>(), detector.update(at(300.0, 0.0), accuracyMeters = 100.0).near)
        // A poor fix at the stop does not bring it back.
        assertEquals(Passing(emptyList(), emptyList()), detector.update(at(100.0, 0.0), accuracyMeters = 100.0))
    }

    @Test
    fun aFixOf35MetersReachesAStopButOneOf45DoesNot() {
        val fountain = place("fountain", at(100.0, 0.0))
        assertEquals(Passing(emptyList(), emptyList()), PassingDetector(listOf(fountain)).update(at(100.0, 10.0), accuracyMeters = 45.0))
        assertEquals(listOf(fountain), PassingDetector(listOf(fountain)).update(at(100.0, 10.0), accuracyMeters = 35.0).reached)
        assertTrue(PassingDetector.canReach(null))
        assertTrue(PassingDetector.canReach(PassingDetector.ENTER_METERS))
        assertFalse(PassingDetector.canReach(PassingDetector.ENTER_METERS + 1))
    }

    @Test
    fun aReRouteFollowsTenSecondsOffTheRoute() {
        val detector = OffRouteDetector()
        assertFalse(detector.update(35.0, 8.0, 0))
        assertFalse(detector.update(40.0, 8.0, 9_999))
        assertTrue(detector.update(40.0, 8.0, 10_000))
        // Then the wait starts again.
        assertFalse(detector.update(40.0, 8.0, 11_000))
        // Back on the route, it starts over.
        assertFalse(detector.update(10.0, 8.0, 12_000))
        assertFalse(detector.update(40.0, 8.0, 13_000))
        assertFalse(detector.update(40.0, 8.0, 22_999))
        assertTrue(detector.update(40.0, 8.0, 23_000))
        // A fix too poor to tell starts nothing.
        assertFalse(detector.update(40.0, 50.0, 30_000))
        assertFalse(detector.update(40.0, 50.0, 45_000))
    }

    @Test
    fun theExtraTimeCountsDownAsTheDetourIsWalked() {
        // The direct walk: 1000 s for 1000 m as the crow flies.
        val countdown = ExtraCountdown(at(0.0, 0.0), at(1000.0, 0.0), baselineSeconds = 1000.0)
        assertEquals(300.0, countdown.update(at(0.0, 0.0), remainingSeconds = 1300.0), 0.5)
        assertEquals(193.8, countdown.update(at(300.0, 400.0), remainingSeconds = 1000.0), 0.5)
        assertEquals(187.7, countdown.update(at(600.0, 100.0), remainingSeconds = 600.0), 0.5)
        // A slower stretch makes the walk longer, not the count.
        assertEquals(187.7, countdown.update(at(600.0, 100.0), remainingSeconds = 700.0), 0.5)
        assertEquals(0.0, countdown.update(at(1000.0, 0.0), remainingSeconds = 0.0), 0.0)
    }
}
