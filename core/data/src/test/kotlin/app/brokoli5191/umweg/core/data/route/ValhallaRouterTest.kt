package app.brokoli5191.umweg.core.data.route

import app.brokoli5191.umweg.core.data.fixture
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.geo.Polyline
import app.brokoli5191.umweg.core.wander.geo.distanceTo
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import app.brokoli5191.umweg.core.wander.route.RoutingException
import app.brokoli5191.umweg.core.wander.route.Waypoint
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ValhallaRouterTest {
    private val server = MockWebServer()
    private lateinit var router: ValhallaRouter

    private val start = LatLon(48.19663, 16.33812)
    private val destination = LatLon(48.20849, 16.37317)

    @Before
    fun setUp() {
        server.start()
        router = ValhallaRouter(OkHttpClient(), server.url("/").toString(), language = { "de" })
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun asksForAPedestrianRouteInTheAppLanguage() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body(fixture("valhalla/valhalla_route_de.json")).build())
        router.route(listOf(Waypoint(start), Waypoint(LatLon(48.2, 16.35), passThrough = true), Waypoint(destination, passThrough = true)))

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/route", request.url.encodedPath)
        val body = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("pedestrian", body.string("costing"))
        assertEquals("de", body.string("language"))
        assertEquals("kilometers", body.string("units"))
        // Only inner points can be passed through; the ends are always stops.
        assertEquals(listOf("break", "via", "break"), body["locations"]!!.jsonArray.map { it.jsonObject.string("type") })
    }

    @Test
    fun theDirectWalkAndTheWalkThroughStopsFavourFootwaysAndLivingStreets() = runTest {
        repeat(2) { server.enqueue(MockResponse.Builder().code(200).body(fixture("valhalla/valhalla_route_de.json")).build()) }
        router.route(listOf(Waypoint(start), Waypoint(destination)))
        router.route(listOf(Waypoint(start), Waypoint(LatLon(48.2, 16.35), passThrough = true), Waypoint(destination)))

        repeat(2) {
            val pedestrian = pedestrianOptions(server.takeRequest().body!!.utf8())
            assertEquals(setOf("walkway_factor", "use_living_streets"), pedestrian.keys)
            assertEquals(PedestrianCosting.WALKWAY_FACTOR, pedestrian.getValue("walkway_factor").jsonPrimitive.double, 0.0)
            assertEquals(PedestrianCosting.USE_LIVING_STREETS, pedestrian.getValue("use_living_streets").jsonPrimitive.double, 0.0)
        }
    }

    @Test
    fun otherCostingOptionsCanBeGiven() = runTest {
        val plain = ValhallaRouter(OkHttpClient(), server.url("/").toString(), language = { "de" }, costing = PedestrianCosting(walkwayFactor = 1.0, useLivingStreets = 0.6))
        server.enqueue(MockResponse.Builder().code(200).body(fixture("valhalla/valhalla_route_de.json")).build())
        plain.route(listOf(Waypoint(start), Waypoint(destination)))

        val pedestrian = pedestrianOptions(server.takeRequest().body!!.utf8())
        assertEquals(1.0, pedestrian.getValue("walkway_factor").jsonPrimitive.double, 0.0)
        assertEquals(0.6, pedestrian.getValue("use_living_streets").jsonPrimitive.double, 0.0)
    }

    @Test
    fun readsTheRecordedRoute() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body(fixture("valhalla/valhalla_route_de.json")).build())
        val route = router.route(listOf(Waypoint(start), Waypoint(destination)))

        assertEquals(3_412.0, route.lengthMeters, 0.5)
        assertEquals(2_478.5, route.durationSeconds, 0.1)
        assertTrue(route.path.first().distanceTo(start) < 60)
        assertTrue(route.path.last().distanceTo(destination) < 60)
        assertEquals(48, route.maneuvers.size)
        assertEquals(ManeuverKind.Depart, route.maneuvers.first().kind)
        assertEquals(ManeuverKind.Arrive, route.maneuvers.last().kind)
        assertEquals("Auf Fußweg Richtung Süden laufen.", route.maneuvers.first().instruction)
        val indices = route.maneuvers.map { it.pathIndex }
        assertTrue(indices.zipWithNext().all { (a, b) -> a <= b } && indices.last() < route.path.size)
        // Maneuver lengths are rounded to meters, the total is not.
        assertEquals(route.lengthMeters, route.maneuvers.sumOf { it.lengthMeters }, 20.0)
    }

    @Test
    fun joinsLegsWithoutRepeatingTheStopBetweenThem() {
        val a = LatLon(48.0, 16.0)
        val b = LatLon(48.001, 16.0)
        val c = LatLon(48.001, 16.002)
        fun leg(points: List<LatLon>, length: Double) =
            """{"shape":"${Polyline.encode(points)}","summary":{"length":$length,"time":60},""" +
                """"maneuvers":[{"type":1,"instruction":"go","length":$length,"time":60,"begin_shape_index":0},""" +
                """{"type":4,"instruction":"here","length":0,"time":0,"begin_shape_index":${points.lastIndex}}]}"""
        val body = """{"trip":{"units":"kilometers","summary":{"length":0.3,"time":120},"legs":[${leg(listOf(a, b), 0.1)},${leg(listOf(b, c), 0.2)}]}}"""

        val route = parseValhallaRoute(body)

        assertEquals(listOf(a, b, c), route.path)
        assertEquals(listOf(0, 1, 1, 2), route.maneuvers.map { it.pathIndex })
        assertEquals(300.0, route.lengthMeters, 1e-6)
    }

    @Test
    fun milesAreConverted() {
        val shape = Polyline.encode(listOf(LatLon(48.0, 16.0), LatLon(48.01, 16.0)))
        val body = """{"trip":{"units":"miles","summary":{"length":1.0,"time":1200},"legs":[{"shape":"$shape","maneuvers":[]}]}}"""
        assertEquals(1_609.344, parseValhallaRoute(body).lengthMeters, 1e-6)
    }

    @Test
    fun unreachablePlacesAreNoRoute() {
        server.enqueue(MockResponse.Builder().code(400).body(fixture("valhalla/valhalla_no_route.json")).build())
        assertEquals(RoutingException.Reason.NoRoute, routingFailure().reason)
    }

    @Test
    fun tooFarIsTooFar() {
        server.enqueue(MockResponse.Builder().code(400).body("""{"error_code":154,"error":"Path distance exceeds the max distance limit","status_code":400}""").build())
        assertEquals(RoutingException.Reason.TooFar, routingFailure().reason)
    }

    @Test
    fun aFailureOnTheseLocationsIsNoRoute() {
        // As Valhalla answered two stops 0.4 m apart on 2026-12-04.
        val body = """{"error_code":499,"error":"Unknown: leg_shape_index not set for intermediate location","status_code":500,"status":"Internal Server Error"}"""
        server.enqueue(MockResponse.Builder().code(500).body(body).build())
        assertEquals(RoutingException.Reason.NoRoute, routingFailure().reason)
    }

    @Test
    fun serverTroubleIsUnavailable() {
        server.enqueue(MockResponse.Builder().code(503).body("<html>busy</html>").build())
        assertEquals(RoutingException.Reason.Unavailable, routingFailure().reason)
    }

    @Test
    fun noConnectionIsUnavailable() {
        val url = server.url("/").toString()
        server.close()
        val offline = ValhallaRouter(OkHttpClient(), url, language = { "de" })
        val failure = assertThrows(RoutingException::class.java) {
            runBlocking { offline.route(listOf(Waypoint(start), Waypoint(destination))) }
        }
        assertEquals(RoutingException.Reason.Unavailable, failure.reason)
    }

    @Test
    fun maneuverKinds() {
        assertEquals(ManeuverKind.Right, maneuverKind(10))
        assertEquals(ManeuverKind.SlightLeft, maneuverKind(24))
        assertEquals(ManeuverKind.Stairs, maneuverKind(40))
        assertEquals(ManeuverKind.UTurn, maneuverKind(13))
        assertEquals(ManeuverKind.Other, maneuverKind(26))
    }

    private fun routingFailure(): RoutingException = assertThrows(RoutingException::class.java) {
        runBlocking { router.route(listOf(Waypoint(start), Waypoint(destination))) }
    }

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content

    private fun pedestrianOptions(body: String): JsonObject {
        val json = Json.parseToJsonElement(body).jsonObject
        assertEquals("pedestrian", json.string("costing"))
        return json.getValue("costing_options").jsonObject.getValue("pedestrian").jsonObject
    }
}
