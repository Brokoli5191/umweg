package app.brokoli5191.umweg.gallery

import app.brokoli5191.umweg.core.city.CityPack
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.data.location.LocationReadiness
import app.brokoli5191.umweg.core.data.location.LocationSource
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.data.visit.RecentVisits
import app.brokoli5191.umweg.core.data.visit.VisitLog
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.plan.Candidate
import app.brokoli5191.umweg.core.wander.plan.PlannedStop
import app.brokoli5191.umweg.core.wander.plan.WanderPlan
import app.brokoli5191.umweg.core.wander.poi.Article
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Member
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.STONE_GROUP
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import app.brokoli5191.umweg.core.wander.route.Route
import app.brokoli5191.umweg.core.wander.route.Router
import app.brokoli5191.umweg.core.wander.route.Waypoint
import app.brokoli5191.umweg.feature.navigate.ExtraTime
import app.brokoli5191.umweg.feature.navigate.NavigateActions
import app.brokoli5191.umweg.feature.navigate.NavigateUiState
import app.brokoli5191.umweg.feature.navigate.RailStop
import app.brokoli5191.umweg.feature.plan.LocationAccess
import app.brokoli5191.umweg.feature.plan.PlanActions
import app.brokoli5191.umweg.feature.plan.PlanField
import app.brokoli5191.umweg.feature.plan.PlanUiState
import app.brokoli5191.umweg.feature.plan.RouteFailure
import app.brokoli5191.umweg.feature.plan.RouteNote
import app.brokoli5191.umweg.feature.plan.RouteState
import app.brokoli5191.umweg.feature.plan.SearchStatus
import app.brokoli5191.umweg.feature.settings.LauncherIcon
import app.brokoli5191.umweg.feature.settings.LicenseNotice
import app.brokoli5191.umweg.feature.settings.NoticeKind
import app.brokoli5191.umweg.feature.settings.NoticeText
import app.brokoli5191.umweg.feature.settings.SettingsActions
import app.brokoli5191.umweg.feature.settings.SettingsUiState
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

// The content of the gallery: made-up places with long German names, a long place text, a
// picture that is a placeholder, many stops. The one exception is `plaque`, which is a real place
// (OpenStreetMap node 9233234967, with its tags as they are): the owner's own case, a title that
// wraps over an inscription in two scripts, belongs in the gallery as it is. Built from the
// screens' public state types only, so a change inside a screen does not break it; a change to a
// state type does, on purpose.

/** Places, stops and routes shared by the plan and walk screens. */
internal object GalleryWorld {
    val here = LatLon(47.0, 9.0)
    val there = LatLon(47.012, 9.031)

    val destination = Place(
        "gallery:dest",
        "Bürgermeister-Schönfelder-Gedächtnisplatz",
        listOf("Hinter der Alten Schlachthofstraße 12 a", "Oberer Stadtteil Neuhausen-Nymphenburg"),
        there,
    )

    val suggestions = listOf(
        destination,
        Place("gallery:2", "Bürgermeister-Schönfelder-Brücke", listOf("Donaudampfschifffahrtsgesellschaftsstraße", "Altstadt"), LatLon(47.01, 9.02)),
        Place("gallery:3", "Bürgerspital", listOf("Hollow Lane 3", "Larkmoor"), LatLon(47.02, 9.04)),
        Place("gallery:4", "Bürgerhaus Süd", listOf("Quillgate 8"), LatLon(47.03, 9.05)),
    )

    val start = Place("gallery:start", "Hauptbahnhof Elmwyn, Gleis 3 bis 9", listOf("Bahnhofsvorplatz 1"), here)

