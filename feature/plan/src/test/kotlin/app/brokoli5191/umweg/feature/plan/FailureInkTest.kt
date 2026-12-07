package app.brokoli5191.umweg.feature.plan

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.geocode.Place
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegColors
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.route.Route
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A note that reports a failure is in red ink, in each of the three appearances (docs/SPEC.md,
 * section 2): the search or the route service not answering, no position or only a rough one,
 * no way found, a walk too far, places that did not load. An empty result, a hint and a
 * confirmation keep their ink. The ink is read from the screen's pixels, since the search's
 * status is one node for a screen reader, without the semantics of its text.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class FailureInkTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val walk = Route(listOf(Here, There), lengthMeters = 3_412.0, durationSeconds = 2_478.5, maneuvers = emptyList())
    private val destination = Place("test:1", "Fairground", emptyList(), There)
    private val planned = PlanUiState(destinationQuery = destination.name, destination = destination, route = RouteState.Ready(walk, walk.durationSeconds))
    private val typing = PlanUiState(destinationQuery = "Fair", editing = PlanField.Destination)

    private fun failed(reason: RouteFailure) = planned.copy(route = RouteState.Failed(reason))
    private fun noted(note: RouteNote) = planned.copy(route = RouteState.Ready(walk, walk.durationSeconds, note = note))

    private class Note(@StringRes val text: Int, val state: PlanUiState, val ink: UmwegColors.() -> Color)

    private val notes = listOf(
        Note(R.string.plan_search_failed, typing.copy(search = SearchStatus.Failed)) { error },
        Note(R.string.plan_failed_no_start, failed(RouteFailure.NoStart)) { error },
        Note(R.string.plan_failed_rough_start, failed(RouteFailure.RoughStart)) { error },
        Note(R.string.plan_failed_no_route, failed(RouteFailure.NoRoute)) { error },
        Note(R.string.plan_failed_too_far, failed(RouteFailure.TooFar)) { error },
        Note(R.string.plan_failed_unavailable, failed(RouteFailure.Unavailable)) { error },
        Note(R.string.plan_note_places_failed, noted(RouteNote.PlacesFailed)) { error },
        Note(R.string.plan_search_nothing, typing.copy(search = SearchStatus.NoResults)) { inkMuted },
        Note(R.string.plan_failed_already_there, failed(RouteFailure.AlreadyThere)) { ink },
        Note(R.string.plan_note_too_long, noted(RouteNote.TooLong)) { inkMuted },
        Note(R.string.plan_note_no_places, noted(RouteNote.NoPlaces)) { inkMuted },
    )

    private var palette by mutableStateOf(Palette.Light)
    private var state by mutableStateOf(PlanUiState())

    @Before
    fun setUp() {
        compose.setContent {
            UmwegTheme(palette) {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    PlanScreen(state, NoActions, onStart = {}, onSettings = {})
                }
            }
        }
    }

    @Test
    fun everyReasonAndEveryNoteIsDecided() {
        val routes = notes.map { it.state.route }
        assertEquals(RouteFailure.entries.toSet(), routes.mapNotNull { (it as? RouteState.Failed)?.reason }.toSet())
        assertEquals(RouteNote.entries.toSet(), routes.mapNotNull { (it as? RouteState.Ready)?.note }.toSet())
    }

    @Test
    fun failuresAreInRedInkAndTheOtherNotesKeepTheirsInEveryAppearance() {
        for (look in Palette.entries) {
            for (note in notes) {
                palette = look
                state = note.state
                compose.waitForIdle()
                val expected = note.ink(look.colors)
                assertEquals("${context.getString(note.text)} ($look)", hex(expected), hex(inkOf(note.text)))
            }
        }
    }

    /**
     * The color the text is drawn in: the most common one after its ground, the color of every
     * pixel a stroke covers whole. A frame of 2 dp is left out, where the hairline of the
     * suggestions runs along the edge of their status.
     */
    private fun inkOf(@StringRes id: Int): Color {
        val text = context.getString(id)
        val pixels = compose.onNode(hasText(text) or hasContentDescription(text)).captureToImage().toPixelMap()
        val frame = (2 * context.resources.displayMetrics.density).roundToInt()
        val counts = HashMap<Int, Int>()
        for (x in frame until pixels.width - frame) {
            for (y in frame until pixels.height - frame) counts.merge(pixels[x, y].toArgb(), 1, Int::plus)
        }
        return Color(counts.entries.sortedByDescending { it.value }[1].key)
    }

    private fun hex(color: Color) = "#%08X".format(color.toArgb())

    private object NoActions : PlanActions {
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
