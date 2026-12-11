package app.brokoli5191.umweg.core.wander.plan

import app.brokoli5191.umweg.core.wander.geo.BoundingBox
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.LocalFrame
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.geo.Vec
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.geo.lengthMeters
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.ParkArea
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The budget loop with a router that walks straight lines times [FakeRouter.factor]. */
class WanderPlannerTest {
    private val frame = LocalFrame(LatLon(48.2, 16.37))
    private fun at(x: Double, y: Double) = frame.latLon(Vec(x, y))

    private val start = at(0.0, 0.0)
    private val end = at(1000.0, 0.0)

    /** The direct walk: streets 25 % longer than the straight line, at 1.25 m/s. */
    private val baseline = Route(listOf(start, end), lengthMeters = 1_250.0, durationSeconds = 1_000.0, maneuvers = emptyList())

    private val router = FakeRouter()

    /**
     * The fake router walks straight lines and adds nothing for a waypoint, and neither does the
     * estimate here, so the tests count the planner's arithmetic to the meter.
     * [aStopsWayFromTheStreetAndBackIsCountedBeforeTheRouterIsAsked] counts what a waypoint adds.
     */
    private val planner = WanderPlanner(router, waypointMeters = 0.0)
    private val scores = mutableMapOf<String, Double>()
    private val score: (Poi) -> Double = { scores[it.id] ?: 1.0 }

    private fun place(id: String, x: Double, y: Double, score: Double = 1.0): Candidate {
        scores[id] = score
        return Candidate(Poi(id, Category.Art, at(x, y), Attribution(SourceKind.OpenStreetMap, "ODbL"), name = id))
    }

    private suspend fun plan(detour: Double, vararg candidates: Candidate) =
        planner.plan(start, end, baseline, detour, candidates.toList(), score)

    /** A memorial plaque as Overpass maps it: Historic, without a group. */
    private fun plaque(id: String, x: Double, y: Double, score: Double = 1.0): Candidate =
        place(id, x, y, score).let { it.copy(poi = it.poi.copy(category = Category.Historic)) }

    private fun stone(id: String, x: Double, y: Double, score: Double = 5.0, group: String = "stolperstein|hauptstrasse|1"): Candidate {
        scores[id] = score
        return Candidate(Poi(id, Category.Historic, at(x, y), Attribution(SourceKind.OpenStreetMap, "ODbL"), group = group))
    }

    /**
     * A park [id] with its ground, a ring through points in meters, and its place in the middle of
     * the ground's bounding box, as Overpass gives it.
     */
    private fun park(id: String, vararg ring: Pair<Double, Double>, score: Double = 0.7): Candidate {
        scores[id] = score
        val points = (ring.toList() + ring.first()).map { (x, y) -> at(x, y) }
        val box = checkNotNull(BoundingBox.around(points))
        val middle = LatLon((box.south + box.north) / 2, (box.west + box.east) / 2)
        return Candidate(Poi(id, Category.Park, middle, Attribution(SourceKind.OpenStreetMap, "ODbL"), name = id, park = ParkArea(listOf(Polyline.encode(points)))))
    }

    /** An L of arms 60 m wide beside the way, the middle of its bounding box outside it. */
    private fun lPark() = park("park", 450.0 to 60.0, 650.0 to 60.0, 650.0 to 120.0, 510.0 to 120.0, 510.0 to 260.0, 450.0 to 260.0)

    /** Eight places worth more than a park, on the way: without a park kept, they are the stops. */
    private fun onTheWay() = (1..8).map { place("p$it", it * 100.0, 5.0, score = 2.0) }

    /**
     * A router that reaches each stop off the street and turns there adds 75 m a waypoint, about
     * what Valhalla adds. Counted in the estimate ([WanderPlanner.WAYPOINT_METERS]), the walk gets
     * the stops whose way there and back still fits, and the router's first walk fits.
     */
    @Test
    fun aStopsWayFromTheStreetAndBackIsCountedBeforeTheRouterIsAsked() = runTest {
        router.extraMeters = { waypoints -> 75.0 * (waypoints.size - 2) }
        val places = (1..6).map { place("p$it", it * 140.0, 60.0) }
        val plan = WanderPlanner(router).plan(start, end, baseline, 0.3, places, score)

        assertEquals(1, router.requests.size)
        assertEquals(4, plan.stops.size)
        assertTrue(plan.route.durationSeconds <= 1_300.0)
    }

