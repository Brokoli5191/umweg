package app.brokoli5191.umweg.feature.plan

import android.content.Context
import android.view.View
import android.view.WindowInsetsAnimation
import android.view.animation.LinearInterpolator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.route.Route
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The suggestions in the column at the side of a phone on its side (891 x 411 dp), under a 24 dp
 * status bar and over a 16 dp gesture bar, with the keyboard open or closed. With a 200 dp
 * keyboard the column shows 187 dp: less than the header and a suggestion, so the column scrolls
 * the field being edited to its top, and the suggestions fill the room under it, down to the
 * keyboard. In the 891 x 411 dp window the side column is 440 dp wide.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w891dp-h411dp-land")
class SidewaysSuggestionsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val density get() = context.resources.displayMetrics.density

    private var state by mutableStateOf(PlanUiState())
    private var keyboard by mutableIntStateOf(0)

    /** The view the screen is in, under the insets override: the window's keyboard animations reach it. */
    private lateinit var view: View

    private class Actions : PlanActions {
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

    private fun places(count: Int) = List(count) { Place("test:$it", "Place number $it", listOf("Somewhere $it"), There) }

    private val typing = PlanUiState(editing = PlanField.Destination, destinationQuery = "Pl")
    private val typingTheStart = PlanUiState(
        editing = PlanField.Start,
        startFieldShown = true,
        startQuery = "Pl",
        destinationQuery = "Fairground",
        destination = Place("test:fair", "Fairground", emptyList(), There),
    )

    /** What the screen shows once a place is picked: the panel with the route, no field edited. */
    private val planned = Place("test:fair", "Fairground", emptyList(), There).let { picked ->
        val walk = Route(listOf(Here, There), lengthMeters = 3_412.0, durationSeconds = 2_478.5, maneuvers = emptyList())
        PlanUiState(destinationQuery = picked.name, destination = picked, route = RouteState.Ready(walk, baselineSeconds = walk.durationSeconds))
    }

    /** The bars, and the keyboard's inset, which includes the gesture bar, as a phone reports it. */
    private fun insets(keyboardDp: Int): WindowInsetsCompat {
        fun px(dp: Int) = (dp * density).roundToInt()
        return WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(StatusBar), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, px(GestureBar)))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px(keyboardDp)))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboardDp > 0)
            .build()
    }

    /** Draws [first], with a keyboard [keyboardDp] tall, which [keyboard] changes from then on, as [state] does the screen. */
    private fun show(first: PlanUiState, keyboardDp: Int, fontScale: Float = 1f) {
        state = first
        keyboard = keyboardDp
        compose.setContent { Screen(state, keyboard, fontScale) }
        compose.waitForIdle()
    }

    @Composable
    private fun Screen(shown: PlanUiState, keyboardDp: Int, fontScale: Float) {
        // The insets override draws in a view of its own, which would keep what the screen saves to
        // itself: the screen keeps it in the registry outside, which a StateRestorationTester saves.
        val registry = LocalSaveableStateRegistry.current
        CompositionLocalProvider(LocalInspectionMode provides true) {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.WindowInsets(insets(keyboardDp)) then DeviceConfigurationOverride.FontScale(fontScale),
            ) {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    val root = LocalView.current
                    SideEffect { view = root }
                    UmwegTheme { PlanScreen(shown, Actions(), onStart = {}, onSettings = {}) }
                }
            }
        }
    }

    /**
     * Slides the keyboard to [toDp] as a phone does from API 30: the window says where the keyboard
     * goes, then draws it at each of [frames] on its way there, then ends the animation. [eachFrame]
     * looks at the screen after each frame.
     */
    private fun slideKeyboard(toDp: Int, frames: List<Int>, eachFrame: (Int) -> Unit = {}) {
        val tallest = (maxOf(keyboard, toDp) * density).roundToInt()
        val animation = WindowInsetsAnimation(android.view.WindowInsets.Type.ime(), LinearInterpolator(), 250)
        compose.runOnIdle { view.dispatchWindowInsetsAnimationPrepare(animation) }
        keyboard = toDp
        compose.waitForIdle()
        compose.runOnIdle {
            val bounds = WindowInsetsAnimation.Bounds(android.graphics.Insets.NONE, android.graphics.Insets.of(0, 0, 0, tallest))
            view.dispatchWindowInsetsAnimationStart(animation, bounds)
        }
        frames.forEachIndexed { i, frame ->
            compose.runOnIdle {
                animation.fraction = (i + 1f) / frames.size
                view.dispatchWindowInsetsAnimationProgress(insets(frame).toWindowInsets()!!, listOf(animation))
            }
            compose.waitForIdle()
            eachFrame(frame)
        }
        compose.runOnIdle { view.dispatchWindowInsetsAnimationEnd(animation) }
        compose.waitForIdle()
    }

    /** The part of the column that scrolls: the header and the suggestions, not the list in their card. */
    private val column: SemanticsNodeInteraction
        get() = compose.onNode(
            hasAnyAncestor(hasTestTag(PlanColumnTag)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and
                !hasAnyAncestor(hasTestTag(SuggestionsTag)),
        )

    private fun field(query: String = "Pl") = compose.onNode(hasSetTextAction() and hasText(query))

    private fun scrolled(): Dp = (column.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() / density).dp
    private fun canScroll(): Dp = (column.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].maxValue() / density).dp

    /** Within a pixel. */
    private fun assertAt(message: String, expected: Dp, actual: Dp) = assertEquals(message, expected.value, actual.value, 1 / density)

    private fun assertFieldAndSuggestionsInView(query: String = "Pl") {
        val view = column.getBoundsInRoot()
        assertAt("the column's top, below the status bar", StatusBar.dp, view.top)
        assertAt("the column's end, above the keyboard", (Window - keyboard).dp, view.bottom)
        assertAt("the edited field's top: the column's top", view.top, field(query).getUnclippedBoundsInRoot().top)
        assertAt("the suggestions' end: the column's end", view.bottom, compose.onNodeWithTag(SuggestionsTag).getUnclippedBoundsInRoot().bottom)
    }

    @Test
    fun underAStatusBarTheColumnDoesNotScrollWhileTheSuggestionsShow() {
        show(typing.copy(suggestions = places(12)), keyboardDp = 0)
        assertAt("how far the column scrolls", 0.dp, canScroll())
        // And the suggestions take the room there is, down to the gesture bar.
        assertAt("the suggestions' end", (Window - GestureBar).dp, compose.onNodeWithTag(SuggestionsTag).getUnclippedBoundsInRoot().bottom)
    }

    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land")
    fun underAStatusBarTheColumnDoesNotScrollWhileTheSuggestionsShowAtFontScale2() {
        show(typing.copy(suggestions = places(12)), keyboardDp = 0, fontScale = 2f)
        assertAt("how far the column scrolls", 0.dp, canScroll())
    }

    @Test
    fun withTheKeyboardOpenTheFieldAndTheSuggestionsComeIntoView() {
        show(typing, keyboardDp = 200)
        field().requestFocus()
        state = typing.copy(suggestions = places(12))
        compose.waitForIdle()
        assertFieldAndSuggestionsInView()
        // The keyboard's focus stays where it was.
        field().assertIsFocused()
    }

    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land")
    fun withTheKeyboardOpenTheFieldAndTheSuggestionsComeIntoViewAtFontScale2() {
        show(typing, keyboardDp = 200, fontScale = 2f)
        field().requestFocus()
        state = typing.copy(suggestions = places(12))
        compose.waitForIdle()
        assertFieldAndSuggestionsInView()
        field().assertIsFocused()
    }

    @Test
    fun withTheKeyboardOpenTheStartFieldAndItsSuggestionsComeIntoView() {
        show(typingTheStart, keyboardDp = 200)
        state = typingTheStart.copy(suggestions = places(12))
        compose.waitForIdle()
        assertFieldAndSuggestionsInView()
    }

    @Test
    fun whenTheKeyboardOpensOverTheSuggestionsTheyComeIntoView() {
        show(typing.copy(suggestions = places(12)), keyboardDp = 0)
        keyboard = 200
        compose.waitForIdle()
        assertFieldAndSuggestionsInView()
    }

    /** A first answer that is short, "nothing found", takes the room all the same: more places later fit under the field. */
    @Test
    fun aShortFirstAnswerLeavesTheRoomForMorePlaces() {
        show(typing, keyboardDp = 200)
        state = typing.copy(search = SearchStatus.NoResults)
        compose.waitForIdle()
        state = typing.copy(destinationQuery = "Pla", suggestions = places(12))
        compose.waitForIdle()
        assertFieldAndSuggestionsInView()
    }

    /** Whatever the field brings, more places, fewer, none, or nothing to say, the column stays where it is. */
    @Test
    fun typingDoesNotMoveTheColumn() {
        show(typing, keyboardDp = 200)
        state = typing.copy(suggestions = places(12))
        compose.waitForIdle()
        val at = scrolled()
        val steps = listOf(
            "one place" to typing.copy(destinationQuery = "Pla", suggestions = places(1)),
            "nothing found" to typing.copy(destinationQuery = "Plaq", search = SearchStatus.NoResults),
            "a search under way" to typing.copy(destinationQuery = "Pla", search = SearchStatus.Searching),
            "too few letters to search" to typing.copy(destinationQuery = "P"),
            "an empty field" to typing.copy(destinationQuery = ""),
            "places again" to typing.copy(destinationQuery = "Pl", suggestions = places(12)),
        )
        val seen = steps.map { (what, step) ->
            state = step
            compose.waitForIdle()
            what to scrolled()
        }
        assertEquals("how far the column is scrolled, step by step", steps.map { (what, _) -> what to at }, seen)
        assertFieldAndSuggestionsInView()
    }

    /** By hand, or by TalkBack, the column scrolls back up to the header, and stays there while the field changes. */
    @Test
    fun theColumnScrolledBackUpStaysThere() {
        show(typing, keyboardDp = 200)
        field().requestFocus()
        state = typing.copy(suggestions = places(12))
        compose.waitForIdle()
        val down = scrolled()
        val gear = compose.onNodeWithContentDescription(context.getString(R.string.plan_settings))
        gear.performScrollTo()
        compose.waitForIdle()
        val up = scrolled()
        assertTrue("the column scrolled back up, from $down to $up", up < down)
        assertTrue("the gear is in sight", gear.getUnclippedBoundsInRoot().top >= column.getBoundsInRoot().top - (1 / density).dp)
        state = typing.copy(destinationQuery = "Pla", suggestions = places(3))
        compose.waitForIdle()
        assertAt("how far the column is scrolled", up, scrolled())
        field().assertIsFocused()
    }

    @Test
    fun withTheKeyboardClosedAgainTheColumnShowsTheHeaderFromItsTop() {
        show(typing, keyboardDp = 200)
        state = typing.copy(suggestions = places(12))
        compose.waitForIdle()
        keyboard = 0
        compose.waitForIdle()
        assertAt("how far the column scrolls", 0.dp, canScroll())
        assertAt("the suggestions' end", (Window - GestureBar).dp, compose.onNodeWithTag(SuggestionsTag).getUnclippedBoundsInRoot().bottom)
    }

    /** The panel that follows a picked place starts at the top of the column, with the wordmark, as it did. */
    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land")
    fun afterAPlaceIsPickedTheColumnStartsAtTheTop() {
        show(typing, keyboardDp = 200, fontScale = 2f)
        state = typing.copy(suggestions = places(12))
        compose.waitForIdle()
        assertTrue("the column was scrolled to the field: ${scrolled()}", scrolled() > 0.dp)
        state = planned
        keyboard = 0
        compose.waitForIdle()
        assertTrue("the panel's column scrolls: ${canScroll()}", canScroll() > 0.dp)
        assertAt("how far the column is scrolled", 0.dp, scrolled())
    }

    /**
     * The app was ended while a field was edited, with the column scrolled to it. The plan keeps
     * what is picked, not what is edited: the screen comes back with the panel, from its top.
     */
    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land")
    fun afterTheAppWasEndedWhileTypingThePanelStartsAtTheTop() {
        val restoration = StateRestorationTester(compose)
        val typed = typing.copy(suggestions = places(12))
        var cameBack = false
        // One call for both, as an app that comes back composes the same screen.
        restoration.setContent { Screen(if (cameBack) planned else typed, keyboardDp = if (cameBack) 0 else 200, fontScale = 2f) }
        compose.waitForIdle()
        assertTrue("the column was scrolled to the field: ${scrolled()}", scrolled() > 0.dp)
        cameBack = true
        restoration.emulateSavedInstanceStateRestore()
        assertTrue("the panel's column scrolls: ${canScroll()}", canScroll() > 0.dp)
        assertAt("how far the column is scrolled", 0.dp, scrolled())
    }

    /** While the keyboard slides in, the column waits: once it is up, the field and the suggestions come into view. */
    @Test
    fun theSuggestionsComeIntoViewOnceTheKeyboardIsUpNotWhileItSlides() {
        show(typing.copy(suggestions = places(12)), keyboardDp = 0)
        slideKeyboard(200, frames = listOf(50, 100, 150, 200)) { frame ->
            if (frame < 200) assertAt("how far the column is scrolled, with the keyboard at $frame dp", 0.dp, scrolled())
        }
        assertFieldAndSuggestionsInView()
    }

    /**
     * A keyboard that changes its height while it is open, for emoji say, keeps the field and the
     * suggestions in view, and does not take the column back to them when it was scrolled up.
     * Both heights leave the suggestions more than their least height, which a taller keyboard covers.
     */
    @Test
    fun aKeyboardThatChangesItsHeightLeavesTheColumnWhereItIs() {
        show(typing, keyboardDp = 200)
        field().requestFocus()
        state = typing.copy(suggestions = places(12))
        compose.waitForIdle()
        slideKeyboard(160, frames = listOf(180, 160))
        assertFieldAndSuggestionsInView()
        val down = scrolled()
        compose.onNodeWithContentDescription(context.getString(R.string.plan_settings)).performScrollTo()
        compose.waitForIdle()
        val up = scrolled()
        assertTrue("the column scrolled back up, from $down to $up", up < down)
        slideKeyboard(200, frames = listOf(180, 200)) { frame ->
            assertAt("how far the column is scrolled, with the keyboard at $frame dp", up, scrolled())
        }
        assertAt("how far the column is scrolled", up, scrolled())
        field().assertIsFocused()
    }

    /** As the keyboard slides away, the column follows it back to its top, rather than jump there when it starts. */
    @Test
    fun asTheKeyboardSlidesAwayTheColumnFollowsIt() {
        show(typing, keyboardDp = 200)
        state = typing.copy(suggestions = places(12))
        compose.waitForIdle()
        val down = scrolled()
        assertTrue("the column was scrolled to the field: $down", down > 0.dp)
        slideKeyboard(0, frames = listOf(150, 100, 50, 0)) { frame ->
            assertAt("how far the column is scrolled, with the keyboard at $frame dp", down * frame / 200, scrolled())
        }
        assertAt("how far the column scrolls", 0.dp, canScroll())
        assertAt("the suggestions' end", (Window - GestureBar).dp, compose.onNodeWithTag(SuggestionsTag).getUnclippedBoundsInRoot().bottom)
    }

    private companion object {
        const val Window = 411
        const val StatusBar = 24
        const val GestureBar = 16
    }
}