    /**
     * One made-up name, Kelmarin, in several scripts the hand font lacks (Greek, Hebrew, Thai,
     * Devanagari) and once in Latin with signs it lacks: what a search typed in Greek could find.
     */
    val scriptSuggestions = listOf(
        Place("gallery:scripts:1", "Πλατεία Κελμαρίνης", listOf("Οδός Βάλτου 12", "Κελμαρίνη"), LatLon(47.011, 9.021)),
        Place("gallery:scripts:2", "גן קלמרין", listOf("רחוב הערבה 4", "קלמרין"), LatLon(47.012, 9.022)),
        Place("gallery:scripts:3", "สวนเคลมาริน", listOf("ซอย 3", "เคลมาริน"), LatLon(47.013, 9.023)),
        Place("gallery:scripts:4", "केलमारिन बाग़", listOf("गली 7", "केलमारिन"), LatLon(47.014, 9.024)),
        Place("gallery:scripts:5", "Kelmarin-Hof 💧", listOf("Ufer № 5 {Nord}", "Kelmarin"), LatLon(47.015, 9.025)),
    )

    /** A wavy direct walk of about 3.4 km. */
    val direct: List<LatLon> = List(60) { i ->
        val t = i / 59.0
        LatLon(here.lat + t * (there.lat - here.lat) + 0.0025 * sin(3 * PI * t), here.lon + t * (there.lon - here.lon))
    }
    val directRoute = Route(direct, lengthMeters = 3_412.0, durationSeconds = 2_478.5, maneuvers = emptyList())

    /** A detour of about 4.4 km that swings out to both sides. */
    val detourPath: List<LatLon> = List(80) { i ->
        val t = i / 79.0
        val swing = sin(2 * PI * t)
        LatLon(here.lat + t * (there.lat - here.lat) + 0.006 * swing, here.lon + t * (there.lon - here.lon) - 0.004 * swing)
    }
    val detourRoute = Route(detourPath, lengthMeters = 4_390.0, durationSeconds = 3_190.0, maneuvers = emptyList())

    private val osm = Attribution(SourceKind.OpenStreetMap, "ODbL", link = "https://www.openstreetmap.org/node/1")

    val longText = Text(
        "Der Brunnen wurde 1887 von der Gemeinnützigen Gesellschaft zur Verschönerung der Stadt gestiftet und steht " +
            "seit der Neugestaltung des Platzes in den Fünfzigerjahren an seinem heutigen Ort. Die Schale aus Untersberger " +
            "Marmor ruht auf drei Delfinen aus Bronze; das Wasser, das früher aus der Hochquellleitung kam, wird heute im " +
            "Kreislauf geführt. Im Winter wird der Brunnen eingehaust. Bei der Restaurierung im Jahr 2009 wurden die " +
            "ursprünglichen Inschriften an der Schale wieder lesbar gemacht, darunter der Spruch der Stifterfamilie.",
        language = "de",
        credit = Attribution(SourceKind.Wikipedia, "CC BY-SA 4.0", link = "https://de.wikipedia.org/wiki/Brunnen"),
    )

    val picture = Image("https://upload.example.org/brunnen.jpg", file = "Brunnen.jpg", license = "CC BY-SA 4.0", credit = "Maria Hinterhuber-Weißenegger", page = "https://commons.example.org/File:Brunnen.jpg")

    /** A stop that has everything: name, picture, long text. */
    val fountain = Poi(
        id = "gallery:fountain",
        category = Category.Fountain,
        position = detourPath[30],
        attribution = osm,
        name = "Brunnen der Barmherzigen Schwestern am Alten Schlachthofplatz",
        article = Article("de", "Brunnen"),
        text = longText,
        image = picture,
    )

    /**
     * A memorial with a two-line title and a plaque's inscription: a Hebrew paragraph and then the
     * German lines as the plaque breaks them (a newline, with a space before it), and a picture.
     * The tags are those of OpenStreetMap node 9233234967.
     */
    val plaque = Poi(
        id = "gallery:plaque",
        category = Category.Historic,
        position = detourPath[36],
        attribution = osm,
        name = "Vereinssynagoge Kluckygasse",
        text = Text(
            "כאן עמד בית כנסת שנבנה בשנת 1900 נהרס כליל הבדולה, מיז בחשון תרצ\"ט.\nHier stand eine um 1900 nach Plänen des \n" +
                "Architekten Jakob Gartner \nerbaute Synagoge, \nzerstört in der \"Reichskristallnacht\" \nam 10.November 1938.",
            inscription = true,
        ),
        image = picture,
        year = 1988,
    )