    @Test
    fun aWalkKeepsAStopForAParkAndGoesToItsDeepestPoint() = runTest {
        val park = lPark()
        val ground = checkNotNull(park.poi.park).rings
        assertFalse(Parks.contains(ground, park.poi.position))
        val plan = plan(0.3, *(onTheWay() + park).toTypedArray())

        assertEquals(WanderPlanner.MAX_STOPS, plan.stops.size)
        val stop = plan.stops.single { it.poi.id == "park" }
        // In the park, as deep as it goes, not at the middle of its bounding box.
        assertTrue(Parks.contains(ground, stop.poi.position))
        assertEquals(checkNotNull(Parks.deepest(ground)).position, stop.poi.position)
        assertTrue(router.requests.single().any { it.position == stop.poi.position })
        assertTrue(plan.route.durationSeconds <= 1_300.0)
        // Without a detour the direct walk, as before: the park is not on it.
        val direct = plan(0.0, *(onTheWay() + park).toTypedArray())
        assertFalse(direct.isDetour)
        assertTrue(direct.stops.none { it.poi.id == "park" })
    }

    @Test
    fun aParkLessThan25MetersDeepIsNotKept() = runTest {
        // 40 m wide: 20 m deep.
        val narrow = park("park", 480.0 to 60.0, 520.0 to 60.0, 520.0 to 160.0, 480.0 to 160.0)
        assertEquals(onTheWay().map { it.poi.id }.toSet(), plan(0.3, *(onTheWay() + narrow).toTypedArray()).stops.map { it.poi.id }.toSet())
    }

    @Test
    fun aParkThatTakesMoreThanHalfTheAllowanceIsNotKept() = runTest {
        // Its middle is 300 m off the way: about 208 m of the 375 m a 30 % detour allows.
        val far = park("park", 450.0 to 250.0, 550.0 to 250.0, 550.0 to 350.0, 450.0 to 350.0)
        assertEquals(onTheWay().map { it.poi.id }.toSet(), plan(0.3, *(onTheWay() + far).toTypedArray()).stops.map { it.poi.id }.toSet())
        // At 80 % it takes less than half.
        assertTrue(plan(0.8, *(onTheWay() + far).toTypedArray()).stops.any { it.poi.id == "park" })
    }

    @Test
    fun theKeptParkIsTheLastStopDropped() = runTest {
        val park = lPark()
        val places = listOf(place("a", 200.0, 40.0, score = 2.0), place("b", 400.0, -40.0, score = 2.0), place("c", 750.0, 40.0, score = 2.0))
        // Every walk through more than one stop is far longer than it looks.
        router.extraMeters = { waypoints -> if (waypoints.size > 3) 2_000.0 else 0.0 }
        val plan = plan(0.3, *(places + park).toTypedArray())
        assertEquals(listOf("park"), plan.stops.map { it.poi.id })
        assertNotEquals(park.poi.position, plan.stops.single().poi.position)
    }

    /**
     * A kept park the router reaches only by a long way round (a walled park with one gate): the
     * other stops go first and then the park, and the walk is chosen again without it instead of
     * falling back to the direct walk.
     */
    @Test
    fun aKeptParkTheRouterCannotFitMakesWayForTheOtherPlaces() = runTest {
        val places = (1..8).map { place("p$it", it * 100.0 + 50.0, 80.0, score = 2.0) }
        val garden = park("park", 450.0 to 100.0, 550.0 to 100.0, 550.0 to 200.0, 450.0 to 200.0)
        val deepest = checkNotNull(Parks.deepest(checkNotNull(garden.poi.park).rings)).position
        router.extraMeters = { waypoints -> if (waypoints.any { it.position.distanceTo(deepest) < 5.0 }) 2_000.0 else 0.0 }
        val plan = plan(0.3, *(places + garden).toTypedArray())
        assertEquals(places.map { it.poi.id }, plan.stops.map { it.poi.id })
        assertTrue(plan.isDetour)
        // Two rounds with the park, then one without it.
        assertEquals(listOf(10, 3, 10), router.requests.map { it.size })
    }

