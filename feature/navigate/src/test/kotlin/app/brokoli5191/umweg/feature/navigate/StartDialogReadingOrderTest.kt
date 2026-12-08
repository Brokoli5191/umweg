package app.brokoli5191.umweg.feature.navigate

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.core.data.location.LocationReadiness
import app.brokoli5191.umweg.core.data.walk.Walk
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * The order in which TalkBack reads a dialog of the walk's start, here the one that asks for the
 * location to be switched on: its line, then "not now", then the button that goes on, in the
 * reading direction, as the buttons are mirrored right to left. A dialog has a window of its own,
 * whose Compose root is laid out left to right in any language; its content is a traversal group,
 * so that what is in it is ordered by its own direction. Right to left is set as a phone sets it:
 * in the configuration, with the app's support for it on.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StartDialogReadingOrderTest {
    /** As the app's manifest has it (android:supportsRtl); this module's test manifest does not. Set before the activity starts. */
    @get:Rule(order = 0)
    val rtlSupport = object : ExternalResource() {
        override fun before() {
            val info = RuntimeEnvironment.getApplication().applicationInfo
            info.flags = info.flags or ApplicationInfo.FLAG_SUPPORTS_RTL
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val location = FakeLocationSource()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val session = NavigationSession(location, FakeRouter(), FakeVisits(), scope, elapsedMillis = { 0L })

    /** A screen reader on, as TalkBack turns it on: Compose orders the nodes for it only then. The location is off. */
    @Before
    fun setUp() {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
        shadowOf(context as Application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        context.getSharedPreferences("navigation", Context.MODE_PRIVATE).edit().putBoolean("notifications_asked", true).commit()
        location.readiness = LocationReadiness.LocationOff
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun string(id: Int) = context.getString(id)

    /** Starts a walk, which the location being off stops with the dialog; returns the view of the dialog's window that screen readers ask. */
    private fun showDialog(): View {
        lateinit var starter: (Walk) -> Unit
        compose.setContent { UmwegTheme { starter = rememberWalkStarter(session) } }
        compose.runOnUiThread { starter(TestWalk.walk()) }
        compose.waitForIdle()
        fun find(view: View): View? = when {
            view.accessibilityNodeProvider != null -> view
            view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
            else -> null
        }
        return find(ShadowDialog.getLatestDialog().window!!.decorView)!!
    }

    private fun name(node: SemanticsNode): String {
        val said = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        return when {
            string(R.string.nav_needs_location_on) in said -> "line"
            string(R.string.nav_not_now) in said -> "not now"
            string(R.string.nav_open_settings) in said -> "settings"
            else -> said.joinToString().ifEmpty { "node ${node.id}" }
        }
    }

    /** What TalkBack reads in the dialog, in its order, by name: the node each one says comes next, from the first. */
    private fun readingOrder(dialog: View): List<String> {
        val provider = dialog.accessibilityNodeProvider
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

    private fun button(id: Int): Rect = compose.onNode(hasText(string(id))).fetchSemanticsNode().boundsInRoot

    /** "not now" comes first in the reading direction, on the screen and for TalkBack. */
    private fun assertReadInOrder(rightToLeft: Boolean) {
        val dialog = showDialog()
        val notNow = button(R.string.nav_not_now)
        val settings = button(R.string.nav_open_settings)
        if (rightToLeft) {
            assertTrue("right to left, \"not now\" ($notNow) is right of \"settings\" ($settings)", notNow.left >= settings.right)
        } else {
            assertTrue("left to right, \"not now\" ($notNow) is left of \"settings\" ($settings)", notNow.right <= settings.left)
        }
        assertEquals("what TalkBack reads, in order", listOf("line", "not now", "settings"), readingOrder(dialog))
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp")
    fun leftToRightTalkBackReadsTheLineThenNotNowThenSettings() = assertReadInOrder(rightToLeft = false)

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h640dp")
    fun rightToLeftTalkBackReadsTheLineThenNotNowThenSettings() = assertReadInOrder(rightToLeft = true)

    private companion object {
        /** Where Compose puts, for tests, the node read after this one. */
        const val TRAVERSAL_BEFORE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
        const val NONE = -1
    }
}
