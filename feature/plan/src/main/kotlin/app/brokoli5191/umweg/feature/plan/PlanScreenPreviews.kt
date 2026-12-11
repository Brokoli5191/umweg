package app.brokoli5191.umweg.feature.plan

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Member
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.STONE_GROUP
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Route
import kotlin.math.PI
import kotlin.math.sin

// Previews of every plan state in the three appearances, right-to-left, in German and in the
// pseudo locales. The places are made up; the map is a placeholder with the route sketched on it.

@Preview(name = "empty, paper", showBackground = true)
@Composable
private fun EmptyPaperPreview() = PlanPreview(Palette.Light, PlanUiState())

@Preview(name = "empty, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmptyNightPreview() = PlanPreview(Palette.Dark, PlanUiState())

@Preview(name = "suggestions, paper, de", showBackground = true, locale = "de")
@Composable
private fun SuggestionsPaperPreview() = PlanPreview(Palette.Light, PreviewStates.suggestions)

@Preview(name = "suggestions, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SuggestionsNightPreview() = PlanPreview(Palette.Dark, PreviewStates.suggestions)

// Names in scripts the hand font lacks, at the fallback font's own size: made up, like all names here.

@Preview(name = "suggestions, other scripts, paper", showBackground = true)
@Composable
private fun SuggestionsScriptsPaperPreview() = PlanPreview(Palette.Light, PreviewStates.suggestionsScripts)

@Preview(name = "suggestions, other scripts, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SuggestionsScriptsNightPreview() = PlanPreview(Palette.Dark, PreviewStates.suggestionsScripts)

@Preview(name = "suggestions, other scripts, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SuggestionsScriptsGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.suggestionsScripts)

@Preview(name = "route, paper, de", showBackground = true, locale = "de")
@Composable
private fun RoutePaperPreview() = PlanPreview(Palette.Light, PreviewStates.route)

@Preview(name = "route, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RouteNightPreview() = PlanPreview(Palette.Dark, PreviewStates.route)

@Preview(name = "route, rtl", showBackground = true, locale = "ar")
@Composable
private fun RouteRtlPreview() = PlanPreview(Palette.Light, PreviewStates.route)

@Preview(name = "planning, paper", showBackground = true)
@Composable
private fun PlanningPaperPreview() = PlanPreview(Palette.Light, PreviewStates.planning)

@Preview(name = "planning, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlanningNightPreview() = PlanPreview(Palette.Dark, PreviewStates.planning)

@Preview(name = "detour, paper, de", showBackground = true, locale = "de")
@Composable
private fun DetourPaperPreview() = PlanPreview(Palette.Light, PreviewStates.detour)

@Preview(name = "detour, night, rtl", showBackground = true, locale = "ar", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetourNightRtlPreview() = PlanPreview(Palette.Dark, PreviewStates.detour)

@Preview(name = "replanning, paper", showBackground = true)
@Composable
private fun ReplanningPaperPreview() = PlanPreview(Palette.Light, PreviewStates.replanning)

@Preview(name = "replanning, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanningNightPreview() = PlanPreview(Palette.Dark, PreviewStates.replanning)

@Preview(name = "replanning the direct walk, paper", showBackground = true)
@Composable
private fun ReplanningDirectPaperPreview() = PlanPreview(Palette.Light, PreviewStates.replanningDirect)

@Preview(name = "replanning the direct walk, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanningDirectNightPreview() = PlanPreview(Palette.Dark, PreviewStates.replanningDirect)

@Preview(name = "replan failed, paper, de", showBackground = true, locale = "de")
@Composable
private fun ReplanFailedPaperPreview() = PlanPreview(Palette.Light, PreviewStates.replanFailed)

@Preview(name = "replan failed, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanFailedNightPreview() = PlanPreview(Palette.Dark, PreviewStates.replanFailed)

@Preview(name = "replan after a failure, paper", showBackground = true)
@Composable
private fun ReplanAfterFailurePaperPreview() = PlanPreview(Palette.Light, PreviewStates.replanAfterFailure)

@Preview(name = "replan after a failure, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanAfterFailureNightPreview() = PlanPreview(Palette.Dark, PreviewStates.replanAfterFailure)

@Preview(name = "stones on the route, paper", showBackground = true)
@Composable
private fun StonesPaperPreview() = PlanPreview(Palette.Light, PreviewStates.stones)

@Preview(name = "stones on the route, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StonesNightPreview() = PlanPreview(Palette.Dark, PreviewStates.stones)

@Preview(name = "no start, paper", showBackground = true)
@Composable
private fun NoStartPaperPreview() = PlanPreview(Palette.Light, PreviewStates.noStart)

@Preview(name = "offline, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OfflineNightPreview() = PlanPreview(Palette.Dark, PreviewStates.offline)

@Preview(name = "no places loaded, paper", showBackground = true)
@Composable
private fun PlacesFailedPaperPreview() = PlanPreview(Palette.Light, PreviewStates.placesFailed)

@Preview(name = "no places loaded, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlacesFailedNightPreview() = PlanPreview(Palette.Dark, PreviewStates.placesFailed)

@Preview(name = "too long, paper, de", showBackground = true, locale = "de")
@Composable
private fun TooLongPaperPreview() = PlanPreview(Palette.Light, PreviewStates.tooLong)

@Preview(name = "too long, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TooLongNightPreview() = PlanPreview(Palette.Dark, PreviewStates.tooLong)

@Preview(name = "no places worth it, paper", showBackground = true)
@Composable
private fun NoPlacesPaperPreview() = PlanPreview(Palette.Light, PreviewStates.noPlaces)

@Preview(name = "no places worth it, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPlacesNightPreview() = PlanPreview(Palette.Dark, PreviewStates.noPlaces)

@Preview(name = "no places loaded, 360x640, font 2.0", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun PlacesFailedLargeFontPreview() = PlanPreview(Palette.Light, PreviewStates.placesFailed)

@Preview(name = "no places loaded, night, 360x640, font 2.0, de", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlacesFailedLargeFontNightPreview() = PlanPreview(Palette.Dark, PreviewStates.placesFailed)

@Preview(name = "already there, paper", showBackground = true)
@Composable
private fun AlreadyTherePaperPreview() = PlanPreview(Palette.Light, PreviewStates.alreadyThere)

@Preview(name = "already there, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AlreadyThereNightPreview() = PlanPreview(Palette.Dark, PreviewStates.alreadyThere)

@Preview(name = "no position, retry, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPositionNightPreview() = PlanPreview(Palette.Dark, PreviewStates.noPosition)

@Preview(name = "rough start, paper, de", showBackground = true, locale = "de")
@Composable
private fun RoughStartPaperPreview() = PlanPreview(Palette.Light, PreviewStates.roughStart)

@Preview(name = "rough start, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RoughStartNightPreview() = PlanPreview(Palette.Dark, PreviewStates.roughStart)

// The grey appearance: every state once.

@Preview(name = "empty, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmptyGreyPreview() = PlanPreview(Palette.Grey, PlanUiState())

@Preview(name = "suggestions, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SuggestionsGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.suggestions)

@Preview(name = "route, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RouteGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.route)

@Preview(name = "planning, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlanningGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.planning)

@Preview(name = "detour, de, grey", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetourGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.detour)

@Preview(name = "replanning, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanningGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.replanning)

@Preview(name = "replanning the direct walk, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanningDirectGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.replanningDirect)

@Preview(name = "replan failed, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanFailedGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.replanFailed)

@Preview(name = "replan after a failure, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanAfterFailureGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.replanAfterFailure)

@Preview(name = "stones on the route, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StonesGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.stones)

@Preview(name = "no start, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoStartGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.noStart)

@Preview(name = "offline, de, grey", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OfflineGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.offline)

@Preview(name = "no places loaded, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlacesFailedGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.placesFailed)

@Preview(name = "too long, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TooLongGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.tooLong)

@Preview(name = "no places worth it, de, grey", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPlacesGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.noPlaces)

@Preview(name = "already there, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AlreadyThereGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.alreadyThere)

@Preview(name = "no position, retry, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoPositionGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.noPosition)

@Preview(name = "rough start, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RoughStartGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.roughStart)

@Preview(name = "no places loaded, grey, 360x640, font 2.0", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlacesFailedLargeFontGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.placesFailed)

// Upright, under the status bar and over the gesture bar, at the largest font: the panel's cap is
// for what it shows, the bar's padding comes on top, and the slider shows with both its labels.

@Preview(name = "route, bars, 360x640, font 2.0, paper", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun RouteBarsLargeFontPaperPreview() = UprightPreview(Palette.Light, PreviewStates.route)

@Preview(name = "route, bars, 360x640, font 2.0, night", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RouteBarsLargeFontNightPreview() = UprightPreview(Palette.Dark, PreviewStates.route)

@Preview(name = "route, bars, 360x640, font 2.0, grey", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RouteBarsLargeFontGreyPreview() = UprightPreview(Palette.Grey, PreviewStates.route)

// Over three buttons, with the start field, at the largest font: the note on places not loaded
// takes the panel up as far as the header and the map's attribution above the panel leave it.

@Preview(name = "no places loaded, start field, three buttons, 360x640, font 2.0, paper", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun PlacesFailedThreeButtonsPaperPreview() = UprightPreview(Palette.Light, PreviewStates.placesFailedStart, ThreeButtons)

@Preview(name = "no places loaded, start field, three buttons, 360x640, font 2.0, night, de", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlacesFailedThreeButtonsNightPreview() = UprightPreview(Palette.Dark, PreviewStates.placesFailedStart, ThreeButtons)

@Preview(name = "no places loaded, start field, three buttons, 360x640, font 2.0, grey", showBackground = true, widthDp = 360, heightDp = 640, fontScale = 2f, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlacesFailedThreeButtonsGreyPreview() = UprightPreview(Palette.Grey, PreviewStates.placesFailedStart, ThreeButtons)

// Failures are in red ink in every appearance (docs/SPEC.md, section 2); "nothing found" is not one.

@Preview(name = "search failed, paper", showBackground = true)
@Composable
private fun SearchFailedPaperPreview() = PlanPreview(Palette.Light, PreviewStates.searchFailed)

@Preview(name = "search failed, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchFailedNightPreview() = PlanPreview(Palette.Dark, PreviewStates.searchFailed)

@Preview(name = "search failed, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchFailedGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.searchFailed)

@Preview(name = "nothing found, paper, de", showBackground = true, locale = "de")
@Composable
private fun NothingFoundPaperPreview() = PlanPreview(Palette.Light, PreviewStates.nothingFound)

@Preview(name = "nothing found, night, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NothingFoundNightPreview() = PlanPreview(Palette.Dark, PreviewStates.nothingFound)

@Preview(name = "nothing found, grey, de", showBackground = true, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NothingFoundGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.nothingFound)

@Preview(name = "no way, paper, de", showBackground = true, locale = "de")
@Composable
private fun NoRoutePaperPreview() = PlanPreview(Palette.Light, PreviewStates.noRoute)

@Preview(name = "no way, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoRouteNightPreview() = PlanPreview(Palette.Dark, PreviewStates.noRoute)

@Preview(name = "no way, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoRouteGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.noRoute)

@Preview(name = "too far, paper", showBackground = true)
@Composable
private fun TooFarPaperPreview() = PlanPreview(Palette.Light, PreviewStates.tooFar)

@Preview(name = "too far, night", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TooFarNightPreview() = PlanPreview(Palette.Dark, PreviewStates.tooFar)

@Preview(name = "too far, grey", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TooFarGreyPreview() = PlanPreview(Palette.Grey, PreviewStates.tooFar)

@Preview(name = "suggestions, pseudo en-XA", showBackground = true, locale = "en-rXA")
@Composable
private fun SuggestionsPseudoPreview() = PlanPreview(Palette.Light, PreviewStates.suggestions)

@Preview(name = "replanning, pseudo ar-XB, night", showBackground = true, locale = "ar-rXB", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReplanningPseudoRtlPreview() = PlanPreview(Palette.Dark, PreviewStates.replanning)

// On its side, under the status bar and over the gesture bar, a note on the walk shows without
// scrolling, as a failure does: the column scrolls the least that brings it into view, with the
// slider above it, and the header gives way to them.

@Preview(name = "too long, on its side, paper", showBackground = true, widthDp = 891, heightDp = 411)
@Composable
private fun SidewaysTooLongPaperPreview() = SidewaysPreview(Palette.Light, PreviewStates.tooLong)

@Preview(name = "too long, on its side, night, de", showBackground = true, widthDp = 891, heightDp = 411, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysTooLongNightPreview() = SidewaysPreview(Palette.Dark, PreviewStates.tooLong)

@Preview(name = "too long, on its side, grey", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysTooLongGreyPreview() = SidewaysPreview(Palette.Grey, PreviewStates.tooLong)

// On its side, under the status bar and over the gesture bar: the header and the suggestions in a
// column at the start. With the keyboard open the column scrolls the field to its top, and the
// suggestions fill the room under it, down to the keyboard, here a plain block.

@Preview(name = "suggestions, on its side, paper", showBackground = true, widthDp = 891, heightDp = 411)
@Composable
private fun SidewaysSuggestionsPaperPreview() = SidewaysPreview(Palette.Light, PreviewStates.suggestions)

@Preview(name = "suggestions, on its side, night", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysSuggestionsNightPreview() = SidewaysPreview(Palette.Dark, PreviewStates.suggestions)

@Preview(name = "suggestions, on its side, grey", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysSuggestionsGreyPreview() = SidewaysPreview(Palette.Grey, PreviewStates.suggestions)

@Preview(name = "suggestions, on its side, keyboard, paper", showBackground = true, widthDp = 891, heightDp = 411)
@Composable
private fun SidewaysKeyboardPaperPreview() = SidewaysPreview(Palette.Light, PreviewStates.suggestions, keyboardDp = SidewaysKeyboard)

@Preview(name = "suggestions, on its side, keyboard, night, de", showBackground = true, widthDp = 891, heightDp = 411, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysKeyboardNightPreview() = SidewaysPreview(Palette.Dark, PreviewStates.suggestions, keyboardDp = SidewaysKeyboard)

@Preview(name = "suggestions, on its side, keyboard, grey", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysKeyboardGreyPreview() = SidewaysPreview(Palette.Grey, PreviewStates.suggestions, keyboardDp = SidewaysKeyboard)

@Preview(name = "suggestions, on its side, keyboard, font 2.0, de", showBackground = true, widthDp = 891, heightDp = 411, fontScale = 2f, locale = "de")
@Composable
private fun SidewaysKeyboardLargeFontPreview() = SidewaysPreview(Palette.Light, PreviewStates.suggestions, keyboardDp = SidewaysKeyboard)

@Preview(name = "start field, on its side, keyboard, paper", showBackground = true, widthDp = 891, heightDp = 411)
@Composable
private fun SidewaysStartKeyboardPaperPreview() = SidewaysPreview(Palette.Light, PreviewStates.startSuggestions, keyboardDp = SidewaysKeyboard)

@Preview(name = "start field, on its side, keyboard, night", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysStartKeyboardNightPreview() = SidewaysPreview(Palette.Dark, PreviewStates.startSuggestions, keyboardDp = SidewaysKeyboard)

@Preview(name = "start field, on its side, keyboard, grey", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysStartKeyboardGreyPreview() = SidewaysPreview(Palette.Grey, PreviewStates.startSuggestions, keyboardDp = SidewaysKeyboard)

@Preview(name = "nothing found, on its side, keyboard, paper, de", showBackground = true, widthDp = 891, heightDp = 411, locale = "de")
@Composable
private fun SidewaysNothingFoundKeyboardPaperPreview() = SidewaysPreview(Palette.Light, PreviewStates.nothingFound, keyboardDp = SidewaysKeyboard)

@Preview(name = "nothing found, on its side, keyboard, night", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysNothingFoundKeyboardNightPreview() = SidewaysPreview(Palette.Dark, PreviewStates.nothingFound, keyboardDp = SidewaysKeyboard)

@Preview(name = "nothing found, on its side, keyboard, grey", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysNothingFoundKeyboardGreyPreview() = SidewaysPreview(Palette.Grey, PreviewStates.nothingFound, keyboardDp = SidewaysKeyboard)

@Preview(name = "search failed, on its side, keyboard, paper", showBackground = true, widthDp = 891, heightDp = 411)
@Composable
private fun SidewaysSearchFailedKeyboardPaperPreview() = SidewaysPreview(Palette.Light, PreviewStates.searchFailed, keyboardDp = SidewaysKeyboard)

@Preview(name = "search failed, on its side, keyboard, night, de", showBackground = true, widthDp = 891, heightDp = 411, locale = "de", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysSearchFailedKeyboardNightPreview() = SidewaysPreview(Palette.Dark, PreviewStates.searchFailed, keyboardDp = SidewaysKeyboard)

@Preview(name = "search failed, on its side, keyboard, grey", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysSearchFailedKeyboardGreyPreview() = SidewaysPreview(Palette.Grey, PreviewStates.searchFailed, keyboardDp = SidewaysKeyboard)

@Preview(name = "searching, on its side, keyboard, paper, de", showBackground = true, widthDp = 891, heightDp = 411, locale = "de")
@Composable
private fun SidewaysSearchingKeyboardPaperPreview() = SidewaysPreview(Palette.Light, PreviewStates.searching, keyboardDp = SidewaysKeyboard)

@Preview(name = "searching, on its side, keyboard, night", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysSearchingKeyboardNightPreview() = SidewaysPreview(Palette.Dark, PreviewStates.searching, keyboardDp = SidewaysKeyboard)

@Preview(name = "searching, on its side, keyboard, grey", showBackground = true, widthDp = 891, heightDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SidewaysSearchingKeyboardGreyPreview() = SidewaysPreview(Palette.Grey, PreviewStates.searching, keyboardDp = SidewaysKeyboard)

@Composable
private fun PlanPreview(palette: Palette, state: PlanUiState) {
    UmwegTheme(palette) { PlanScreen(state, PreviewActions, onStart = {}, onSettings = {}) }
}

/** On a phone on its side, with its bars, and over the keyboard unless [keyboardDp] is 0. */
@Composable
private fun SidewaysPreview(palette: Palette, state: PlanUiState, keyboardDp: Int = 0) {
    UmwegTheme(palette) {
        WithBars(keyboardDp) { PlanScreen(state, PreviewActions, onStart = {}, onSettings = {}) }
    }
}

/** On an upright phone, with its bars: a gesture bar, or a navigation bar [navigationDp] tall. */
@Composable
private fun UprightPreview(palette: Palette, state: PlanUiState, navigationDp: Int = GestureBar) {
    UmwegTheme(palette) {
        WithBars(keyboardDp = 0, navigationDp = navigationDp) { PlanScreen(state, PreviewActions, onStart = {}, onSettings = {}) }
    }
}

/** A keyboard on a phone on its side, with its row of suggested words, in dp. */
private const val SidewaysKeyboard = 200

/** The navigation bar's height with gestures, and with three buttons, in dp. */
private const val GestureBar = 16
private const val ThreeButtons = 48

/**
 * [content] under a 24 dp status bar, over a navigation bar [navigationDp] tall and, unless
 * [keyboardDp] is 0, over an open keyboard that tall, drawn as a plain block. On a phone the window
 * tells the screen about them as insets; a preview's window has none, so a view in between hands
 * its content made-up ones.
 */
@Composable
private fun WithBars(keyboardDp: Int, navigationDp: Int = GestureBar, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val insets = with(density) {
        WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 24.dp.roundToPx(), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigationDp.dp.roundToPx()))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboardDp.dp.roundToPx()))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboardDp > 0)
            .build()
            .toWindowInsets()!!
    }
    val current by rememberUpdatedState(content)
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { context ->
                object : AbstractComposeView(context) {
                    @Composable
                    override fun Content() = current()

                    override fun dispatchApplyWindowInsets(platform: android.view.WindowInsets): android.view.WindowInsets {
                        for (i in 0 until childCount) getChildAt(i).dispatchApplyWindowInsets(android.view.WindowInsets(insets))
                        return WindowInsetsCompat.CONSUMED.toWindowInsets()!!
                    }

                    // The screen asks for the insets when it is attached.
                    @Deprecated("Deprecated in Java")
                    override fun requestFitSystemWindows() {
                        dispatchApplyWindowInsets(insets)
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (keyboardDp > 0) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(keyboardDp.dp).background(UmwegTheme.colors.inkMuted))
        }
    }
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

    /** A search typed in Greek, and one made-up name (Elmwyn) in Greek, Hebrew, Thai and with signs the hand font lacks. */
    val suggestionsScripts = PlanUiState(
        destinationQuery = "Ελμ",
        editing = PlanField.Destination,
        suggestions = listOf(
            Place("preview:s1", "Πλατεία Έλμγουιν", listOf("Οδός Λάρκμουρ 3", "Έλμγουιν"), LatLon(47.011, 9.021)),
            Place("preview:s2", "גן אלמווין", listOf("רחוב לרקמור 3", "אלמווין"), LatLon(47.012, 9.022)),
            Place("preview:s3", "สวนเอลมวิน", listOf("ซอย 3", "เอลมวิน"), LatLon(47.013, 9.023)),
            Place("preview:s4", "Elmwyn Steps ★", listOf("Quillgate № 3", "Larkmoor"), LatLon(47.014, 9.024)),
        ),
    )

    /** The search did not answer. */
    val searchFailed = PlanUiState(destinationQuery = "Elm", editing = PlanField.Destination, search = SearchStatus.Failed)

    val nothingFound = searchFailed.copy(search = SearchStatus.NoResults)

    /** A first search under way: rows to come, which a preview shows at once. */
    val searching = searchFailed.copy(search = SearchStatus.Searching)

    /** The start typed, with the destination picked. */
    val startSuggestions = PlanUiState(
        destinationQuery = there.name,
        destination = there,
        startFieldShown = true,
        startQuery = "Elm",
        editing = PlanField.Start,
        suggestions = suggestions.suggestions.drop(1),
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

    /**
     * The slider moved: until the new walk is there, the last one's numbers stay, faded, and the
     * map shows the direct walk, dashed, without the last walk's route or stops.
     */
    val replanning = detour.copy(detourStop = 4, replanning = true, stops = emptyList())

    /** The slider moved off the direct walk: it shows dashed until the new walk is there. */
    val replanningDirect = route.copy(detourStop = 3, replanning = true, baseline = path)

    /** The router did not answer for the new walk: the direct walk stays, dashed, and it can be tried again. */
    val replanFailed = detour.copy(detourStop = 4, route = RouteState.Failed(RouteFailure.Unavailable), stops = emptyList())

    /** Tried again, or the slider moved, after that: no numbers to keep, the walk is being planned; the direct walk stays. */
    val replanAfterFailure = replanFailed.copy(route = RouteState.Planning)

    /** Two stumbling stones on the detour, drawn like its stops (a bundle of three, and one alone). */
    val stones = detour.copy(
        stones = listOf(
            Poi(
                id = "preview:stones:3",
                category = Category.Historic,
                position = detourPath[34],
                attribution = Attribution(SourceKind.OpenStreetMap, "ODbL"),
                group = STONE_GROUP,
                members = listOf("Ada Venmore", "Bram Hollin", "Cora Lindqvar").mapIndexed { i, name -> Member("preview:stone:$i", name) },
            ),
            Poi(
                id = "preview:stone",
                category = Category.Historic,
                position = detourPath[61],
                attribution = Attribution(SourceKind.OpenStreetMap, "ODbL"),
                group = STONE_GROUP,
            ),
        ),
    )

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

    /** The same, with the start field shown. */
    val placesFailedStart = placesFailed.copy(startFieldShown = true)

    val tooLong = placesFailed.copy(route = RouteState.Ready(walk, baselineSeconds = walk.durationSeconds, note = RouteNote.TooLong))

    val noPlaces = placesFailed.copy(route = RouteState.Ready(walk, baselineSeconds = walk.durationSeconds, note = RouteNote.NoPlaces))

    val alreadyThere = route.copy(route = RouteState.Failed(RouteFailure.AlreadyThere))

    /** Only the approximate permission: no start from the position; the start can be typed. */
    val roughStart = noStart.copy(locationAccess = LocationAccess.Approximate, route = RouteState.Failed(RouteFailure.RoughStart))

    /** Permission given, no position came: the start can be typed, or the position tried again. */
    val noPosition = noStart.copy(locationAccess = LocationAccess.Granted)

    val offline = route.copy(route = RouteState.Failed(RouteFailure.Unavailable))

    val noRoute = route.copy(route = RouteState.Failed(RouteFailure.NoRoute))

    val tooFar = route.copy(route = RouteState.Failed(RouteFailure.TooFar))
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