    /**
     * A park whose place lies in the corridor but whose deepest point does not (a square beyond
     * it, joined to the way by a strip 20 m wide that holds the middle of its bounding box) is
     * visited where its place is, as before parks had their ground.
     */
    @Test
    fun aParkWhoseDeepestPointLiesBeyondTheCorridorIsVisitedAtItsPlace() = runTest {
        val park = park("park", 400.0 to 300.0, 490.0 to 300.0, 490.0 to -150.0, 510.0 to -150.0, 510.0 to 300.0, 600.0 to 300.0, 600.0 to 500.0, 400.0 to 500.0, score = 5.0)
        assertEquals(listOf(park.poi.position), plan(0.15, park).stops.map { it.poi.position })
    }

    @Test
    fun aStumblingStoneIsNeverAStopAtAnyDetour() = runTest {
        // Worth more than the plaque and right at the direct walk, and still no stop.
        val stone = stone("stone", 500.0, 5.0, score = 9.0)
        val bundle = stone("bundle", 600.0, 60.0, score = 9.0)
        val plaque = plaque("plaque", 300.0, 120.0)
        for (detour in listOf(0.0, 0.15, 0.3, 0.5, 0.8)) {
            val plan = plan(detour, stone, bundle, plaque)
            assertTrue("detour $detour", plan.stops.none { it.poi.id == "stone" || it.poi.id == "bundle" })
        }
        assertEquals(listOf("plaque"), plan(0.3, stone, bundle, plaque).stops.map { it.poi.id })
    }

    @Test
    fun aMixedStreetKeepsTheMemorialOfAFormerSynagogueAsAStop() = runTest {
        val onRoute = stone("on route", 400.0, 8.0)
        val off = stone("off route", 700.0, 60.0, group = "stolperstein|nebengasse|4")
        // A memorial that is not a stone has no group.
        val synagogue = plaque("synagogue", 500.0, 150.0)
        val plan = plan(0.3, onRoute, off, synagogue)
        assertEquals(listOf("synagogue"), plan.stops.map { it.poi.id })
        assertEquals(listOf("synagogue"), WanderPlanner.onTheWay(baseline, listOf(onRoute, off, synagogue.copy(poi = synagogue.poi.copy(position = at(500.0, 10.0)))), score, start, end).stops.map { it.poi.id })
    }

    @Test
    fun picksTheBestStopsPerMeterAndOrdersThemAlongTheWay() = runTest {
        val near = place("near", 500.0, 50.0)
        val better = place("better", 300.0, 200.0, score = 2.0)
        // Outside the corridor of a 30 % detour.
        val far = place("far", 500.0, 600.0, score = 3.0)
        val plan = plan(0.3, far, near, better)

        assertEquals(listOf("better", "near"), plan.stops.map { it.poi.id })
        val waypoints = router.requests.single()
        assertEquals(listOf(start, better.poi.position, near.poi.position, end), waypoints.map { it.position })
        assertEquals(listOf(false, true, true, false), waypoints.map { it.passThrough })
        assertTrue(plan.isDetour)
        assertEquals(360.6, plan.stops[0].alongMeters, 1.0)
        assertEquals(610.6, plan.stops[1].alongMeters, 1.0)
        assertEquals(113.1, plan.extraSeconds, 1.0)
        assertSame(baseline, plan.baseline)
    }

    @Test
    fun aWalkOverTheBudgetLosesItsWorstStop() = runTest {
        val near = place("near", 500.0, 50.0)
        val better = place("better", 300.0, 200.0, score = 2.0)
        // A river between: the real walk to "better" is far longer than it looks.
        router.extraMeters = { waypoints -> if (waypoints.any { it.position == better.poi.position }) 600.0 else 0.0 }
        val plan = plan(0.3, near, better)

        assertEquals(listOf("near"), plan.stops.map { it.poi.id })
        // The dropped stop is not tried again.
        assertEquals(2, router.requests.size)
        assertTrue(plan.route.durationSeconds <= 1_300.0)
    }

