package app.brokoli5191.umweg.core.design.stop

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import app.brokoli5191.umweg.core.design.R
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.geo.LatLon
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.poi.Text as PoiText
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
import org.robolectric.shadows.ShadowDialog

/**
 * The order in which TalkBack reads the stop sheet, as it asks for it (see WalkReadingOrderTest in
 * feature/navigate): row by row from the top, each row from the start edge, so the same in either
 * direction: the handle, the category, the title, the text and the sources; the scrim, which
 * closes the sheet too, last. The sheet is a window of its own, which Compose orders on its own.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class StopSheetReadingOrderTest {
    @get:Rule
    val compose = createComposeRule()

    private var direction by mutableStateOf(LayoutDirection.Ltr)

    private val context get() = RuntimeEnvironment.getApplication()

    private val stop = Poi(
        "osm:node/1", Category.Historic, LatLon(48.2, 16.37),
        Attribution(SourceKind.OpenStreetMap, license = "ODbL", link = "https://example.org/node/1"),
        name = "Memorial to the Fallen of the Parishes of Elmwyn and Quillgate",
        text = PoiText(
            "A stone memorial at the crossroads.",
            language = "en",
            credit = Attribution(SourceKind.Wikipedia, license = "CC BY-SA 4.0", link = "https://example.org/wiki"),
        ),
    )

    /** A screen reader on, as TalkBack turns it on: Compose orders the nodes for it only then. */
    @Before
    fun screenReaderOn() {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
    }

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                // Made anew in each direction, as a phone does when its language changes.
                key(direction) {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.LayoutDirection(direction)) {
                        UmwegTheme { StopSheet(stop, onDismiss = {}) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The view of the sheet's window that tells TalkBack about its nodes. */
    private fun sheetView(): View {
        fun find(view: View): View? = when {
            view.accessibilityNodeProvider != null -> view
            view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
            else -> null
        }
        return find(ShadowDialog.getLatestDialog().window!!.decorView)!!
    }

    /** What TalkBack reads, in its order: the node each one says comes next, from the first. */
    private fun readingOrder(): List<String> {
        val provider = sheetView().accessibilityNodeProvider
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

    /** What a node is, by what it says or does. */
    private fun name(node: SemanticsNode): String {
        val said = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        fun says(text: String) = said.any { it.contains(text, ignoreCase = true) }
        return when {
            node.config.getOrNull(SemanticsActions.Dismiss)?.label == context.getString(R.string.stop_dismiss) -> "handle"
            says(stop.name!!) -> "title"
            said.any { it.equals(context.getString(stop.category.label), ignoreCase = true) } -> "category"
            says(stop.text!!.value) -> "text"
            says(context.getString(R.string.stop_from_openstreetmap)) -> "source"
            says(context.getString(R.string.source_wikipedia)) -> "credit"
            SemanticsActions.OnClick in node.config -> "scrim"
            else -> said.joinToString().ifEmpty { "node ${node.id}" }
        }
    }

    @Test
    fun theSheetIsReadInOrder() {
        show()
        val seen = LayoutDirection.entries.associateWith { direction ->
            this.direction = direction
            compose.waitForIdle()
            readingOrder()
        }
        val expected = listOf("handle", "category", "title", "text", "source", "credit", "scrim")
        assertEquals("what TalkBack reads, by direction", LayoutDirection.entries.associateWith { expected }, seen)
    }

    private companion object {
        /** Where Compose puts, for tests, the node read after this one. */
        const val TRAVERSAL_BEFORE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
        const val NONE = -1
    }
}