    /**
     * A plaque whose inscription is a list of names, one per row: the flow cannot tell it from a
     * sentence. All made up: a place (Tarnwick) that is not one, and founders of a society that
     * never was.
     */
    val nameList = plaque.copy(
        id = "gallery:names",
        name = "Gründerdenkmal der Brunnengenossenschaft Tarnwick-Quillmere",
        text = Text(
            "Zur Erinnerung an die Gründer\n1887 – 1912\nAdele Brunnhuber\nBertold Eisenreich\nClara Feuchtwanger\nDavid Grünspan\nEmma Kornfeld\n" +
                "Friedrich Löwensohn\nGisela Morgenthau\n\nSie haben das Wasser in die Stadt gebracht, und wir danken ihnen.",
            language = "de",
            inscription = true,
        ),
        image = null,
        year = null,
    )

    val withoutPicture = fountain.copy(id = "gallery:no-picture", image = null, name = "Dreifaltigkeitssäule")

    val withoutText = fountain.copy(id = "gallery:no-text", text = null, name = "Quillgate Tower", category = Category.Historic)

    val bare = Poi(id = "gallery:bare", category = Category.Tree, position = detourPath[10], attribution = osm)

    val shortCity = Poi(
        id = "gallery:city",
        category = Category.Art,
        position = detourPath[52],
        attribution = Attribution(SourceKind.CityData, "CC0 1.0", name = "Brightwater public art", notice = "Daten: Brightwater Open Data"),
        name = "Elmwyn Steps",
    )

    /**
     * A memorial whose inscription is in two scripts, a Hebrew sentence and then German lines, as
     * OpenStreetMap has it for a plaque (node 9233234967; © OpenStreetMap contributors, ODbL):
     * each paragraph runs in its own direction.
     */
    val twoScripts = Poi(
        id = "gallery:two-scripts",
        category = Category.Historic,
        position = detourPath[36],
        attribution = osm,
        name = "Vereinssynagoge Kluckygasse",
        text = Text(
            "כאן עמד בית כנסת שנבנה בשנת 1900 נהרס כליל הבדולה, מיז בחשון תרצ\"ט.\nHier stand eine um 1900 nach Plänen des \n" +
                "Architekten Jakob Gartner \nerbaute Synagoge, \nzerstört in der \"Reichskristallnacht\" \nam 10.November 1938.",
            inscription = true,
        ),
    )

    /** The stumbling stones at one address, taken together as one place: [count] made-up names. */
    fun stones(count: Int): Poi = Poi(
        id = "gallery:stones:$count",
        category = Category.Historic,
        position = detourPath[44],
        attribution = osm,
        group = STONE_GROUP,
        members = List(count) { i -> Member("gallery:stone:$count:$i", stoneNames[i % stoneNames.size]) },
    )

    private val stoneNames = listOf(
        "Adele Brunnhuber", "Bertold Eisenreich", "Clara Feuchtwanger-Hollitscher", "David Grünspan",
        "Emma Kornfeld", "Friedrich Löwensohn", "Gisela Morgenthau", "Heinrich Nussbaum-Weitzenegger",
        "Ida Rosenzweig", "Jakob Silberstein", "Klara Tannenbaum", "Leopold Wassermann",
    )

    /** A stop of every category along [detourPath], [count] of them (categories repeat). */
    fun stops(count: Int): List<Poi> = List(count) { i ->
        val category = Category.entries[i % Category.entries.size]
        Poi(
            id = "gallery:stop:$i",
            category = category,
            position = detourPath[(6 + i * 70 / count.coerceAtLeast(1)).coerceAtMost(detourPath.lastIndex)],
            attribution = osm,
            name = if (i % 3 == 0) null else "Stolperstein für Maximilian-Theodor von Hohenlohe-Schillingsfürst $i",
        )
    }
}

internal object GalleryPlan {
    private val w = GalleryWorld

    private val picked = PlanUiState(
        destinationQuery = w.destination.name,
        destination = w.destination,
        position = Fix(w.here, bearing = 30f, accuracyMeters = 8f),
        locationAccess = LocationAccess.Granted,
    )