    @Test
    fun aWalkTooLongDropsAsManyStopsAsItsOwnLengthSays() = runTest {
        val left = place("left", 250.0, 120.0)
        val middle = place("middle", 500.0, 120.0)
        val right = place("right", 750.0, 120.0)
        // The router's detour is nine times the estimate; the direct part is exact.
        router.extraMeters = { waypoints -> 8 * 1.25 * (waypoints.map { it.position }.lengthMeters() - 1_000.0) }
        val plan = plan(0.3, left, middle, right)

        // One retry: the first walk says how many of the three can stay. The old loop dropped
        // one stop per request and needed a third.
        assertEquals(2, router.requests.size)
        assertEquals(listOf("middle"), plan.stops.map { it.poi.id })
        assertTrue(plan.route.durationSeconds <= 1_300.0)
    }

    @Test
    fun aWalkTheRouterCannotFindLosesAStop() = runTest {
        val near = place("near", 500.0, 50.0)
        val better = place("better", 300.0, 200.0, score = 2.0)
        router.failure = { waypoints ->
            RoutingException(RoutingException.Reason.NoRoute, "no path").takeIf { waypoints.any { it.position == better.poi.position } }
        }
        assertEquals(listOf("near"), plan(0.3, near, better).stops.map { it.poi.id })
    }

    @Test
    fun afterThreeDropsTheDirectWalkWithThePlacesOnItIsTheAnswer() = runTest {
        val candidates = arrayOf(
            place("a", 150.0, 10.0),
            place("b", 300.0, -20.0),
            place("c", 450.0, 25.0),
            place("d", 600.0, -10.0),
            place("e", 750.0, 40.0),
        )
        router.failure = { waypoints ->
            RoutingException(RoutingException.Reason.NoRoute, "no path").takeIf { waypoints.size > 2 }
        }
        val plan = plan(0.3, *candidates)

        assertEquals(4, router.requests.size)
        assertSame(baseline, plan.route)
        // "e" is 40 m off the direct walk.
        assertEquals(listOf("a", "b", "c", "d"), plan.stops.map { it.poi.id })
    }

    @Test
    fun aWalkMuchShorterThanAllowedTriesOneMoreStop() = runTest {
        val first = place("first", 500.0, 300.0)
        val second = place("second", 800.0, -200.0)
        // The streets turn out straighter than the estimate assumes.
        router.factor = 1.0
        val plan = plan(0.3, first, second)

        assertEquals(2, router.requests.size)
        assertEquals(listOf("first", "second"), plan.stops.map { it.poi.id })
        assertTrue(plan.route.durationSeconds <= 1_300.0)
    }

    @Test
    fun aRouterThatFailsOnTheExtraStopTryKeepsTheStopsThatFit() = runTest {
        val first = place("first", 500.0, 300.0)
        val second = place("second", 800.0, -200.0)
        router.factor = 1.0
        // Only the second request, the one with the extra stop, fails.
        router.failure = { if (router.requests.size == 2) RoutingException(RoutingException.Reason.Unavailable, "429") else null }
        val plan = plan(0.3, first, second)

        assertEquals(2, router.requests.size)
        // The stop of the first request, the one that fit, is kept; the second one is not.
        val fitted = router.requests.first().filter { it.passThrough }.map { it.position }
        assertEquals(1, plan.stops.size)
        assertEquals(listOf(plan.stops.single().poi.position), fitted)
        assertTrue(plan.isDetour)
    }

    @Test
    fun withoutADetourTheDirectWalkKeepsThePlacesWithin30Meters() = runTest {
        val plan = plan(0.0, place("far", 600.0, 35.0), place("second", 400.0, -25.0), place("first", 200.0, 10.0))
        assertSame(baseline, plan.route)
        assertEquals(listOf("first", "second"), plan.stops.map { it.poi.id })
        assertEquals(200.0, plan.stops[0].alongMeters, 1.0)
        assertEquals(0, router.requests.size)
        assertEquals(0.0, plan.extraSeconds, 0.0)
    }

