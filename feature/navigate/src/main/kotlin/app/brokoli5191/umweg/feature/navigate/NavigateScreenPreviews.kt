package app.brokoli5191.umweg.feature.navigate

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Image
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import kotlin.math.PI
import kotlin.math.sin

// Previews of every navigation state in both themes, right-to-left, in German and in the pseudo
// locales. The places and streets are made up; the map is a placeholder with the route
// sketched on it.

@Preview(name = "walking, paper", showBackground = true)
@Composable
private fun WalkingPaperPreview() = NavigatePreview(dark = false, PreviewStates.walking)

@Preview(name = "walking, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WalkingNightPreview() = NavigatePreview(dark = true, PreviewStates.walking)

@Preview(name = "passing, paper, de", showBackground = true, locale = "de")
@Composable
private fun PassingPaperPreview() = NavigatePreview(dark = false, PreviewStates.passing)

@Preview(name = "passing, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingNightPreview() = NavigatePreview(dark = true, PreviewStates.passing)

@Preview(name = "passing, rtl", showBackground = true, locale = "ar")
@Composable
private fun PassingRtlPreview() = NavigatePreview(dark = false, PreviewStates.passing)

@Preview(name = "others, moved by hand, paper", showBackground = true)
@Composable
private fun OthersPaperPreview() = NavigatePreview(dark = false, PreviewStates.others)

@Preview(name = "others, moved by hand, night, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OthersNightRtlPreview() = NavigatePreview(dark = true, PreviewStates.others)

@Preview(name = "waiting, paper", showBackground = true)
@Composable
private fun WaitingPaperPreview() = NavigatePreview(dark = false, PreviewStates.waiting)

@Preview(name = "waiting, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WaitingNightPreview() = NavigatePreview(dark = true, PreviewStates.waiting)

@Preview(name = "rerouting, paper, de", showBackground = true, locale = "de")
@Composable
private fun ReroutingPaperPreview() = NavigatePreview(dark = false, PreviewStates.rerouting)

@Preview(name = "rerouting, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReroutingNightPreview() = NavigatePreview(dark = true, PreviewStates.rerouting)

@Preview(name = "detours walked, paper", showBackground = true)
@Composable
private fun DetoursWalkedPaperPreview() = NavigatePreview(dark = false, PreviewStates.detoursWalked)

@Preview(name = "detours walked, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetoursWalkedNightPreview() = NavigatePreview(dark = true, PreviewStates.detoursWalked)

@Preview(name = "arrived, paper, de", showBackground = true, locale = "de")
@Composable
private fun ArrivedPaperPreview() = NavigatePreview(dark = false, PreviewStates.arrived)

@Preview(name = "arrived, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ArrivedNightPreview() = NavigatePreview(dark = true, PreviewStates.arrived)

@Preview(name = "arrived, rtl", showBackground = true, locale = "ar")
@Composable
private fun ArrivedRtlPreview() = NavigatePreview(dark = false, PreviewStates.arrived)

@Preview(name = "passing, pseudo en-XA", showBackground = true, locale = "en-rXA")
@Composable
private fun PassingPseudoPreview() = NavigatePreview(dark = false, PreviewStates.passing)

@Preview(name = "detours walked, pseudo ar-XB, night", showBackground = true, locale = "ar-rXB", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetoursWalkedPseudoRtlPreview() = NavigatePreview(dark = true, PreviewStates.detoursWalked)

@Composable
private fun NavigatePreview(dark: Boolean, state: NavigateUiState) {
    UmwegTheme(darkTheme = dark) { NavigateScreen(state, PreviewActions) }
}

private object PreviewStates {
    private val here = LatLon(47.0, 9.0)
    private val there = LatLon(47.012, 9.031)

    /** A detour of about 4.4 km that swings out to both sides of the direct way. */
    private val path = List(80) { i ->
        val t = i / 79.0
        val swing = sin(2 * PI * t)
        LatLon(here.lat + t * (there.lat - here.lat) + 0.006 * swing, here.lon + t * (there.lon - here.lon) - 0.004 * swing)
    }

    private fun stop(i: Int, category: Category, name: String?, at: Int, image: Image? = null) = Poi(
        id = "preview:stop:$i",
        category = category,
        position = path[at],
        attribution = Attribution(SourceKind.OpenStreetMap, "ODbL"),
        name = name,
        image = image,
    )

    private val stops = listOf(
        stop(0, Category.Tree, name = null, at = 10),
        stop(1, Category.Fountain, "Brightwater Fountain", at = 30, Image("preview:image", license = "CC BY-SA 4.0")),
        stop(2, Category.Art, "Elmwyn Steps", at = 52),
        stop(3, Category.Historic, "Quillgate Tower", at = 68),
    )

    /** Rail positions: the first stop walked past. */
    private val rail = stops.mapIndexed { i, poi -> RailStop(poi, fraction = listOf(0.12f, 0.38f, 0.66f, 0.86f)[i], reached = i == 0) }

    private val turn = Maneuver(ManeuverKind.Left, instruction = "Hollow Lane", lengthMeters = 240.0, durationSeconds = 190.0, pathIndex = 31)

    /** 14:35 on 1 June 2026, UTC: the arrival time in the bar. */
    private const val ARRIVAL = 1_780_324_500_000L

    val walking = NavigateUiState(
        route = path,
        destination = there,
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

    /** Within reach of the fountain: the card is up. */
    val passing = walking.copy(
        position = Fix(path[29], bearing = 60f, accuracyMeters = 5f),
        stops = rail,
        walked = 0.37f,
        passing = stops[1],
    )

    /** The places off the route on the map, the map moved by hand: the recenter button shows. */
    val others = walking.copy(
        showOthers = true,
        following = false,
        others = listOf(
            stop(4, Category.Curiosity, "Larkmoor Bell", at = 40).copy(position = LatLon(47.004, 9.018)),
            stop(5, Category.Park, "Tarn Gardens", at = 60).copy(position = LatLon(47.009, 9.012)),
        ),
    )

    /** Just started, no position yet. */
    val waiting = walking.copy(position = null, next = null, walked = 0f, stops = rail.map { it.copy(reached = false) }, remainingMeters = 4_390.0, remainingSeconds = 3_190.0)

    val rerouting = walking.copy(rerouting = true)

    /** Past the last stop: the rest is the direct way. */
    val detoursWalked = walking.copy(
        position = Fix(path[72], bearing = 20f, accuracyMeters = 6f),
        walked = 0.9f,
        stops = rail.map { it.copy(reached = true) },
        next = UpcomingManeuver(index = 9, maneuver = turn.copy(kind = ManeuverKind.Arrive, instruction = "Elmwyn Square"), distanceMeters = 380.0),
        remainingMeters = 380.0,
        remainingSeconds = 290.0,
        extra = ExtraTime.Done,
        reachedCount = 4,
    )

    val arrived = NavigateUiState(route = path, destination = there, arrived = true, reachedCount = 4)
}

private object PreviewActions : NavigateActions {
    override fun onEnd() = Unit
    override fun onShowOthersChange(show: Boolean) = Unit
    override fun onFollowChange(follow: Boolean) = Unit
    override fun onStopClick(id: String) = Unit
    override fun onStopDismiss() = Unit
}