    private fun ready(note: RouteNote? = null) = RouteState.Ready(w.directRoute, baselineSeconds = w.directRoute.durationSeconds, note = note)

    private fun detour(stop: Int, stops: List<Poi>) = picked.copy(
        detourStop = stop,
        route = RouteState.Ready(w.detourRoute, baselineSeconds = w.directRoute.durationSeconds),
        baseline = w.direct,
        stops = stops,
    )

    private val many = detour(3, w.stops(12))

    /** Every state of the plan screen, by name. */
    val states: List<Pair<String, PlanUiState>> = listOf(
        "empty" to PlanUiState(locationAccess = LocationAccess.Granted),
        "empty-no-location" to PlanUiState(locationAccess = LocationAccess.NotGranted),
        "typing-results" to PlanUiState(
            destinationQuery = "Bürger",
            editing = PlanField.Destination,
            suggestions = w.suggestions,
            suggestionsFor = "Bürger",
            locationAccess = LocationAccess.Granted,
        ),
        "typing-results-scripts" to PlanUiState(
            destinationQuery = "Κελμ",
            editing = PlanField.Destination,
            suggestions = w.scriptSuggestions,
            suggestionsFor = "Κελμ",
            locationAccess = LocationAccess.Granted,
        ),
        "typing-searching" to PlanUiState(destinationQuery = "Bürger", editing = PlanField.Destination, search = SearchStatus.Searching, locationAccess = LocationAccess.Granted),
        "typing-no-results" to PlanUiState(
            destinationQuery = "Xyzzyplatz",
            editing = PlanField.Destination,
            search = SearchStatus.NoResults,
            suggestionsFor = "Xyzzyplatz",
            locationAccess = LocationAccess.Granted,
        ),
        "typing-failed" to PlanUiState(destinationQuery = "Bürger", editing = PlanField.Destination, search = SearchStatus.Failed, suggestionsFor = "Bürger", locationAccess = LocationAccess.Granted),
        "locating" to picked.copy(position = null, route = RouteState.Locating),
        "planning" to picked.copy(route = RouteState.Planning, baseline = w.direct),
        "route-direct" to picked.copy(route = ready(), detourStop = 0),
        "route-summary" to picked.copy(route = ready()),
        "detour-0" to detour(0, emptyList()).copy(route = ready(), baseline = emptyList()),
        "detour-1" to detour(1, w.stops(2)),
        "detour-2" to detour(2, w.stops(4)),
        "detour-3" to detour(3, w.stops(7)),
        "detour-4" to detour(4, w.stops(9)),
        "detour-many-stops" to many.copy(detourStop = 4, stops = w.stops(24)),
        // The last walk's numbers, faded; on the map, only the direct walk, dashed.
        "replanning" to detour(4, emptyList()).copy(replanning = true),
        "replanning-direct" to picked.copy(route = ready(), detourStop = 3, replanning = true, baseline = w.direct),
        "replan-failed" to detour(4, emptyList()).copy(route = RouteState.Failed(RouteFailure.Unavailable)),
        // Tried again, or the slider moved, after that: the walk is being planned, the direct walk stays.
        "replan-after-failure" to detour(4, emptyList()).copy(route = RouteState.Planning),
        "failed-offline" to picked.copy(route = RouteState.Failed(RouteFailure.Unavailable)),
        "failed-no-start" to picked.copy(position = null, startFieldShown = true, locationAccess = LocationAccess.NotGranted, route = RouteState.Failed(RouteFailure.NoStart)),
        "failed-rough-start" to picked.copy(position = null, startFieldShown = true, locationAccess = LocationAccess.Approximate, route = RouteState.Failed(RouteFailure.RoughStart)),
        "failed-no-position" to picked.copy(position = null, startFieldShown = true, route = RouteState.Failed(RouteFailure.NoStart)),
        "failed-no-route" to picked.copy(route = RouteState.Failed(RouteFailure.NoRoute)),
        "failed-too-far" to picked.copy(route = RouteState.Failed(RouteFailure.TooFar)),
        "failed-already-there" to picked.copy(route = RouteState.Failed(RouteFailure.AlreadyThere)),
        "note-places-failed" to picked.copy(detourStop = 3, route = ready(RouteNote.PlacesFailed)),
        "note-too-long" to picked.copy(detourStop = 3, route = ready(RouteNote.TooLong)),
        "note-no-places" to picked.copy(detourStop = 3, route = ready(RouteNote.NoPlaces)),
        "start-field" to picked.copy(startFieldShown = true, startQuery = "", route = ready()),
        "start-field-typing" to picked.copy(
            startFieldShown = true,
            startQuery = "Haupt",
            editing = PlanField.Start,
            suggestions = listOf(w.start, w.suggestions[1]),
            suggestionsFor = "Haupt",
            route = ready(),
        ),
        "start-picked" to picked.copy(startFieldShown = true, startQuery = w.start.name, start = w.start, position = null, route = ready()),
        "stop-sheet" to many.copy(selected = w.fountain, stops = many.stops + w.fountain),
        "stop-sheet-inscription" to many.copy(selected = w.plaque, stops = many.stops + w.plaque),
        "stop-sheet-inscription-names" to many.copy(selected = w.nameList, stops = many.stops + w.nameList),
        "stop-sheet-no-picture" to many.copy(selected = w.withoutPicture, stops = many.stops + w.withoutPicture),
        "stop-sheet-no-text" to many.copy(selected = w.withoutText, stops = many.stops + w.withoutText),
        "stop-sheet-city-data" to many.copy(selected = w.shortCity, stops = many.stops + w.shortCity),
        "stop-sheet-two-scripts" to many.copy(selected = w.twoScripts, stops = many.stops + w.twoScripts),
        "stop-sheet-bare" to many.copy(selected = w.bare, stops = many.stops + w.bare),
        "stop-sheet-loading" to many.copy(selected = w.bare, selectedLoading = true, stops = many.stops + w.bare),
        // A stone's sheet opens from the stone on the route, drawn on the map (never a stop).
        "stop-sheet-stones" to many.copy(selected = w.stones(3), stones = listOf(w.stones(3))),
    )

