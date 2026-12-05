package app.brokoli5191.umweg.feature.plan

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.route.Route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The parts of the plan screen that do not need the map. With native graphics: the default
 * (legacy) text measuring gives every word a width of a few pixels, which no layout test can use.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class PlanScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun text(id: Int) = context.getString(id)

    private val walk = Route(listOf(Here, There), lengthMeters = 3_412.0, durationSeconds = 2_478.5, maneuvers = emptyList())
    private val destination = Place("test:1", "Fairground", emptyList(), There)

    private fun state(note: RouteNote?) = PlanUiState(
        destinationQuery = destination.name,
        destination = destination,
        route = RouteState.Ready(walk, baselineSeconds = walk.durationSeconds, note = note),
    )

    private class Recorder : PlanActions {
        val editing = mutableListOf<PlanField?>()
        override fun onQueryChange(field: PlanField, text: String) = Unit
        override fun onEditingChange(field: PlanField?) {
            editing += field
        }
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

    @Test
    fun theSettingsGearEndsEditingSoThePlanIsThereWhenTheScreenComesBack() {
        val actions = Recorder()
        var settings = 0
        compose.setContent {
            UmwegTheme {
                PlanHeader(PlanUiState(editing = PlanField.Destination), actions, onSettings = { settings++ })
            }
        }
        compose.onNodeWithContentDescription(text(R.string.plan_settings)).performClick()
        assertEquals(1, settings)
        assertTrue(actions.editing.contains(null))
    }

    @Test
    fun theScreenMapsTheTwoPermissionsToTheAccessLevel() {
        assertEquals(LocationAccess.Granted, accessOf(fine = true, coarse = true))
        assertEquals(LocationAccess.Granted, accessOf(fine = true, coarse = false))
        assertEquals(LocationAccess.Approximate, accessOf(fine = false, coarse = true))
        assertEquals(LocationAccess.NotGranted, accessOf(fine = false, coarse = false))
    }

    @Test
    fun aRoughStartIsSaidAndOnlyRetriedWithThePrecisePermission() {
        val rough = PlanUiState(route = RouteState.Failed(RouteFailure.RoughStart), locationAccess = LocationAccess.Approximate)
        compose.setContent { UmwegTheme { PlanPanel(rough, Recorder(), onStart = {}) } }
        compose.onNodeWithText(text(R.string.plan_failed_rough_start)).assertIsDisplayed()
        assertFalse(canRetry(rough))
        assertTrue(canRetry(rough.copy(locationAccess = LocationAccess.Granted)))
    }

    /** The panel at the largest font scale on a small screen: every part shows, the button too. */
    private fun assertPanelFits(note: RouteNote) {
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        PlanPanel(state(note), Recorder(), onStart = {})
                    }
                }
            }
        }
        val start = compose.onNodeWithText(text(R.string.plan_start).lowercase())
        start.assertIsDisplayed()
        compose.onNodeWithText(text(R.string.plan_detour_heading), ignoreCase = true).assertIsDisplayed()
        val message = when (note) {
            RouteNote.PlacesFailed -> R.string.plan_note_places_failed
            RouteNote.TooLong -> R.string.plan_note_too_long
            RouteNote.NoPlaces -> R.string.plan_note_no_places
        }
        compose.onNodeWithText(text(message)).assertIsDisplayed()
        if (note == RouteNote.PlacesFailed) compose.onNodeWithText(text(R.string.plan_retry).lowercase()).assertIsDisplayed()
        assertTrue(start.getBoundsInRoot().bottom <= 640.dp)
    }

    @Test
    fun theNoteOfPlacesNotLoadedKeepsTheStartButtonOnASmallScreenAtFontScale2() = assertPanelFits(RouteNote.PlacesFailed)

    @Test
    fun theNoteOfAWalkTooLongKeepsTheStartButtonOnASmallScreenAtFontScale2() = assertPanelFits(RouteNote.TooLong)

    @Test
    @Config(qualifiers = "de-w360dp-h640dp")
    fun theLongestGermanNoteKeepsTheStartButtonOnASmallScreenAtFontScale2() = assertPanelFits(RouteNote.NoPlaces)

    // The panel at a large font: capped, scrolling, the note under the summary.

    private fun setLargeFontContent(content: @Composable () -> Unit) {
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() }
                }
            }
        }
    }

    @Test
    fun theNoteAndItsRetryButtonSitBelowTheSummaryInTheFullWidth() {
        setLargeFontContent { PlanPanel(state(RouteNote.PlacesFailed), Recorder(), onStart = {}) }
        val start = compose.onNodeWithText(text(R.string.plan_start).lowercase()).getBoundsInRoot()
        val note = compose.onNodeWithText(text(R.string.plan_note_places_failed)).getBoundsInRoot()
        val retry = compose.onNodeWithText(text(R.string.plan_retry).lowercase()).getBoundsInRoot()
        // Not in a column beside the start button, where the words ran one to a line.
        assertTrue("note ${note.top} below the button ${start.bottom}", note.top >= start.bottom)
        assertTrue("the note uses the width: ${note.width}", note.width > 250.dp)
        assertTrue(retry.top >= note.bottom)
    }

    @Test
    fun aCappedPanelIsNoTallerThanItsCapAndScrollsSoEverythingIsReachable() {
        setLargeFontContent {
            PlanPanel(state(RouteNote.PlacesFailed), Recorder(), onStart = {}, modifier = Modifier.testTag("panel"), maxHeight = 220.dp)
        }
        assertTrue(compose.onNodeWithTag("panel").getBoundsInRoot().height <= 220.dp)
        compose.onNodeWithText(text(R.string.plan_retry).lowercase()).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.plan_start).lowercase()).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theSliderStillDragsInsideTheScrollingPanel() {
        val chosen = mutableListOf<Int>()
        val actions = object : PlanActions by Recorder() {
            override fun onDetourChange(stop: Int) {
                chosen += stop
            }
        }
        setLargeFontContent {
            PlanPanel(state(RouteNote.PlacesFailed).copy(detourStop = 0), actions, onStart = {}, maxHeight = 220.dp)
        }
        compose.onNodeWithContentDescription(text(R.string.detour_control)).performTouchInput { swipeRight() }
        assertEquals(DetourPercents.lastIndex, chosen.lastOrNull())
    }

    @Test
    fun thePlanScreenKeepsAtMostHalfTheWindowForThePanelAndTheHeaderStaysInView() {
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    PlanScreen(state(RouteNote.TooLong), Recorder(), onStart = {}, onSettings = {})
                }
            }
        }
        compose.waitForIdle()
        val panel = compose.onNodeWithTag(PanelTag).getBoundsInRoot()
        assertTrue("the panel is ${panel.height} tall", panel.height <= 320.dp)
        val gear = compose.onNodeWithContentDescription(text(R.string.plan_settings)).getBoundsInRoot()
        assertTrue(gear.bottom <= panel.top)
    }

    // Suggestions.

    private fun suggestions(count: Int, name: (Int) -> String) = List(count) { Place("test:$it", name(it), listOf("Somewhere $it"), There) }

    @Test
    fun aSuggestionsNameMayTakeTwoLines() {
        val long = "Bürgermeister-Schönfelder-Gedächtnisplatz am Alten Schlachthof"
        val state = PlanUiState(editing = PlanField.Destination, destinationQuery = "Bü", suggestions = suggestions(2) { "$long $it" })
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    PlanScreen(state, Recorder(), onStart = {}, onSettings = {})
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onAllNodesWithText("$long 0")[0].fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertEquals(2, layouts.single().lineCount)
    }

    @Test
    fun theSuggestionsEndAboveTheRoomTheMapsAttributionNeeds() {
        val state = PlanUiState(editing = PlanField.Destination, destinationQuery = "Pl", suggestions = suggestions(12) { "Place number $it" })
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    PlanScreen(state, Recorder(), onStart = {}, onSettings = {})
                }
            }
        }
        compose.waitForIdle()
        val list = compose.onNodeWithTag(SuggestionsTag).getBoundsInRoot()
        // Two lines of attribution and the gap under them, which the 640 dp window of this test has below.
        assertTrue("the suggestions end at ${list.bottom}", list.bottom <= 640.dp - 64.dp)
    }

    // Process death.

    @Test
    fun theFieldsOfARestoredPlanShowItsPlaces() {
        val saved = SavedStateHandle()
        Picks(place("Fairground"), place("Station", Here), detourStop = 3, startFieldShown = true).saveTo(saved)
        val viewModel = PlanViewModel(
            FakeGeocoder(), FakeRouter(), FakeLocationSource(), FakePlaces(), FakeVisits(),
            hiddenCategories = MutableStateFlow(emptySet()), language = { "de" }, compute = Dispatchers.Unconfined, saved = saved,
        )
        compose.setContent {
            UmwegTheme {
                val state by viewModel.state.collectAsState()
                PlanHeader(state, viewModel, onSettings = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Fairground").assertIsDisplayed()
        compose.onNodeWithText("Station").assertIsDisplayed()
    }
}