    @Test
    fun aStretchIsWalkedFromEndToEndInTheWalkingDirection() = runTest {
        scores["trees"] = 1.0
        val stretch = Candidate(
            Poi("trees", Category.Tree, at(500.0, 20.0), Attribution(SourceKind.CityData, "CC BY 4.0")),
            ends = at(600.0, 20.0) to at(400.0, 20.0),
        )
        val plan = plan(0.3, stretch)
        assertEquals(listOf(start, at(400.0, 20.0), at(600.0, 20.0), end), router.requests.single().map { it.position })
        assertEquals(500.5, plan.stops.single().alongMeters, 1.0)
    }

    @Test
    fun placesAtOneSpotAreOneWaypoint() = runTest {
        // Valhalla answered two vias 0.4 m apart with HTTP 500, error 499.
        router.failure = { waypoints ->
            val together = waypoints.zipWithNext().any { (a, b) -> a.position.distanceTo(b.position) < 1.0 }
            if (together) RoutingException(RoutingException.Reason.Unavailable, "leg_shape_index not set for intermediate location") else null
        }
        val plaque = place("plaque", 500.0, 50.0)
        val nextPlaque = place("next plaque", 500.3, 50.2)
        // A plan never picks both (they are one spot); a reroute keeps the stops it was given.
        val plan = planner.reroute(strayed, end, listOf(plaque, nextPlaque), detour = 0.5, score = score)
        assertEquals(setOf("plaque", "next plaque"), plan.stops.map { it.poi.id }.toSet())
        assertEquals(3, router.requests.last().size)
    }

    @Test
    fun noRequestHasMoreLocationsThanTheRouterTakes() = runTest {
        // Like Valhalla on the FOSSGIS servers, which answers error 150 past 10 locations.
        val most = 10
        router.failure = { if (it.size > most) RoutingException(RoutingException.Reason.Unavailable, "Exceeded max locations") else null }
        val points = (1..6).map { place("p$it", it * 100.0 + 50.0, 10.0) }
        val stretches = (1..4).map { i ->
            Candidate(
                Poi("s$i", Category.Tree, at(i * 200.0, 5.0), Attribution(SourceKind.CityData, "CC BY 4.0")),
                ends = at(i * 200.0 - 25, 5.0) to at(i * 200.0 + 25, 5.0),
            )
        }
        // Six places and one stretch fill the eight waypoints; a second stretch would not fit.
        val plan = plan(0.8, *(points + stretches).toTypedArray())
        assertEquals(7, plan.stops.size)
        assertTrue(router.requests.all { it.size <= most })
    }

    @Test
    fun oneRoundOfDropsLeavesTheRouterOneStopToJudge() = runTest {
        val good = (1..7).map { place("g$it", it * 110.0, 30.0) }
        // The stop of the lowest score is the worst; the router's walk to it is far over the estimate.
        val river = place("river", 880.0, 30.0, score = 0.5)
        router.extraMeters = { waypoints -> if (waypoints.any { it.position == river.poi.position }) 20_000.0 else 0.0 }
        val plan = plan(0.8, *(good + river).toTypedArray())

        // The scaled estimate wants all but one gone; the old loop dropped every stop and gave up unasked.
        assertTrue(plan.isDetour)
        assertEquals(1, plan.stops.size)
        assertTrue(plan.route.durationSeconds <= 1_800.0)
        assertEquals(2, router.requests.size)
        assertTrue(router.requests.size <= WanderPlanner.MAX_DROPS + 1)
    }

    @Test
    fun aSingleStopThatNeverFitsEndsInTheDirectWalkWithinTheDropLimit() = runTest {
        val bad = place("bad", 500.0, 40.0)
        router.extraMeters = { waypoints -> if (waypoints.size > 2) 20_000.0 else 0.0 }
        val plan = plan(0.8, bad)
        assertTrue(!plan.isDetour)
        assertEquals(1, router.requests.size)
    }