    val actions = object : PlanActions {
        override fun onQueryChange(field: PlanField, text: String) = Unit
        override fun onEditingChange(field: PlanField?) = Unit
        override fun onPlacePicked(place: Place) = Unit
        override fun onSubmit(field: PlanField) = Unit
        override fun onShowStartField() = Unit
        override fun onClearField(field: PlanField) = Unit
        override fun onNewPlan() = Unit
        override fun onDetourChange(stop: Int) = Unit
        override fun onRetry() = Unit
        override fun onMapMoved(center: LatLon, zoom: Double) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }
}

internal object GalleryWalk {
    private val w = GalleryWorld
    private val path = w.detourPath

    private fun stop(i: Int, category: Category, name: String?, at: Int, image: Image? = null, text: Text? = null) = Poi(
        id = "gallery:walk:$i",
        category = category,
        position = path[at],
        attribution = Attribution(SourceKind.OpenStreetMap, "ODbL"),
        name = name,
        image = image,
        text = text,
    )

    private val stops = listOf(
        stop(0, Category.Tree, name = null, at = 10),
        stop(1, Category.Fountain, w.fountain.name, at = 30, image = w.picture, text = w.longText),
        stop(2, Category.Art, "Elmwyn Steps", at = 52),
        stop(3, Category.Historic, "Denkmal für die Gefallenen der Gemeinde Oberhaching-Deisenhofen", at = 68),
    )

    private val rail = stops.mapIndexed { i, poi -> RailStop(poi, fraction = listOf(0.12f, 0.38f, 0.66f, 0.86f)[i], reached = i == 0) }

    private val turn = Maneuver(ManeuverKind.Left, instruction = "Bürgermeister-Schönfelder-Straße", lengthMeters = 240.0, durationSeconds = 190.0, pathIndex = 31)

    /** 14:35 on 1 June 2026, UTC. */
    private const val ARRIVAL = 1_780_324_500_000L

