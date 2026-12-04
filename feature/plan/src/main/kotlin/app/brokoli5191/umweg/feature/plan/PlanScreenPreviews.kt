package app.brokoli5191.umweg.feature.plan

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.route.Route
import kotlin.math.PI
import kotlin.math.sin

// Previews of every plan state in both themes, right-to-left and in German. The places are
// made up; the map is a placeholder with the route sketched on it.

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

@Preview(name = "no start, paper", showBackground = true)
@Composable
private fun NoStartPaperPreview() = PlanPreview(dark = false, PreviewStates.noStart)

@Preview(name = "offline, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OfflineNightPreview() = PlanPreview(dark = true, PreviewStates.offline)

@Composable
private fun PlanPreview(dark: Boolean, state: PlanUiState) {
    UmwegTheme(darkTheme = dark) { PlanScreen(state, PreviewActions) }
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

    val noStart = PlanUiState(
        destinationQuery = there.name,
        destination = there,
        startFieldShown = true,
        locationAccess = LocationAccess.NotGranted,
        route = RouteState.Failed(RouteFailure.NoStart),
    )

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
}
