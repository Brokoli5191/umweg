package app.brokoli5191.umweg.feature.navigate

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.theme.Palette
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

// Previews of every navigation state in the three appearances, right-to-left, in German and in
// the pseudo locales. The places and streets are made up; the map is a placeholder with the route
// sketched on it.

@Preview(name = "walking, paper", showBackground = true)
@Composable
private fun WalkingPaperPreview() = NavigatePreview(Palette.Light, PreviewStates.walking)

@Preview(name = "walking, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WalkingNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.walking)

@Preview(name = "passing, paper, de", showBackground = true, locale = "de")
@Composable
private fun PassingPaperPreview() = NavigatePreview(Palette.Light, PreviewStates.passing)

@Preview(name = "passing, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.passing)

@Preview(name = "passing, rtl", showBackground = true, locale = "ar")
@Composable
private fun PassingRtlPreview() = NavigatePreview(Palette.Light, PreviewStates.passing)

// A stop's name and the next street in scripts the hand font lacks, at the fallback font's own size: made up.

@Preview(name = "passing, other scripts, paper", showBackground = true)
@Composable
private fun PassingScriptsPaperPreview() = NavigatePreview(Palette.Light, PreviewStates.passingScripts)

@Preview(name = "passing, other scripts, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingScriptsNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.passingScripts)

@Preview(name = "passing, other scripts, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingScriptsGreyPreview() = NavigatePreview(Palette.Grey, PreviewStates.passingScripts)

// The phone set to a language the app has no translation for, in a script the hand font lacks: the UI falls back to its
// own language, the distance and the times are written for the phone's, at the fallback font's own size. The
// right-to-left previews above show the same with Arabic-Indic digits.

@Preview(name = "walking, paper, ru", showBackground = true, locale = "ru")
@Composable
private fun WalkingOtherScriptPaperPreview() = NavigatePreview(Palette.Light, PreviewStates.walking)

@Preview(name = "walking, night, ru", showBackground = true, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WalkingOtherScriptNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.walking)

@Preview(name = "walking, grey, ru", showBackground = true, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WalkingOtherScriptGreyPreview() = NavigatePreview(Palette.Grey, PreviewStates.walking)

@Preview(name = "others, moved by hand, paper", showBackground = true)
@Composable
private fun OthersPaperPreview() = NavigatePreview(Palette.Light, PreviewStates.others)

@Preview(name = "others, moved by hand, night, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OthersNightRtlPreview() = NavigatePreview(Palette.Dark, PreviewStates.others)

@Preview(name = "waiting, paper", showBackground = true)
@Composable
private fun WaitingPaperPreview() = NavigatePreview(Palette.Light, PreviewStates.waiting)

@Preview(name = "waiting, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WaitingNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.waiting)

@Preview(name = "rerouting, paper, de", showBackground = true, locale = "de")
@Composable
private fun ReroutingPaperPreview() = NavigatePreview(Palette.Light, PreviewStates.rerouting)

@Preview(name = "rerouting, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReroutingNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.rerouting)

@Preview(name = "detours walked, paper", showBackground = true)
@Composable
private fun DetoursWalkedPaperPreview() = NavigatePreview(Palette.Light, PreviewStates.detoursWalked)

@Preview(name = "detours walked, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetoursWalkedNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.detoursWalked)

@Preview(name = "arrived, paper, de", showBackground = true, locale = "de")
@Composable
private fun ArrivedPaperPreview() = NavigatePreview(Palette.Light, PreviewStates.arrived)

@Preview(name = "arrived, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ArrivedNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.arrived)

@Preview(name = "arrived, rtl", showBackground = true, locale = "ar")
@Composable
private fun ArrivedRtlPreview() = NavigatePreview(Palette.Light, PreviewStates.arrived)

// The grey appearance: every state once.

@Preview(name = "walking, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WalkingGreyPreview() = NavigatePreview(Palette.Grey, PreviewStates.walking)

@Preview(name = "passing, de, grey", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingGreyPreview() = NavigatePreview(Palette.Grey, PreviewStates.passing)

@Preview(name = "others, moved by hand, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OthersGreyPreview() = NavigatePreview(Palette.Grey, PreviewStates.others)

@Preview(name = "waiting, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WaitingGreyPreview() = NavigatePreview(Palette.Grey, PreviewStates.waiting)

@Preview(name = "rerouting, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReroutingGreyPreview() = NavigatePreview(Palette.Grey, PreviewStates.rerouting)

@Preview(name = "detours walked, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetoursWalkedGreyPreview() = NavigatePreview(Palette.Grey, PreviewStates.detoursWalked)

@Preview(name = "arrived, de, grey", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ArrivedGreyPreview() = NavigatePreview(Palette.Grey, PreviewStates.arrived)

@Preview(name = "passing, grey, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.passing)

// At large text the card keeps its picture and a line of the title, and the arrival its button.

@Preview(name = "passing, 360x640, font 2.0", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun PassingLargeFontPreview() = NavigatePreview(Palette.Light, PreviewStates.passing)

@Preview(name = "passing, night, 891x411, font 2.0, de", showBackground = true, widthDp = 891, heightDp = 411, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingLandscapeLargeFontNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.passing)

@Preview(name = "passing, grey, 360x640, font 2.0, de", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingLargeFontGreyPreview() = NavigatePreview(Palette.Grey, PreviewStates.passing)

@Preview(name = "arrived, 360x640, font 2.0, de", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f, locale = "de")
@Composable
private fun ArrivedLargeFontPreview() = NavigatePreview(Palette.Light, PreviewStates.arrived)

// On a short phone on its side at large text the card keeps its least, and the map buttons go beside it.

@Preview(name = "passing, moved by hand, 800x360, font 2.0", showBackground = true, widthDp = 800, heightDp = 360, fontScale = 2f)
@Composable
private fun PassingMovedLandscapeLargeFontPreview() = NavigatePreview(Palette.Light, PreviewStates.passingMoved)

@Preview(name = "passing, moved by hand, night, 800x360, font 2.0, de", showBackground = true, widthDp = 800, heightDp = 360, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingMovedLandscapeLargeFontNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.passingMoved)

@Preview(name = "passing, moved by hand, grey, 800x360, font 2.0, rtl", showBackground = true, widthDp = 800, heightDp = 360, fontScale = 2f, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingMovedLandscapeLargeFontGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.passingMoved)

// On the smallest phones on their side at large text, under a two-line instruction, the map buttons go beside the bar:
// the bar whole at 690 x 320, with only its arrival time at 600 x 320, and without its distance and arrival line at
// 534 x 320, about a 480 x 800 hdpi phone on its side (560 x 320 and 505 x 320 in the grey look, whose Arabic numbers,
// at Material's size, are narrower: its bar is whole down to 597 x 320 and keeps the arrival time down to 513 x 320,
// and the instruction takes two lines down to 499 x 320).

@Preview(name = "long name, moved by hand, 690x320, font 2.0", showBackground = true, widthDp = 690, heightDp = 320, fontScale = 2f)
@Composable
private fun LongNameMovedBesideBarPreview() = NavigatePreview(Palette.Light, PreviewStates.longNameMoved)

@Preview(name = "long name, moved by hand, night, 690x320, font 2.0, de", showBackground = true, widthDp = 690, heightDp = 320, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongNameMovedBesideBarNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.longNameMoved)

@Preview(name = "long name, moved by hand, grey, 690x320, font 2.0, rtl", showBackground = true, widthDp = 690, heightDp = 320, fontScale = 2f, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongNameMovedBesideBarGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.longNameMoved)

@Preview(name = "long name, moved by hand, 600x320, font 2.0", showBackground = true, widthDp = 600, heightDp = 320, fontScale = 2f)
@Composable
private fun LongNameMovedBesideBarArrivalOnlyPreview() = NavigatePreview(Palette.Light, PreviewStates.longNameMoved)

@Preview(name = "long name, moved by hand, night, 600x320, font 2.0, de", showBackground = true, widthDp = 600, heightDp = 320, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongNameMovedBesideBarArrivalOnlyNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.longNameMoved)

@Preview(name = "long name, moved by hand, grey, 560x320, font 2.0, rtl", showBackground = true, widthDp = 560, heightDp = 320, fontScale = 2f, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongNameMovedBesideBarArrivalOnlyGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.longNameMoved)

@Preview(name = "long name, moved by hand, 534x320, font 2.0", showBackground = true, widthDp = 534, heightDp = 320, fontScale = 2f)
@Composable
private fun LongNameMovedBesideBarNoLinePreview() = NavigatePreview(Palette.Light, PreviewStates.longNameMoved)

@Preview(name = "long name, moved by hand, night, 534x320, font 2.0, de", showBackground = true, widthDp = 534, heightDp = 320, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongNameMovedBesideBarNoLineNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.longNameMoved)

@Preview(name = "long name, moved by hand, grey, 505x320, font 2.0, rtl", showBackground = true, widthDp = 505, heightDp = 320, fontScale = 2f, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongNameMovedBesideBarNoLineGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.longNameMoved)

// Where the room between the banner and the bar is lower than the card's least, the card takes all of it, its picture
// lower: a small phone on its side, 640 x 360 dp less a status bar and a 48 dp navigation bar (previews have no bars).
// The grey look is 18 dp lower for about the same room: its Arabic numbers and units, at Material's size, make the
// banner and the bar lower.

@Preview(name = "passing, moved by hand, 640x288", showBackground = true, widthDp = 640, heightDp = 288)
@Composable
private fun PassingMovedBelowLeastPreview() = NavigatePreview(Palette.Light, PreviewStates.passingMoved)

@Preview(name = "passing, moved by hand, night, 640x288, de", showBackground = true, widthDp = 640, heightDp = 288, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingMovedBelowLeastNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.passingMoved)

@Preview(name = "passing, moved by hand, grey, 640x270, rtl", showBackground = true, widthDp = 640, heightDp = 270, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingMovedBelowLeastGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.passingMoved)

// Where the card would be lower than its smallest (a touch target with one line of its title), it does not show: under a
// two-line instruction on a small phone on its side at large text. The stop is still on the map.

@Preview(name = "long name, passing, moved by hand, 640x360, font 2.0", showBackground = true, widthDp = 640, heightDp = 360, fontScale = 2f)
@Composable
private fun LongNamePassingNoRoomPreview() = NavigatePreview(Palette.Light, PreviewStates.longNamePassingMoved)

@Preview(name = "long name, passing, moved by hand, night, 640x360, font 2.0, de", showBackground = true, widthDp = 640, heightDp = 360, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongNamePassingNoRoomNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.longNamePassingMoved)

@Preview(name = "long name, passing, moved by hand, grey, 640x360, font 2.0, rtl", showBackground = true, widthDp = 640, heightDp = 360, fontScale = 2f, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongNamePassingNoRoomGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.longNamePassingMoved)

// Where the bar's whole distance and arrival line does not fit, it keeps the arrival time: a split screen at large text.
// The grey look is 300 x 390: its Arabic numbers, at Material's size, are narrower, and from 312 dp wide its whole line
// is no taller than its arrival time.

@Preview(name = "walking, 360x400, font 2.0", showBackground = true, widthDp = 360, heightDp = 400, fontScale = 2f)
@Composable
private fun WalkingArrivalOnlyPreview() = NavigatePreview(Palette.Light, PreviewStates.walking)

@Preview(name = "walking, night, 360x400, font 2.0, de", showBackground = true, widthDp = 360, heightDp = 400, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WalkingArrivalOnlyNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.walking)

@Preview(name = "walking, grey, 300x390, font 2.0, rtl", showBackground = true, widthDp = 300, heightDp = 390, fontScale = 2f, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WalkingArrivalOnlyGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.walking)

// With a stop to pass, the card outranks the arrival time: where the bar with it would leave the card no room for its
// smallest, the bar leaves out its line. Without a card it keeps the arrival time at these sizes, as above.

@Preview(name = "passing, 360x400, font 2.0", showBackground = true, widthDp = 360, heightDp = 400, fontScale = 2f)
@Composable
private fun PassingOverArrivalPreview() = NavigatePreview(Palette.Light, PreviewStates.passing)

@Preview(name = "passing, night, 360x400, font 2.0, de", showBackground = true, widthDp = 360, heightDp = 400, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingOverArrivalNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.passing)

@Preview(name = "passing, grey, 300x390, font 2.0, rtl", showBackground = true, widthDp = 300, heightDp = 390, fontScale = 2f, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingOverArrivalGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.passing)

// Beside the map buttons the card keeps a readable start of its title, its first three letters: where the attribution's
// "i" in their row would leave it narrower, the "i" goes a gap above the eye, the end button. The smallest phone at large
// text, the map moved by hand. The grey look is 46 dp lower for about the same room: its Arabic numbers and units, at
// Material's size, make the banner and the bar lower.

@Preview(name = "passing, moved by hand, 320x486, font 1.8", showBackground = true, widthDp = 320, heightDp = 486, fontScale = 1.8f)
@Composable
private fun PassingMovedAttributionAbovePreview() = NavigatePreview(Palette.Light, PreviewStates.passingMoved)

@Preview(name = "passing, moved by hand, night, 320x486, font 1.8, de", showBackground = true, widthDp = 320, heightDp = 486, fontScale = 1.8f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingMovedAttributionAboveNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.passingMoved)

@Preview(name = "passing, moved by hand, grey, 320x440, font 1.8, rtl", showBackground = true, widthDp = 320, heightDp = 440, fontScale = 1.8f, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingMovedAttributionAboveGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.passingMoved)

// Where the "i" above the eye would reach under the banner, and leaving out the bar's line would not bring the card either,
// the card does not show, though it would have the height for its smallest: a split screen at a little larger text,
// 360 x 320 dp less a status bar and a 3-button bar at the end (previews have no bars). The grey look is 11 dp lower for
// the same room. The stop is still on the map.

@Preview(name = "passing, moved by hand, 312x296, font 1.3", showBackground = true, widthDp = 312, heightDp = 296, fontScale = 1.3f)
@Composable
private fun PassingMovedTooNarrowPreview() = NavigatePreview(Palette.Light, PreviewStates.passingMoved)

@Preview(name = "passing, moved by hand, night, 312x296, font 1.3, de", showBackground = true, widthDp = 312, heightDp = 296, fontScale = 1.3f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingMovedTooNarrowNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.passingMoved)

@Preview(name = "passing, moved by hand, grey, 312x285, font 1.3, rtl", showBackground = true, widthDp = 312, heightDp = 285, fontScale = 1.3f, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PassingMovedTooNarrowGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.passingMoved)

// Where not even the bar without its line and a row of buttons fit below the banner, the buttons sit over the edges of
// the map's room, and the banner keeps fewer lines of its instruction so that they cover no text: a split screen.

@Preview(name = "long name, moved by hand, 360x320, font 2.0", showBackground = true, widthDp = 360, heightDp = 320, fontScale = 2f)
@Composable
private fun LongNameMovedTooShortPreview() = NavigatePreview(Palette.Light, PreviewStates.longNameMoved)

@Preview(name = "long name, moved by hand, night, 360x320, font 2.0, de", showBackground = true, widthDp = 360, heightDp = 320, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongNameMovedTooShortNightPreview() = NavigatePreview(Palette.Dark, PreviewStates.longNameMoved)

@Preview(name = "long name, moved by hand, grey, 360x320, font 2.0, rtl", showBackground = true, widthDp = 360, heightDp = 320, fontScale = 2f, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongNameMovedTooShortGreyRtlPreview() = NavigatePreview(Palette.Grey, PreviewStates.longNameMoved)

@Preview(name = "passing, pseudo en-XA", showBackground = true, locale = "en-rXA")
@Composable
private fun PassingPseudoPreview() = NavigatePreview(Palette.Light, PreviewStates.passing)

@Preview(name = "detours walked, pseudo ar-XB, night", showBackground = true, locale = "ar-rXB", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetoursWalkedPseudoRtlPreview() = NavigatePreview(Palette.Dark, PreviewStates.detoursWalked)

@Composable
private fun NavigatePreview(palette: Palette, state: NavigateUiState) {
    UmwegTheme(palette) { NavigateScreen(state, PreviewActions) }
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

    /** Passing a stop with a Greek name (the Brightwater fountain), the next street a Hebrew one (Hollow Lane). */
    val passingScripts = passing.copy(
        next = UpcomingManeuver(index = 3, maneuver = turn.copy(instruction = "רחוב הולו"), distanceMeters = 120.0),
        passing = stop(6, Category.Fountain, "Κρήνη Μπράιτγουοτερ", at = 30),
    )

    /** The card up and the map moved by hand: both map buttons show. */
    val passingMoved = passing.copy(following = false)

    /** The next street with a long name, two lines on a phone on its side at large text, and the map moved by hand: both map buttons show. */
    val longNameMoved = walking.copy(
        next = UpcomingManeuver(index = 3, maneuver = turn.copy(instruction = "Quillgate Tower and Brightwater Fountain Footpath"), distanceMeters = 120.0),
        following = false,
    )

    /** The long name with the card up, the map moved by hand. */
    val longNamePassingMoved = longNameMoved.copy(position = passing.position, walked = passing.walked, passing = stops[1])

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
