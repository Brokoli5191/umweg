package app.brokoli5191.umweg.feature.plan

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import app.brokoli5191.umweg.core.data.geocode.Place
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.brokoli5191.umweg.core.design.R as DesignR

/**
 * The order in which TalkBack reads the plan screen, as it asks for it (see WalkReadingOrderTest):
 * Compose tells it, node by node, which one comes next, and only while a screen reader is on. It
 * goes by where things are, row by row from the top and each row from the start edge, so it is the
 * same in either direction: the wordmark, then "+" and the gear, the field and its clear button,
 * the suggestions or the panel, whose summary comes before the start button. On its side with the
 * keyboard open, the column shows the field and the suggestions that fit: what is above the field
 * is scrolled out of sight. The map here is the preview's stand-in and comes first; in the app it
 * is a traversal group of its own with a later traversal index, so TalkBack reads it last.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PlanReadingOrderTest {
    @get:Rule
    val compose = createComposeRule()

    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private lateinit var view: View

    private val context get() = RuntimeEnvironment.getApplication()
    private val density get() = context.resources.displayMetrics.density
    private fun string(id: Int) = context.getString(id)

    private val actions = object : PlanActions {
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

    private val fairground = Place("test:fair", "Fairground", emptyList(), There)
    private val walk = Route(listOf(Here, There), lengthMeters = 3_412.0, durationSeconds = 2_478.5, maneuvers = emptyList())
    private val nothingPlanned = PlanUiState()
    private val planned = PlanUiState(
        destinationQuery = fairground.name,
        destination = fairground,
        route = RouteState.Ready(walk, baselineSeconds = walk.durationSeconds),
    )
    private val typing = PlanUiState(
        editing = PlanField.Destination,
        destinationQuery = "Pl",
        suggestions = List(2) { Place("test:$it", "Place number $it", listOf("Somewhere $it"), There) },
    )

    /** A screen reader on, as TalkBack turns it on: Compose orders the nodes for it only then. */
    @Before
    fun screenReaderOn() {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
    }

    /** A status bar, a gesture bar, and a keyboard [keyboardDp] tall. */
    private fun insets(keyboardDp: Int): WindowInsetsCompat {
        fun px(dp: Int) = (dp * density).roundToInt()
        return WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(24), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, px(16)))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px(keyboardDp)))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboardDp > 0)
            .build()
    }

    /** Draws [state] in a window of the given size, in [direction], which changes it from then on. */
    private fun show(widthDp: Int, heightDp: Int, state: PlanUiState, keyboardDp: Int) {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                // Made anew in each direction, as a phone does when its language changes.
                key(direction) {
                    DeviceConfigurationOverride(
                        DeviceConfigurationOverride.WindowInsets(insets(keyboardDp)) then DeviceConfigurationOverride.LayoutDirection(direction),
                    ) {
                        // The insets draw in a view of their own: the screen is in this one.
                        view = LocalView.current
                        UmwegTheme { Box(Modifier.size(widthDp.dp, heightDp.dp)) { PlanScreen(state, actions, onStart = {}, onSettings = {}) } }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** What TalkBack reads, in its order, by name: the node each one says comes next, from the first. */
    private fun readingOrder(): List<String> {
        val provider = view.accessibilityNodeProvider
        val any = SemanticsMatcher("any node") { true }
        val nodes = compose.onAllNodes(any, useUnmergedTree = true).fetchSemanticsNodes().associateBy { it.id }
        // What a node that speaks for its children says is in the merged tree.
        val merged = compose.onAllNodes(any).fetchSemanticsNodes().associateBy { it.id }
        val next = nodes.keys.mapNotNull { id ->
            val after = provider.createAccessibilityNodeInfo(id)?.extras?.getInt(TRAVERSAL_BEFORE, NONE) ?: NONE
            if (after == NONE) null else id to after
        }.toMap()
        val first = next.keys.filter { it !in next.values }
        assertEquals("one node is read first, of ${next.size + 1} in order", 1, first.size)
        val order = mutableListOf(first.single())
        while (true) {
            val after = next[order.last()] ?: break
            if (after in order) break
            order += after
        }
        return order.map { id -> (merged[id] ?: nodes[id])?.let(::name) ?: "node $id" }
    }

    private fun name(node: SemanticsNode): String {
        val said = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        fun says(id: Int) = string(id) in said
        return when {
            SemanticsActions.SetText in node.config -> "field"
            says(DesignR.string.map_content_description) -> "map"
            says(DesignR.string.wordmark) -> "wordmark"
            says(R.string.plan_new) -> "new"
            says(R.string.plan_settings) -> "settings"
            says(R.string.plan_clear) -> "clear"
            says(R.string.plan_from_here) -> "from here"
            says(R.string.plan_detour_heading) -> "detour heading"
            says(R.string.detour_control) -> "detour"
            says(R.string.plan_start) -> "start"
            said.any { it.startsWith("Place number") } -> said.first { it.startsWith("Place number") }.replace("Place number", "place")
            said.any { string(DesignR.string.parts_separator) in it } -> "summary"
            else -> said.joinToString().ifEmpty { "node ${node.id}" }
        }
    }

    /** In both directions TalkBack reads the screen in the [expected] order. */
    private fun assertReadInOrder(widthDp: Int, heightDp: Int, state: PlanUiState, keyboardDp: Int = 0, expected: List<String>) {
        show(widthDp, heightDp, state, keyboardDp)
        val seen = LayoutDirection.entries.associateWith { direction ->
            this.direction = direction
            compose.waitForIdle()
            readingOrder()
        }
        assertEquals("what TalkBack reads, by direction", LayoutDirection.entries.associateWith { expected }, seen)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun withNothingPlannedTalkBackReadsTheScreenInOrder() = assertReadInOrder(
        360, 640, nothingPlanned,
        expected = listOf("map", "wordmark", "new", "settings", "field", "from here"),
    )

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun withAWalkPlannedTalkBackReadsTheScreenInOrder() = assertReadInOrder(
        360, 640, planned,
        expected = listOf("map", "wordmark", "new", "settings", "field", "clear", "from here", "detour heading", "detour", "summary", "start"),
    )

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun whileTypingTalkBackReadsTheScreenInOrder() = assertReadInOrder(
        360, 640, typing, keyboardDp = 300,
        expected = listOf("map", "wordmark", "new", "settings", "field", "clear", "from here", "place 0", "place 1"),
    )

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun onItsSideWithAWalkPlannedTalkBackReadsTheScreenInOrder() = assertReadInOrder(
        891, 411, planned,
        expected = listOf("map", "wordmark", "new", "settings", "field", "clear", "from here", "detour heading", "detour", "summary", "start"),
    )

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun onItsSideWhileTypingTalkBackReadsTheScreenInOrder() = assertReadInOrder(
        891, 411, typing, keyboardDp = 200,
        expected = listOf("map", "field", "clear", "from here", "place 0"),
    )

    private companion object {
        /** Where Compose puts, for tests, the node read after this one. */
        const val TRAVERSAL_BEFORE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
        const val NONE = -1
    }
}