    @Test
    fun aPlaceWorthNothingIsNoStop() = runTest {
        val worthless = place("worthless", 500.0, 40.0, score = 0.0)
        val good = place("good", 300.0, 40.0)
        assertEquals(listOf("good"), plan(0.8, worthless, good).stops.map { it.poi.id })
        // Alone it is no reason to leave the direct walk.
        router.requests.clear()
        val alone = plan(0.8, worthless)
        assertEquals(0, router.requests.size)
        assertSame(baseline, alone.route)
        assertTrue(alone.stops.isEmpty())
        // Nor is it shown on a walk without a detour, even right on the way.
        val onTheWay = place("on the way", 500.0, 5.0, score = 0.0)
        assertTrue(plan(0.0, onTheWay).stops.isEmpty())
        assertTrue(WanderPlanner.onTheWay(baseline, listOf(onTheWay), score, start, end).stops.isEmpty())
    }

    @Test
    fun placesAtTheEndsAreNoStopsAndNothingToVisitIsTheDirectWalk() = runTest {
        val plan = plan(0.3, place("start", 10.0, 5.0), place("end", 995.0, 0.0))
        assertEquals(0, router.requests.size)
        assertSame(baseline, plan.route)
        assertTrue(plan.stops.isEmpty())
    }

    @Test
    fun theDirectWalkLeavesOutPlacesAtTheEndsLikeAPlannedDetourDoes() = runTest {
        val atStart = place("fountain at start", 10.0, 5.0)
        val atEnd = place("fountain at end", 980.0, 0.0)
        val between = place("between", 500.0, 5.0)
        val candidates = listOf(atStart, atEnd, between)
        // Without a detour, and the fallback of a detour that did not fit, give the same stops.
        assertEquals(listOf("between"), plan(0.0, *candidates.toTypedArray()).stops.map { it.poi.id })
        assertEquals(listOf("between"), WanderPlanner.onTheWay(baseline, candidates, score, start, end).stops.map { it.poi.id })
        router.failure = { RoutingException(RoutingException.Reason.NoRoute, "no way") }
        assertEquals(listOf("between"), plan(0.3, *candidates.toTypedArray()).stops.map { it.poi.id })
    }

    @Test
    fun anUnreachableRouterIsAnError() = runTest {
        router.failure = { RoutingException(RoutingException.Reason.Unavailable, "offline") }
        val error = runCatching { plan(0.3, place("near", 500.0, 50.0)) }.exceptionOrNull()
        assertTrue(error is RoutingException && error.reason == RoutingException.Reason.Unavailable)
    }

    /** Where the walker left the route, south of it. */
    private val strayed = at(400.0, -150.0)

    @Test
    fun aRerouteFromOffTheRouteKeepsTheStopsAheadThatFit() = runTest {
        val ahead = place("ahead", 700.0, 60.0)
        val plan = planner.reroute(strayed, end, listOf(ahead), detour = 0.3, score = score)

        assertEquals(listOf(listOf(strayed, end), listOf(strayed, ahead.poi.position, end)), router.requests.map { r -> r.map { it.position } })
        assertEquals(listOf(strayed, end), plan.baseline.path)
        assertEquals(listOf("ahead"), plan.stops.map { it.poi.id })
        assertSame(ahead, plan.stops.single().candidate)
        assertTrue(plan.route.durationSeconds <= plan.baseline.durationSeconds * 1.3)
    }

    @Test
    fun aRerouteDropsTheWorstStopThatNoLongerFits() = runTest {
        val ahead = place("ahead", 700.0, 60.0)
        val behind = place("behind", 700.0, -400.0, score = 0.5)
        val plan = planner.reroute(strayed, end, listOf(ahead, behind), detour = 0.3, score = score)

        assertEquals(3, router.requests.size)
        assertEquals(listOf(strayed, behind.poi.position, ahead.poi.position, end), router.requests[1].map { it.position })
        assertEquals(listOf("ahead"), plan.stops.map { it.poi.id })
    }

    @Test
    fun aRerouteWithNoStopsLeftIsTheDirectWalk() = runTest {
        val plan = planner.reroute(strayed, end, emptyList(), detour = 0.3, score = score)
        assertEquals(1, router.requests.size)
        assertSame(plan.baseline, plan.route)
        assertTrue(plan.stops.isEmpty())
    }

    /** The ground of a park closed for the walk, a ring through points in meters. */
    private fun closedGround(vararg ring: Pair<Double, Double>) =
        ParkArea(listOf(Polyline.encode((ring.toList() + ring.first()).map { (x, y) -> at(x, y) })), "closed")