    private val walking = NavigateUiState(
        route = path,
        destination = w.there,
        position = Fix(path[24], bearing = 40f, accuracyMeters = 6f),
        next = UpcomingManeuver(index = 3, maneuver = turn, distanceMeters = 120.0),
        stops = rail,
        walked = 0.3f,
        remainingMeters = 3_080.0,
        remainingSeconds = 2_465.0,
        arrivalMillis = ARRIVAL,
        extra = ExtraTime.Left(372.0),
        reachedCount = 1,
    )

    private val others = listOf(
        stop(4, Category.Curiosity, "Larkmoor Bell", at = 40).copy(position = LatLon(47.004, 9.018)),
        stop(5, Category.Park, "Tarn Gardens", at = 60).copy(position = LatLon(47.009, 9.012)),
    )

    val states: List<Pair<String, NavigateUiState>> = listOf(
        "walking" to walking,
        "walking-direct" to walking.copy(extra = ExtraTime.Direct, stops = emptyList(), next = UpcomingManeuver(1, turn.copy(kind = ManeuverKind.Right), 45.0)),
        "walking-extra-done" to walking.copy(extra = ExtraTime.Done),
        // More than an hour left: "1 hr, 45 min" is the longest value of the bar.
        "walking-hour-left" to walking.copy(remainingMeters = 8_200.0, remainingSeconds = 6_300.0, extra = ExtraTime.Left(1_080.0)),
        "passing" to walking.copy(position = Fix(path[29], bearing = 60f, accuracyMeters = 5f), walked = 0.37f, passing = stops[1]),
        "passing-no-picture" to walking.copy(walked = 0.6f, passing = stops[2]),
        "passing-unnamed" to walking.copy(passing = stops[0]),
        "passing-long-name" to walking.copy(walked = 0.85f, passing = stops[3]),
        // A made-up stop with a Greek name ("Kelmarin fountain"), the next street a made-up Hebrew one ("Kelmarin Street").
        "passing-scripts" to walking.copy(
            position = Fix(path[29], bearing = 60f, accuracyMeters = 5f),
            walked = 0.37f,
            passing = stop(6, Category.Fountain, "Κρήνη της Κελμαρίνης", at = 30),
            next = UpcomingManeuver(index = 3, maneuver = turn.copy(instruction = "רחוב קלמרין"), distanceMeters = 120.0),
        ),
        "others-moved-by-hand" to walking.copy(showOthers = true, following = false, others = others),
        "waiting-for-position" to walking.copy(position = null, next = null, walked = 0f, stops = rail.map { it.copy(reached = false) }, remainingMeters = 4_390.0, remainingSeconds = 3_190.0),
        "rerouting" to walking.copy(rerouting = true),
        "detours-walked" to walking.copy(
            position = Fix(path[72], bearing = 20f, accuracyMeters = 6f),
            walked = 0.9f,
            stops = rail.map { it.copy(reached = true) },
            next = UpcomingManeuver(index = 9, maneuver = turn.copy(kind = ManeuverKind.Arrive, instruction = "Bürgermeister-Schönfelder-Gedächtnisplatz"), distanceMeters = 380.0),
            remainingMeters = 380.0,
            remainingSeconds = 290.0,
            extra = ExtraTime.Done,
            reachedCount = 4,
        ),
        "arrived" to NavigateUiState(route = path, destination = w.there, arrived = true, reachedCount = 4),
        "arrived-no-stops" to NavigateUiState(route = path, destination = w.there, arrived = true, reachedCount = 0),
        "stop-sheet" to walking.copy(selected = stops[1]),
        "stop-sheet-inscription" to walking.copy(selected = w.plaque),
        "stop-sheet-no-picture" to walking.copy(selected = w.withoutPicture),
        "stop-sheet-no-text" to walking.copy(selected = w.withoutText),
        "stop-sheet-bare" to walking.copy(selected = w.bare),
        "stop-sheet-loading" to walking.copy(selected = w.bare, selectedLoading = true),
        // A stone's sheet opens from the stone on the route, drawn on the map (never a stop).
        "stop-sheet-stones" to walking.copy(selected = w.stones(3), others = listOf(w.stones(3))),
        "stop-sheet-many-stones" to walking.copy(selected = w.stones(12), others = listOf(w.stones(12))),
    )

