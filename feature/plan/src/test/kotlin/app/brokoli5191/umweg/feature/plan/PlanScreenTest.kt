package app.brokoli5191.umweg.feature.plan

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.design.theme.UmwegColors
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.route.Route
import kotlin.math.abs
import kotlin.math.roundToInt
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

    /**
     * The node shows in full: assertIsDisplayed passes for a node that is only partly in view. The
     * semantics' bounds are clipped by the node's ancestors, its position and size are not.
     */
    private fun assertWhole(label: String) {
        val node = compose.onNodeWithText(label)
        node.assertIsDisplayed()
        val semantics = node.fetchSemanticsNode()
        val whole = Rect(semantics.positionInRoot, androidx.compose.ui.geometry.Size(semantics.size.width.toFloat(), semantics.size.height.toFloat()))
        assertEquals("\"$label\" is clipped: ${semantics.boundsInRoot} of $whole", whole, semantics.boundsInRoot)
    }

    /** The panel at the largest font scale on a small screen: every part shows, the button too. */
    private fun assertPanelFits(note: RouteNote) {
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        // The cap the screen puts on the panel, not an unbounded one.
                        PlanPanel(state(note), Recorder(), onStart = {}, maxHeight = planPanelMaxHeight(maxHeight, state(note)))
                    }
                }
            }
        }
        val start = compose.onNodeWithText(text(R.string.plan_start).lowercase())
        start.assertIsDisplayed()
        val message = when (note) {
            RouteNote.PlacesFailed -> R.string.plan_note_places_failed
            RouteNote.TooLong -> R.string.plan_note_too_long
            RouteNote.NoPlaces -> R.string.plan_note_no_places
        }
        // The note, and the retry button after a failure, show without scrolling: the panel scrolled
        // to them when they came, and the summary below them is whole.
        compose.onNodeWithText(text(message)).assertIsDisplayed()
        if (note == RouteNote.PlacesFailed) assertWhole(text(R.string.plan_retry).lowercase())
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
    fun theNoteAndItsRetryButtonSitAboveThePinnedSummaryInTheFullWidth() {
        setLargeFontContent { PlanPanel(state(RouteNote.PlacesFailed), Recorder(), onStart = {}) }
        val start = compose.onNodeWithText(text(R.string.plan_start).lowercase()).getBoundsInRoot()
        val note = compose.onNodeWithText(text(R.string.plan_note_places_failed)).getBoundsInRoot()
        val retry = compose.onNodeWithText(text(R.string.plan_retry).lowercase()).getBoundsInRoot()
        // Not in a column beside the start button, where the words ran one to a line. The
        // summary with the button is pinned at the bottom; the note scrolls above it.
        assertTrue("note ${note.bottom} above the button ${start.top}", note.bottom <= start.top)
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
        // The summary with the start button is pinned: no scrolling needed.
        compose.onNodeWithText(text(R.string.plan_start).lowercase()).assertIsDisplayed()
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
            PlanPanel(state(RouteNote.PlacesFailed).copy(detourStop = 0), actions, onStart = {}, maxHeight = 360.dp)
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

    // The screen on small and on sideways windows, at both font scales.

    private fun showScreen(state: PlanUiState, fontScale: Float) {
        compose.setContent {
            UmwegTheme {
                CompositionLocalProvider(
                    LocalInspectionMode provides true,
                    LocalDensity provides Density(LocalDensity.current.density, fontScale = fontScale),
                ) {
                    PlanScreen(state, Recorder(), onStart = {}, onSettings = {})
                }
            }
        }
        compose.waitForIdle()
    }

    private fun assertStartWhole(width: Dp, height: Dp, state: PlanUiState, fontScale: Float, button: Int = R.string.plan_start) {
        showScreen(state, fontScale)
        assertWhole(text(button).lowercase())
        val bounds = compose.onNodeWithText(text(button).lowercase()).getBoundsInRoot()
        assertTrue("the button is ${bounds.top}..${bounds.bottom}", bounds.top >= 0.dp && bounds.bottom <= height)
        assertTrue("the button is ${bounds.left}..${bounds.right}", bounds.left >= 0.dp && bounds.right <= width)
    }

    private val offline = PlanUiState(
        destinationQuery = destination.name,
        destination = destination,
        route = RouteState.Failed(RouteFailure.Unavailable),
    )

    @Test
    fun theStartButtonIsWholeOnASmallPhoneAtFontScale1() = assertStartWhole(360.dp, 640.dp, state(RouteNote.PlacesFailed), 1f)

    @Test
    fun theStartButtonIsWholeOnASmallPhoneAtFontScale2() = assertStartWhole(360.dp, 640.dp, state(RouteNote.PlacesFailed), 2f)

    @Test
    fun theRetryButtonIsWholeOnASmallPhoneAtFontScale2() = assertStartWhole(360.dp, 640.dp, offline, 2f, R.string.plan_retry)

    @Test
    fun theRetryButtonAfterAFailedNoteIsWholeOnASmallPhoneAtFontScale2() =
        assertStartWhole(360.dp, 640.dp, state(RouteNote.PlacesFailed), 2f, R.string.plan_retry)

    @Test
    @Config(qualifiers = "de-w360dp-h640dp")
    fun theGermanRetryButtonAfterAFailedNoteIsWholeOnASmallPhoneAtFontScale2() =
        assertStartWhole(360.dp, 640.dp, state(RouteNote.PlacesFailed), 2f, R.string.plan_retry)

    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land")
    fun theStartButtonIsWholeOnASidewaysPhoneAtFontScale1() = assertStartWhole(891.dp, 411.dp, state(RouteNote.NoPlaces), 1f)

    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land")
    fun theStartButtonIsWholeOnASidewaysPhoneAtFontScale2() = assertStartWhole(891.dp, 411.dp, state(RouteNote.NoPlaces), 2f)

    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land")
    fun theRetryButtonIsWholeOnASidewaysPhoneAtFontScale2() = assertStartWhole(891.dp, 411.dp, offline, 2f, R.string.plan_retry)

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun theStartButtonIsWholeOnASmallSidewaysPhoneAtFontScale2() = assertStartWhole(640.dp, 360.dp, state(RouteNote.PlacesFailed), 2f)

    private fun assertOneColumnAtTheStart(scale: Float) {
        // Without a note: a note is scrolled into view, and at the larger font the header gives way to it.
        showScreen(state(null), scale)
        val column = compose.onNodeWithTag(PlanColumnTag).getBoundsInRoot()
        assertTrue("the column ends at ${column.right}", column.right <= 891.dp / 2 + 8.dp)
        assertEquals(0.dp, column.left)
        assertEquals(411.dp, column.height)
        assertEquals(sideColumnWidth(891.dp, 0.dp), column.width)
        compose.onNodeWithContentDescription(text(R.string.plan_settings)).assertIsDisplayed()
        compose.onNodeWithTag(PanelTag).assertExists()
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun onASidewaysPhoneTheHeaderAndPanelStandInOneColumnAtTheStart() = assertOneColumnAtTheStart(1f)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun theSidewaysColumnStaysHalfTheWindowAtFontScale2() = assertOneColumnAtTheStart(2f)

    // Between the system bars: a 24 dp status bar, and gestures at the bottom (16 dp) or three
    // buttons (48 dp), which stand at the bottom of an upright phone and at a side of one on its side.

    private fun bars(left: Int = 0, right: Int = 0, bottom: Int = 0): WindowInsetsCompat {
        val density = context.resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).roundToInt()
        return WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(24), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(px(left), 0, px(right), px(bottom)))
            .build()
    }

    /** The screen at [fontScale] in each of [cases] in turn, made anew under its [insets] with its [state], then [check]ed. */
    private fun <T> eachCase(cases: List<T>, insets: (T) -> WindowInsetsCompat, state: (T) -> PlanUiState, fontScale: Float, check: (T) -> Unit) {
        var case by mutableStateOf(cases.first())
        compose.setContent {
            key(case) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets(case))) {
                    CompositionLocalProvider(
                        LocalInspectionMode provides true,
                        LocalDensity provides Density(LocalDensity.current.density, fontScale = fontScale),
                    ) {
                        UmwegTheme { PlanScreen(state(case), Recorder(), onStart = {}, onSettings = {}) }
                    }
                }
            }
        }
        for (each in cases) {
            case = each
            compose.waitForIdle()
            check(each)
        }
    }

    private fun noteText(note: RouteNote) = text(
        when (note) {
            RouteNote.PlacesFailed -> R.string.plan_note_places_failed
            RouteNote.TooLong -> R.string.plan_note_too_long
            RouteNote.NoPlaces -> R.string.plan_note_no_places
        },
    )

    /**
     * On a phone on its side at the usual font, a note on the walk is in view without scrolling, as
     * a failure is, and so is the detour control above it, clear of the fade at the column's top:
     * between gesture bars, and with the three buttons at either side. The control's labels lie
     * between the two.
     */
    private fun assertNoteAndSliderInView() {
        val setups = listOf("gesture bars" to bars(bottom = 16), "three buttons at the left" to bars(left = 48), "three buttons at the right" to bars(right = 48))
        val cases = setups.flatMap { setup -> listOf(RouteNote.TooLong, RouteNote.NoPlaces).map { setup to it } }
        val missed = mutableListOf<String>()
        eachCase(cases, { it.first.second }, { state(it.second) }, fontScale = 1f) { (setup, note) ->
            val column = compose.onNode(hasAnyAncestor(hasTestTag(PlanColumnTag)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            val shown = column.getBoundsInRoot()
            val scrolled = column.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() > 0f
            val message = compose.onNodeWithText(noteText(note)).getUnclippedBoundsInRoot()
            if (message.top < shown.top - 0.5.dp || message.bottom > shown.bottom + 0.5.dp) {
                missed += "${setup.first}, $note: the note, at ${message.top}..${message.bottom}, is not in the column's view, ${shown.top}..${shown.bottom}"
            }
            val slider = compose.onNodeWithContentDescription(text(R.string.detour_control)).getUnclippedBoundsInRoot()
            val clear = shown.top + if (scrolled) 24.dp else 0.dp
            if (slider.top < clear) missed += "${setup.first}, $note: the slider, from ${slider.top}, is not in view below $clear"
        }
        assertTrue(missed.joinToString("; "), missed.isEmpty())
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun onASidewaysPhoneANoteAndTheSliderAreInViewBetweenTheBars() = assertNoteAndSliderInView()

    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land")
    fun onASidewaysPhoneTheLongerGermanNoteAndTheSliderAreInViewBetweenTheBars() = assertNoteAndSliderInView()

    /**
     * The cap on the bottom panel is for what it shows: the navigation bar's padding comes on top,
     * a gesture bar's or the three buttons'. Over either, a capped panel shows as much as without.
     */
    @Test
    fun aCappedPanelHasItsWholeCapForWhatItShowsOverEitherNavigationBar() {
        val tooLong = state(RouteNote.TooLong)
        val navigation = listOf(16, 48)
        val expected = navigation.associateWith { planPanelMaxHeight(640.dp, tooLong) + it.dp }
        val seen = mutableMapOf<Int, Dp>()
        eachCase(navigation, { bars(bottom = it) }, { tooLong }, fontScale = 2f) { bar ->
            seen[bar] = compose.onNodeWithTag(PanelTag).getBoundsInRoot().height
        }
        assertTrue(
            "the panel's height over a navigation bar of so many dp: $seen, not $expected",
            navigation.all { abs((seen.getValue(it) - expected.getValue(it)).value) <= 0.5f },
        )
    }

    /**
     * On a small phone at the largest font, with a summary of one line, the panel shows the
     * question and the slider with both its labels over either navigation bar: none of it is left
     * to scroll to.
     */
    @Test
    fun onASmallPhoneAtFontScale2TheSliderShowsWithItsLabelsOverEitherNavigationBar() {
        val navigation = listOf(16, 48)
        val hidden = mutableMapOf<Int, Float>()
        eachCase(navigation, { bars(bottom = it) }, { state(null) }, fontScale = 2f) { bar ->
            val body = compose.onNode(hasAnyAncestor(hasTestTag(PanelTag)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            hidden[bar] = body.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].maxValue()
        }
        assertEquals("what of the panel's body is out of sight, in px, over a navigation bar of so many dp", navigation.associateWith { 0f }, hidden)
    }

    /** What of the note on the walk is cut off where the panel's body ends, if any: its retry button's, or else its text's. */
    private fun noteCut(note: RouteNote): String? {
        val shown = if (note == RouteNote.PlacesFailed) text(R.string.plan_retry).lowercase() else noteText(note)
        val node = compose.onNodeWithText(shown).fetchSemanticsNode()
        val whole = Rect(node.positionInRoot, Size(node.size.width.toFloat(), node.size.height.toFloat()))
        return if (whole == node.boundsInRoot) null else "${node.boundsInRoot} of $whole"
    }

    /** How far the panel's body could still scroll down, in px, past the 7 dp of room it ends with. */
    private fun bodyLeftToScroll(): Float {
        val body = compose.onNode(hasAnyAncestor(hasTestTag(PanelTag)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val range = body.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        return range.maxValue() - range.value() - with(Density(context)) { 7.dp.toPx() }
    }

    /**
     * The bars' padding comes on top of the cap as far as the header leaves room: on a small phone
     * at the largest font, over either navigation bar, with the start field or without, a panel
     * that the padding takes up past its cap leaves room between the header's last field or link
     * and itself for the map's attribution above it: two lines at the largest size it takes and its
     * gap from the panel, 52 dp, as the gallery draws it. Where it leaves more than that and 4 dp
     * of air, all of the padding is on top. The panel is never shorter than its cap for that room,
     * with the padding then inside it: the note on places not loaded, with its larger cap, keeps
     * all of it. The note shows whole, the retry button too.
     */
    @Test
    fun theBarsPaddingComesOnTopOfTheCapAsFarAsTheHeaderAndTheAttributionLeaveRoom() {
        val cases = listOf(RouteNote.PlacesFailed, RouteNote.TooLong).flatMap { note -> listOf(16, 48).flatMap { bar -> listOf(false, true).map { Triple(note, bar, it) } } }
        val missed = mutableListOf<String>()
        eachCase(cases, { bars(bottom = it.second) }, { state(it.first).copy(startFieldShown = it.third) }, fontScale = 2f) { (note, bar, startField) ->
            val fields = compose.onAllNodes(hasSetTextAction())
            val bottoms = (0 until fields.fetchSemanticsNodes().size).map { fields[it].getUnclippedBoundsInRoot().bottom }
            val link = compose.onAllNodesWithText(text(R.string.plan_from_here))
            val header = (bottoms + (0 until link.fetchSemanticsNodes().size).map { link[it].getUnclippedBoundsInRoot().bottom }).max()
            val panel = compose.onNodeWithTag(PanelTag).getBoundsInRoot()
            val cap = planPanelMaxHeight(640.dp, state(note))
            val case = "$note over $bar dp${if (startField) ", with the start field" else ""}"
            if (bottoms.size != (if (startField) 2 else 1)) missed += "$case: ${bottoms.size} fields"
            if (panel.height > cap + 0.5.dp && panel.top - header < 52.dp) missed += "$case: the panel from ${panel.top}, ${panel.top - header} under the header's end at $header"
            if (panel.height < cap + bar.dp - 0.5.dp && panel.top - header > 56.5.dp) missed += "$case: the panel ${panel.height} tall, not its cap, $cap, and the bar's padding on top, with ${panel.top - header} to spare under the header's end"
            if (panel.height < cap - 0.5.dp) missed += "$case: the panel ${panel.height} tall, short of its cap, $cap"
            noteCut(note)?.let { missed += "$case: the note is cut, $it" }
        }
        assertTrue(missed.joinToString("; "), missed.isEmpty())
    }

    /**
     * Where the panel's room shrinks under a note that is in view, the note goes into view again,
     * its retry button whole, with nothing but the room at the body's end below it: here as the
     * window gets shorter, at the largest font, over either navigation bar. A screen made anew
     * goes through the same where its room comes a frame late: the header takes its height a frame
     * after the panel's first.
     */
    @Test
    fun aNoteStaysInViewWhenThePanelsRoomShrinksUnderIt() {
        var bar by mutableStateOf(16)
        var window by mutableStateOf(1f)
        compose.setContent {
            key(bar) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(bars(bottom = bar))) {
                    CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                        UmwegTheme {
                            Box(Modifier.fillMaxWidth().fillMaxHeight(window)) { PlanScreen(state(RouteNote.PlacesFailed), Recorder(), onStart = {}, onSettings = {}) }
                        }
                    }
                }
            }
        }
        val missed = mutableListOf<String>()
        for (each in listOf(16, 48)) {
            window = 1f
            bar = each
            compose.waitForIdle()
            val before = compose.onNodeWithTag(PanelTag).getBoundsInRoot().height
            // From 640 dp to 600.
            window = 600f / 640f
            compose.waitForIdle()
            val after = compose.onNodeWithTag(PanelTag).getBoundsInRoot().height
            if (after >= before) missed += "over $each dp: the panel did not get shorter with the window, from $before to $after"
            noteCut(RouteNote.PlacesFailed)?.let { missed += "over $each dp: the retry button is cut, $it" }
            bodyLeftToScroll().takeIf { it > 0.5f }?.let { missed += "over $each dp: $it px of the body left to scroll to below the note" }
        }
        assertTrue(missed.joinToString("; "), missed.isEmpty())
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

    /**
     * In the column at the side the header scrolls with the suggestions, which end at their last
     * row, with no room after it. Over a 200 dp keyboard the column scrolls: the header does not
     * fit above the keyboard with the suggestions. While any of the last row is out of sight, the
     * column's end fades, with its line; at the very end it does not.
     */
    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun inTheSidewaysColumnTheEndFadesWhileAnyOfTheLastSuggestionIsOutOfSight() {
        val state = PlanUiState(editing = PlanField.Destination, destinationQuery = "Pl", suggestions = suggestions(12) { "Place number $it" })
        val density = context.resources.displayMetrics.density
        val keyboardOpen = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (24 * density).roundToInt(), 0, 0))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, (200 * density).roundToInt()))
            .setVisible(WindowInsetsCompat.Type.ime(), true)
            .build()
        lateinit var colors: UmwegColors
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(keyboardOpen)) {
                    UmwegTheme {
                        colors = UmwegTheme.colors
                        PlanScreen(state, Recorder(), onStart = {}, onSettings = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        val column = compose.onNode(
            hasAnyAncestor(hasTestTag(PlanColumnTag)) and hasAnyDescendant(hasTestTag(SuggestionsTag)) and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
        )
        fun range() = column.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        fun left() = range().let { it.maxValue() - it.value() }
        // On the column's last row of pixels, in the margin beside the suggestions: paper, or the fade's line over it.
        fun end() = column.captureToImage().toPixelMap().let { it[(6 * density).roundToInt(), it.height - 1] }
        val line = colors.hairline.compositeOver(colors.paper)
        fun near(a: Color, b: Color) = maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue)) <= 2f / 255
        val hidden = 4 * density
        assertTrue("the column scrolls by more than ${hidden / density} dp: ${range().maxValue() / density} dp", range().maxValue() > hidden)
        // From wherever the column is, to 4 dp before its end.
        column.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, left() - hidden) }
        compose.waitForIdle()
        assertEquals("what is left to scroll, in px", hidden, left(), 0.5f)
        assertTrue("with 4 dp of the last row out of sight, the end is ${hex(end())}, not the line ${hex(line)}", near(end(), line))
        column.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, hidden) }
        compose.waitForIdle()
        assertEquals("what is left to scroll, in px", 0f, left(), 0.5f)
        assertTrue("at the end, the end is ${hex(end())}, not the paper ${hex(colors.paper)}", near(end(), colors.paper))
    }

    private fun hex(color: Color) = "#%08X".format(color.toArgb())

    // The sideways column's hairline.

    /**
     * Where the sideways column's hairline shows, by direction: the x of the column's last pixel at
     * its end, and the x of the pixels near the column's two edges that show the line, on the row
     * [row] picks from the column's bounds, in px. In each direction the screen is made anew, and
     * its column scrolled by [scrollPx].
     */
    private fun hairlineAt(state: PlanUiState, fontScale: Float = 1f, scrollPx: Float = 0f, row: (Rect) -> Int): Map<LayoutDirection, Pair<Int, List<Int>>> {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        lateinit var colors: UmwegColors
        compose.setContent {
            key(direction) {
                CompositionLocalProvider(
                    LocalInspectionMode provides true,
                    LocalLayoutDirection provides direction,
                    LocalDensity provides Density(LocalDensity.current.density, fontScale = fontScale),
                ) {
                    UmwegTheme {
                        colors = UmwegTheme.colors
                        PlanScreen(state, Recorder(), onStart = {}, onSettings = {})
                    }
                }
            }
        }
        return LayoutDirection.entries.associateWith { shown ->
            direction = shown
            compose.waitForIdle()
            if (scrollPx > 0f) {
                val column = compose.onNode(hasAnyAncestor(hasTestTag(PlanColumnTag)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                val range = column.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
                assertTrue("the column scrolls by more than $scrollPx px: ${range.maxValue()}", range.maxValue() > scrollPx)
                column.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, scrollPx) }
                compose.waitForIdle()
            }
            val bounds = compose.onNodeWithTag(PlanColumnTag).fetchSemanticsNode().boundsInRoot
            val image = compose.onRoot().captureToImage().toPixelMap()
            val line = colors.hairline.compositeOver(colors.paper)
            val y = row(bounds)
            val left = bounds.left.roundToInt()
            val right = bounds.right.roundToInt()
            val edges = ((left - 2)..(left + 2)) + ((right - 3)..(right + 1))
            val lines = edges.filter { x ->
                x in 0 until image.width && image[x, y].let { maxOf(abs(it.red - line.red), abs(it.green - line.green), abs(it.blue - line.blue)) <= 2f / 255 }
            }
            (if (shown == LayoutDirection.Ltr) right - 1 else left) to lines
        }
    }

    /** On its side, the column's hairline stands at its end, between the column and the map, in either direction. */
    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun theSidewaysColumnsHairlineStandsBesideTheMapInEitherDirection() {
        val seen = hairlineAt(PlanUiState()) { ((it.top + it.bottom) / 2).roundToInt() }
        assertEquals("the hairline's x in px, by direction", seen.mapValues { listOf(it.value.first) }, seen.mapValues { it.value.second })
    }

    /** Scrolled, the column fades at its top, under a line: its hairline at the end runs on over the fade. */
    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun theSidewaysColumnsHairlineRunsOverTheFadeAtItsTop() {
        val density = context.resources.displayMetrics.density
        val seen = hairlineAt(state(RouteNote.NoPlaces), fontScale = 2f, scrollPx = 40 * density) { it.top.roundToInt() + (4 * density).roundToInt() }
        assertEquals("the hairline's x in px, 4 dp into the fade, by direction", seen.mapValues { listOf(it.value.first) }, seen.mapValues { it.value.second })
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