    /** On the way to the stop the walk runs 108 m through a closed park: it is asked once more, around it. */
    @Test
    fun aWalkThroughAClosedParkIsAskedForAgainAroundIt() = runTest {
        val stop = place("stop", 500.0, 200.0)
        val ground = closedGround(200.0 to 40.0, 300.0 to 40.0, 300.0 to 140.0, 200.0 to 140.0)
        val plan = planner.plan(start, end, baseline, 0.3, listOf(stop), score, closed = listOf(ground))

        assertEquals(2, router.requests.size)
        assertEquals(router.requests[0], router.requests[1])
        assertEquals(listOf(emptyList(), ground.rings), router.avoided)
        assertEquals(listOf("stop"), plan.stops.map { it.poi.id })
        // The walk around it.
        assertEquals(FakeRouter.AROUND * 1.25 * plan.route.path.lengthMeters(), plan.route.lengthMeters, 1e-6)
        assertSame(baseline, plan.baseline)
    }

    /** By day, and on a walk past the park, nothing more is asked. */
    @Test
    fun aWalkPastClosedParksOrWithoutThemIsAskedForOnce() = runTest {
        val stop = place("stop", 500.0, 200.0)
        planner.plan(start, end, baseline, 0.3, listOf(stop), score)
        val past = closedGround(200.0 to -40.0, 300.0 to -40.0, 300.0 to -140.0, 200.0 to -140.0)
        planner.plan(start, end, baseline, 0.3, listOf(stop), score, closed = listOf(past))
        assertEquals(2, router.requests.size)
        assertTrue(router.avoided.all { it.isEmpty() })
    }

    /** Where the router finds no way around the park, or fails, the walk through it stays. */
    @Test
    fun aWalkTheRouterCannotTakeAroundAClosedParkStays() = runTest {
        val stop = place("stop", 500.0, 200.0)
        val ground = closedGround(200.0 to 40.0, 300.0 to 40.0, 300.0 to 140.0, 200.0 to 140.0)
        for (reason in RoutingException.Reason.entries) {
            router.aroundFailure = RoutingException(reason, "no way around")
            val plan = planner.plan(start, end, baseline, 0.3, listOf(stop), score, closed = listOf(ground))
            assertEquals(1.25 * plan.route.path.lengthMeters(), plan.route.lengthMeters, 1e-6)
            assertEquals(listOf("stop"), plan.stops.map { it.poi.id })
        }
    }

    /** Planned again on the way, the direct walk and the walk through the stops keep out of the plan's closed parks. */
    @Test
    fun aRerouteKeepsOutOfTheClosedParksToo() = runTest {
        val ahead = place("ahead", 700.0, 60.0)
        // South of the way, where the direct walk from the walker runs.
        val ground = closedGround(600.0 to -120.0, 700.0 to -120.0, 700.0 to -60.0, 600.0 to -60.0)
        val plan = planner.reroute(strayed, end, listOf(ahead), detour = 0.3, score = score, closed = listOf(ground))

        assertEquals(listOf(listOf(strayed, end), listOf(strayed, end), listOf(strayed, ahead.poi.position, end)), router.requests.map { r -> r.map { it.position } })
        assertEquals(listOf(emptyList(), ground.rings, emptyList()), router.avoided)
        assertEquals(FakeRouter.AROUND * 1.25 * strayed.distanceTo(end), plan.baseline.lengthMeters, 1e-6)
        assertEquals(listOf("ahead"), plan.stops.map { it.poi.id })
    }

