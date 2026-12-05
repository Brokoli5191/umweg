package app.brokoli5191.umweg.feature.plan

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Route
import kotlin.math.PI
import kotlin.math.sin

// Previews of every plan state in both themes, right-to-left, in German and in the pseudo
// locales. The places are made up; the map is a placeholder with the route sketched on it.

@Preview(name = "empty, paper", showBackground = true)
@Composable
private fun EmptyPaperPreview() = PlanPreview(dark = false, PlanUiState())

@Preview(name = "empty, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmptyNightPreview() = PlanPreview(dark = true, PlanUiState())

@Preview(name = "suggestions, paper, de", showBackground = true, locale = "de")
@Composable
private fun SuggestionsPaperPreview() = PlanPreview(dark = false, PreviewStates.suggestions)

@Preview(name = "suggestions, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SuggestionsNightPreview() = PlanPreview(dark = true, PreviewStates.suggestions)

@Preview(name = "route, paper, de", showBackground = true, locale = "de")
@Composable
private fun RoutePaperPreview() = PlanPreview(dark = false, PreviewStates.route)

@Preview(name = "route, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RouteNightPreview() = PlanPreview(dark = true, PreviewStates.route)

@Preview(name = "route, rtl", showBackground = true, locale = "ar")
@Composable
private fun RouteRtlPreview() = PlanPreview(dark = false, PreviewStates.route)

@Preview(name = "planning, paper", showBackground = true)
@Composable
private fun PlanningPaperPreview() = PlanPreview(dark = false, PreviewStates.planning)

@Preview(name = "planning, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlanningNightPreview() = PlanPreview(dark = true, PreviewStates.planning)

@Preview(name = "detour, paper, de", showBackground = true, locale = "de")
@Composable
private fun DetourPaperPreview() = PlanPreview(dark = false, PreviewStates.detour)

@Preview(name = "detour, night, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetourNightRtlPreview() = PlanPreview(dark = true, PreviewStates.detour)

@Preview(name = "replanning, paper", showBackground = true)
@Composable
private fun ReplanningPaperPreview() = PlanPreview(dark = false, PreviewStates.replanning)

@Preview(name = "replanning, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanningNightPreview() = PlanPreview(dark = true, PreviewStates.replanning)

@Preview(name = "no start, paper", showBackground = true)
@Composable
private fun NoStartPaperPreview() = PlanPreview(dark = false, PreviewStates.noStart)

@Preview(name = "offline, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OfflineNightPreview() = PlanPreview(dark = true, PreviewStates.offline)

@Preview(name = "no places loaded, paper", showBackground = true)
@Composable
private fun PlacesFailedPaperPreview() = PlanPreview(dark = false, PreviewStates.placesFailed)

@Preview(name = "no places loaded, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlacesFailedNightPreview() = PlanPreview(dark = true, PreviewStates.placesFailed)

@Preview(name = "too long, paper, de", showBackground = true, locale = "de")
@Composable
private fun TooLongPaperPreview() = PlanPreview(dark = false, PreviewStates.tooLong)

@Preview(name = "too long, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TooLongNightPreview() = PlanPreview(dark = true, PreviewStates.tooLong)

@Preview(name = "no places worth it, paper", showBackground = true)
@Composable
private fun NoPlacesPaperPreview() = PlanPreview(dark = false, PreviewStates.noPlaces)

@Preview(name = "no places worth it, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPlacesNightPreview() = PlanPreview(dark = true, PreviewStates.noPlaces)

@Preview(name = "no places loaded, 360x640, font 2.0", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun PlacesFailedLargeFontPreview() = PlanPreview(dark = false, PreviewStates.placesFailed)

@Preview(name = "no places loaded, night, 360x640, font 2.0, de", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlacesFailedLargeFontNightPreview() = PlanPreview(dark = true, PreviewStates.placesFailed)

@Preview(name = "already there, paper", showBackground = true)
@Composable
private fun AlreadyTherePaperPreview() = PlanPreview(dark = false, PreviewStates.alreadyThere)

@Preview(name = "already there, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AlreadyThereNightPreview() = PlanPreview(dark = true, PreviewStates.alreadyThere)

@Preview(name = "no position, retry, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPositionNightPreview() = PlanPreview(dark = true, PreviewStates.noPosition)

@Preview(name = "rough start, paper, de", showBackground = true, locale = "de")
@Composable
private fun RoughStartPaperPreview() = PlanPreview(dark = false, PreviewStates.roughStart)

@Preview(name = "rough start, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RoughStartNightPreview() = PlanPreview(dark = true, PreviewStates.roughStart)

@Preview(name = "suggestions, pseudo en-XA", showBackground = true, locale = "en-rXA")
@Composable
private fun SuggestionsPseudoPreview() = PlanPreview(dark = false, PreviewStates.suggestions)

@Preview(name = "replanning, pseudo ar-XB, night", showBackground = true, locale = "ar-rXB", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanningPseudoRtlPreview() = PlanPreview(dark = true, PreviewStates.replanning)

@Composable
private fun PlanPreview(dark: Boolean, state: PlanUiState) {
    UmwegTheme(darkTheme = dark) { PlanScreen(state, PreviewActions, onStart = {}, onSettings = {}) }
}

private object PreviewStates {
    private val here = LatLon(47.0, 9.0)
    private val there = Place("preview:1", "Elmwyn Square", listOf("Quillgate 3", "Larkmoor"), LatLon(47.012, 9.031))

    /** A wavy walk of about 3.4 km from [here] to [there]. */
    private val path = List(60) { i ->
        val t = i / 59.0
        LatLon(here.lat + t * (there.position.lat - here.lat) + 0.0025 * sin(3 * PI * t), here.lon + t * (there.position.lon - here.lon))
    }
    private val walk = Route(path, lengthMeters = 3_412.0, durationSeconds = 2_478.5, maneuvers = emptyList())

    val suggestions = PlanUiState(
        destinationQuery = "Elm",
        editing = PlanField.Destination,
        suggestions = listOf(
            there,
            Place("preview:2", "Elmwyn Steps", listOf("Hollow Lane", "Larkmoor"), LatLon(47.01, 9.02)),
            Place("preview:3", "Elm Gallery", listOf("Tarn Row 12", "Brightwater"), LatLon(47.02, 9.04)),
        ),
    )

    val route = PlanUiState(
        destinationQuery = there.name,
        destination = there,
        position = Fix(here, bearing = 30f, accuracyMeters = 8f),
        locationAccess = LocationAccess.Granted,
        route = RouteState.Ready(walk, baselineSeconds = walk.durationSeconds),
    )

    /** The direct walk shows dashed while the detour is planned. */
    val planning = route.copy(route = RouteState.Planning, baseline = path)

    /** A detour of about 4.4 km that swings out to both sides of the direct walk. */
    private val detourPath = List(80) { i ->
        val t = i / 79.0
        val swing = sin(2 * PI * t)
        LatLon(
            here.lat + t * (there.position.lat - here.lat) + 0.006 * swing,
            here.lon + t * (there.position.lon - here.lon) - 0.004 * swing,
        )
    }
    private val detourWalk = Route(detourPath, lengthMeters = 4_390.0, durationSeconds = 3_190.0, maneuvers = emptyList())

    /** The walk through a stop of every category, the direct walk dashed beneath. */
    val detour = route.copy(
        route = RouteState.Ready(detourWalk, baselineSeconds = walk.durationSeconds),
        baseline = path,
        stops = Category.entries.mapIndexed { i, category ->
            Poi(
                id = "preview:stop:$i",
                category = category,
                position = detourPath[8 + i * 10],
                attribution = Attribution(SourceKind.OpenStreetMap, "ODbL"),
            )
        },
    )

    /** The slider moved: the last plan stays, its summary faded, until the new one is there. */
    val replanning = detour.copy(detourStop = 4, replanning = true)

    val noStart = PlanUiState(
        destinationQuery = there.name,
        destination = there,
        startFieldShown = true,
        locationAccess = LocationAccess.NotGranted,
        route = RouteState.Failed(RouteFailure.NoStart),
    )

    /** A detour that was asked for, with the places not loaded: the direct walk and a way to try again. */
    val placesFailed = route.copy(
        detourStop = 3,
        route = RouteState.Ready(walk, baselineSeconds = walk.durationSeconds, note = RouteNote.PlacesFailed),
    )

    val tooLong = placesFailed.copy(route = RouteState.Ready(walk, baselineSeconds = walk.durationSeconds, note = RouteNote.TooLong))

    val noPlaces = placesFailed.copy(route = RouteState.Ready(walk, baselineSeconds = walk.durationSeconds, note = RouteNote.NoPlaces))

    val alreadyThere = route.copy(route = RouteState.Failed(RouteFailure.AlreadyThere))

    /** Only the approximate permission: no start from the position; the start can be typed. */
    val roughStart = noStart.copy(locationAccess = LocationAccess.Approximate, route = RouteState.Failed(RouteFailure.RoughStart))

    /** Permission given, no position came: the start can be typed, or the position tried again. */
    val noPosition = noStart.copy(locationAccess = LocationAccess.Granted)

    val offline = route.copy(route = RouteState.Failed(RouteFailure.Unavailable))
}

private object PreviewActions : PlanActions {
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