    val actions = object : NavigateActions {
        override fun onEnd() = Unit
        override fun onShowOthersChange(show: Boolean) = Unit
        override fun onFollowChange(follow: Boolean) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }
}

/** What the walk starter needs: a walk, and a phone that is ready or not. */
internal object GalleryStarter {
    val walk: Walk
        get() {
            val fountain = GalleryWorld.fountain
            val end = GalleryWorld.there
            return Walk(
                plan = WanderPlan(
                    route = GalleryWorld.detourRoute,
                    stops = listOf(PlannedStop(Candidate(fountain), 1_000.0)),
                    baseline = GalleryWorld.directRoute,
                ),
                end = end,
                detour = 0.3,
                score = { 1.0 },
                languages = listOf("de", "en"),
            )
        }

    fun location(readiness: LocationReadiness) = object : LocationSource {
        override suspend fun current(precise: Boolean): Fix? = null
        override fun updates(precise: Boolean): Flow<Fix> = emptyFlow()
        override fun readiness(): LocationReadiness = readiness
    }

    val router = object : Router {
        override suspend fun route(waypoints: List<Waypoint>): Route = error("not used")
    }

    val visits = object : VisitLog {
        override suspend fun record(places: List<Poi>) = Unit
        override suspend fun recent(): RecentVisits = RecentVisits.None
    }
}

internal object GallerySettings {
    private fun pack(names: String, sources: String, attribution: String): CityPack = CityPacks.parsePack(
        """
        {
          "id": "brightwater",
          "names": $names,
          "languages": ["en", "de"],
          "area": { "type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 1], [0, 0]]] },
          "timezone": "UTC",
          "sources": $sources,
          "attribution": $attribution
        }
        """.trimIndent(),
    )

    private val city = pack(
        """{ "en": "Brightwater", "de": "Hellwasser" }""",
        """
        [
          { "id": "trees", "type": "geojson-url", "url": "", "license": "CC BY 4.0",
            "names": { "en": "Brightwater street trees", "de": "Hellwasser Straßenbäume" },
            "notice": "Data: Brightwater open data", "fields": { "category": { "value": "tree" } } },
          { "id": "art", "type": "geojson-url", "url": "", "license": "CC0 1.0",
            "names": { "en": "Brightwater public art", "de": "Kunst im öffentlichen Raum der Stadt Hellwasser" },
            "fields": { "category": { "value": "art" } } }
        ]
        """.trimIndent(),
        """[{ "text": "Data: Brightwater open data", "license": "CC BY 4.0" }]""",
    )

    private val longCity = pack(
        """{ "en": "Upper Brightwater-on-the-Moor Metropolitan Region", "de": "Obere Hellwasser-am-Moor Metropolregion Nordwest" }""",
        """
        [
          { "id": "benches", "type": "geojson-url", "url": "", "license": "CC BY 4.0",
            "names": { "en": "Brightwater benches, fountains and drinking-water points", "de": "Hellwasser Sitzbänke, Brunnen und Trinkwasserspender im Stadtgebiet" },
            "notice": "Data: Open data portal of the Upper Brightwater-on-the-Moor Metropolitan Region",
            "fields": { "category": { "value": "curiosity" } } }
        ]
        """.trimIndent(),
        "[]",
    )

    val state = SettingsUiState(
        loaded = true,
        appearance = Appearance.Light,
        languages = listOf("en", "de"),
        language = "de",
        icons = LauncherIcon.entries,
        icon = LauncherIcon.HandDrawn,
        hidden = setOf(app.brokoli5191.umweg.core.wander.poi.Category.Tree),
        cities = listOf(city),
        version = "1.0.0",
        repoUrl = "https://github.com/example/umweg",
    )