    /**
     * Around the closed park the walk through both stops would take longer than the budget
     * (1,305 s of 1,300): the worse stop goes, and the walk through the other is asked for
     * again, around the park.
     */
    @Test
    fun aWalkAroundAClosedParkThatIsTooLongLosesAStop() = runTest {
        val a = place("a", 500.0, 200.0)
        val b = place("b", 700.0, 300.0, score = 0.5)
        val ground = closedGround(200.0 to 40.0, 300.0 to 40.0, 300.0 to 140.0, 200.0 to 140.0)
        val plan = planner.plan(start, end, baseline, 0.3, listOf(a, b), score, closed = listOf(ground))

        assertEquals(listOf("a"), plan.stops.map { it.poi.id })
        assertTrue(plan.route.durationSeconds <= 1_300.0)
        val both = listOf(start, a.poi.position, b.poi.position, end)
        val one = listOf(start, a.poi.position, end)
        assertEquals(listOf(both, both, one, one), router.requests.map { r -> r.map { it.position } })
        assertEquals(listOf(emptyList(), ground.rings, emptyList(), ground.rings), router.avoided)
        // The walk around the park.
        assertEquals(FakeRouter.AROUND * 1.25 * one.lengthMeters(), plan.route.lengthMeters, 1e-6)
    }

    /** Where the walk around does not fit with a stop fewer either, the walk through the park stays: it fits. */
    @Test
    fun aWalkAroundAClosedParkThatNeverFitsLeavesTheWalkThroughIt() = runTest {
        router.aroundExtraMeters = 500.0
        val a = place("a", 500.0, 200.0)
        val b = place("b", 700.0, 300.0, score = 0.5)
        val ground = closedGround(200.0 to 40.0, 300.0 to 40.0, 300.0 to 140.0, 200.0 to 140.0)
        val plan = planner.plan(start, end, baseline, 0.3, listOf(a, b), score, closed = listOf(ground))

        assertEquals(listOf("a", "b"), plan.stops.map { it.poi.id })
        assertEquals(1.25 * plan.route.path.lengthMeters(), plan.route.lengthMeters, 1e-6)
        // The walk through both, around the park, and the walk through one, around the park: two requests more.
        assertEquals(listOf(emptyList(), ground.rings, emptyList(), ground.rings), router.avoided)
    }

    /** On the way, too, a walk around a closed park that would take longer than the budget loses its worst stop. */
    @Test
    fun aRerouteAroundAClosedParkThatIsTooLongLosesAStop() = runTest {
        val x = place("x", 600.0, 0.0)
        val y = place("y", 800.0, 150.0, score = 0.5)
        // On the way from the walker to x, but not on the direct walk from the walker.
        val ground = closedGround(460.0 to -100.0, 540.0 to -100.0, 540.0 to -30.0, 460.0 to -30.0)
        val plan = planner.reroute(strayed, end, listOf(x, y), detour = 0.3, score = score, closed = listOf(ground))

        assertEquals(listOf("x"), plan.stops.map { it.poi.id })
        assertTrue(plan.route.durationSeconds <= plan.baseline.durationSeconds * 1.3)
        assertEquals(listOf(emptyList(), emptyList(), ground.rings, emptyList(), ground.rings), router.avoided)
    }

    private class FakeRouter : Router {
        var factor = 1.25
        var extraMeters: (List<Waypoint>) -> Double = { 0.0 }

        /** What a walk around rings adds beyond [AROUND]. */
        var aroundExtraMeters = 0.0
        var failure: (List<Waypoint>) -> RoutingException? = { null }
        val requests = mutableListOf<List<Waypoint>>()

        /** The rings each request kept out of, in step with [requests]. */
        val avoided = mutableListOf<List<List<LatLon>>>()

        /** The failure of a request that keeps out of rings. */
        var aroundFailure: RoutingException? = null

        override suspend fun route(waypoints: List<Waypoint>): Route = route(waypoints, emptyList())

        override suspend fun route(waypoints: List<Waypoint>, avoid: List<List<LatLon>>): Route {
            requests += waypoints
            avoided.add(avoid)
            failure(waypoints)?.let { throw it }
            if (avoid.isNotEmpty()) aroundFailure?.let { throw it }
            val path = waypoints.map { it.position }
            val length = (factor * path.lengthMeters() + extraMeters(waypoints)) * (if (avoid.isEmpty()) 1.0 else AROUND) +
                (if (avoid.isEmpty()) 0.0 else aroundExtraMeters)
            return Route(path, length, length / SPEED, emptyList())
        }

        companion object {
            const val SPEED = 1.25

            /** How much longer the walk around a park is than the one through it. */
            const val AROUND = 1.1
        }
    }
}
