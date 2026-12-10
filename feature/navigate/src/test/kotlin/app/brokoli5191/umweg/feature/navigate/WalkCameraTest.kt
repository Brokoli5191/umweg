package app.brokoli5191.umweg.feature.navigate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.wander.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Where the walk's camera goes: the whole walk until the first position, then the walker, and the
 * whole walk again at the destination; also when the screen's first state is from before the walk,
 * or from an earlier walk to the same destination.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WalkCameraTest {
    @get:Rule
    val compose = createComposeRule()

    private val moves = mutableListOf<String>()
    private var state by mutableStateOf(NavigateUiState())

    private fun wholeWalk(route: List<LatLon>) = "the whole walk, ${route.size} points"
    private fun walker(at: LatLon) = "the walker at $at"

    /** A walk just started: its route known, no position yet. */
    private val started = NavigateUiState(route = TestWalk.route.path, destination = TestWalk.end, walk = TestWalk.walk())

    private fun show() {
        compose.setContent {
            WalkCamera(state, showAll = { moves += wholeWalk(it) }, center = { at, _ -> moves += walker(at) })
        }
        compose.waitForIdle()
    }

    private fun walkTo(at: LatLon) {
        state = state.copy(position = Fix(at, bearing = 90f, accuracyMeters = 5f))
        compose.waitForIdle()
    }

    /**
     * The screen comes up with the view model's last state, from before the walk began, when no
     * screen was collecting it: no route yet. The walk comes a frame later, and is shown then.
     */
    @Test
    fun theWholeWalkShowsOnceItComesAfterAFirstStateWithoutIt() {
        show()
        assertEquals("before the walk", emptyList<String>(), moves)
        state = started
        compose.waitForIdle()
        assertEquals("the walk started, no position yet", listOf(wholeWalk(TestWalk.route.path)), moves)
        walkTo(TestWalk.start)
        assertEquals("the first position", listOf(wholeWalk(TestWalk.route.path), walker(TestWalk.start)), moves)
    }

    /** A screen made again during the walk (a rotation) gets the walk with its first state. */
    @Test
    fun theWholeWalkShowsWhenTheFirstStateHasIt() {
        state = started
        show()
        assertEquals(listOf(wholeWalk(TestWalk.route.path)), moves)
    }

    /**
     * The screen comes up with the view model's last state from an earlier walk to the same
     * destination, which ended while no screen was collecting it (from the notification, a while in
     * the background): that walk's walker for a frame, then the whole new walk, which has no
     * position yet.
     */
    @Test
    fun aNewWalkToTheSameDestinationShowsWholeAfterTheLastStateOfAnEarlierOne() {
        val earlierWalker = TestWalk.at(790.0, 0.0)
        state = NavigateUiState(
            route = listOf(TestWalk.at(-300.0, 0.0), TestWalk.end),
            destination = TestWalk.end,
            position = Fix(earlierWalker, bearing = 90f, accuracyMeters = 5f),
            walk = TestWalk.walk(),
        )
        show()
        assertEquals("the earlier walk's last state", listOf(walker(earlierWalker)), moves)
        state = started
        compose.waitForIdle()
        assertEquals("the new walk, no position yet", listOf(walker(earlierWalker), wholeWalk(TestWalk.route.path)), moves)
    }

    /** A new route (re-routing) or the walker moving does not bring the whole walk back; arriving does. */
    @Test
    fun theWholeWalkShowsOncePerWalkAndAgainAtTheDestination() {
        state = started
        show()
        walkTo(TestWalk.start)
        val rerouted = listOf(TestWalk.start, TestWalk.at(100.0, 50.0), TestWalk.end)
        state = state.copy(route = rerouted)
        compose.waitForIdle()
        walkTo(TestWalk.at(100.0, 50.0))
        assertEquals(listOf(wholeWalk(TestWalk.route.path), walker(TestWalk.start), walker(TestWalk.at(100.0, 50.0))), moves)
        moves.clear()
        state = state.copy(position = null, arrived = true)
        compose.waitForIdle()
        assertEquals(listOf(wholeWalk(rerouted)), moves)
    }
}