    val states: List<Pair<String, SettingsUiState>> = listOf(
        "main" to state,
        "loading" to SettingsUiState(languages = listOf("en", "de")),
        "language-system" to state.copy(language = null),
        "language-english" to state.copy(language = "en"),
        "theme-dark" to state.copy(appearance = Appearance.Dark),
        "theme-grey" to state.copy(appearance = Appearance.Grey),
        "icon-material" to state.copy(icon = LauncherIcon.Material),
        "icon-single" to state.copy(icons = listOf(LauncherIcon.HandDrawn)),
        "categories-all-shown" to state.copy(hidden = emptySet()),
        "categories-all-hidden" to state.copy(hidden = app.brokoli5191.umweg.feature.settings.SwitchableCategories.toSet()),
        "two-cities" to state.copy(cities = listOf(city, longCity)),
    )

    val cities: List<Pair<String, SettingsUiState>> = listOf(
        "one" to state,
        "two-long-names" to state.copy(cities = listOf(city, longCity)),
        "none" to state.copy(cities = emptyList()),
    )

    val attribution: List<Pair<String, SettingsUiState>> = listOf(
        "one-city" to state,
        "two-cities" to state.copy(cities = listOf(city, longCity)),
        "no-cities-no-repo" to state.copy(cities = emptyList(), repoUrl = ""),
    )

    private const val BSD_2 = """
        ### Brightwater Maps

        Copyright (c) 2026 Brightwater contributors

        Redistribution and use in source and binary forms, with or without
        modification, are permitted provided that the following conditions are
        met:

        * Redistributions of source code must retain the above copyright
          notice, this list of conditions and the following disclaimer.
        * Redistributions in binary form must reproduce the above copyright
          notice, this list of conditions and the following disclaimer in
          the documentation and/or other materials provided with the
          distribution.

        THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS
        IS" AND ANY EXPRESS OR IMPLIED WARRANTIES ARE DISCLAIMED.

        ---

        ### [Brightwater Gestures](https://example.org/gestures)

        Copyright (c) 2026 Brightwater contributors
        """

    private const val MIT = """
        The MIT License

        Copyright (c) 2026 Brightwater contributors

        Permission is hereby granted, free of charge, to any person obtaining a copy
        of this software and associated documentation files (the "Software"), to deal
        in the Software without restriction.
        """

    val licenses = listOf(
        LicenseNotice(
            id = "BSD-2-Clause",
            name = "BSD 2-Clause License",
            url = "https://opensource.org/licenses/BSD-2-Clause",
            parts = listOf("Brightwater Gestures", "Brightwater Maps"),
            texts = listOf(NoticeText(BSD_2.trimIndent())),
        ),
        LicenseNotice(
            id = "brightwater-terms",
            name = "Brightwater Software Development Kit License",
            url = "https://example.org/terms",
            parts = listOf("brightwater-location"),
            texts = emptyList(),
        ),
        LicenseNotice(
            id = "play-services-parts",
            name = "",
            url = null,
            parts = listOf("Brightwater Annotations", "Brightwater Sniffer", "Brightwater Tasks"),
            texts = listOf(
                NoticeText(MIT.trimIndent(), parts = listOf("Brightwater Sniffer")),
                NoticeText(BSD_2.trimIndent().substringBefore("---"), parts = listOf("Brightwater Annotations", "Brightwater Tasks")),
            ),
            kind = NoticeKind.PlayServicesParts,
        ),
        LicenseNotice(
            id = "Apache-2.0",
            name = "Apache License 2.0",
            url = "https://www.apache.org/licenses/LICENSE-2.0",
            // 30 parts: at font scale 2 each takes three lines, and the page must fit the tall window.
            parts = List(30) { "androidx.compose.material3:material3-window-size-class-$it" },
            texts = emptyList(),
        ),
    )

    val actions = object : SettingsActions {
        override fun onAppearanceChange(appearance: Appearance) = Unit
        override fun onLanguageChange(tag: String?) = Unit
        override fun onIconChange(icon: LauncherIcon) = Unit
        override fun onCategoryShownChange(category: app.brokoli5191.umweg.core.wander.poi.Category, shown: Boolean) = Unit
    }
}
