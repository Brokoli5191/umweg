package app.brokoli5191.umweg.feature.navigate

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.brokoli5191.umweg.core.data.location.Fix
import app.brokoli5191.umweg.core.design.stop.label
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.nav.UpcomingManeuver
import app.brokoli5191.umweg.core.wander.poi.Attribution
import app.brokoli5191.umweg.core.wander.poi.Category
import app.brokoli5191.umweg.core.wander.poi.Poi
import app.brokoli5191.umweg.core.wander.poi.SourceKind
import app.brokoli5191.umweg.core.wander.route.Maneuver
import app.brokoli5191.umweg.core.wander.route.ManeuverKind
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.brokoli5191.umweg.core.design.R as DesignR

/**
 * The card of the stop you're passing: screen readers get its label, its whole title and its
 * category whether the card shows them or, short of room, leaves some out, and right to left its
 * texts lie at its start edge, the right one, as left to right at the left one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PassingCardTest {
    @get:Rule
    val compose = createComposeRule()

    /** A long name: at large text in a small window the card shows only its title, ellipsized. */
    private val stop = Poi("p", Category.Historic, TestWalk.start, Attribution(SourceKind.OpenStreetMap), name = "Memorial to the Fallen of the Parishes of Elmwyn and Quillgate")

    /** A short name: the label, the title and the category are each narrower than the room the texts have. */
    private val near = Poi("q", Category.Historic, TestWalk.start, Attribution(SourceKind.OpenStreetMap), name = "Elmwyn Steps")

    private fun walking(passing: Poi) = NavigateUiState(
        route = listOf(TestWalk.start, TestWalk.end),
        destination = TestWalk.end,
        position = Fix(TestWalk.start, bearing = 0f, accuracyMeters = 5f),
        next = UpcomingManeuver(index = 1, maneuver = Maneuver(ManeuverKind.Left, "Turn left.", 100.0, 80.0, pathIndex = 1), distanceMeters = 120.0),
        remainingMeters = 3_080.0,
        remainingSeconds = 41 * 60.0,
        arrivalMillis = 1_780_324_500_000L,
        extra = ExtraTime.Left(372.0),
    ).copy(passing = passing)

    private val actions = object : NavigateActions {
        override fun onEnd() = Unit
        override fun onShowOthersChange(show: Boolean) = Unit
        override fun onFollowChange(follow: Boolean) = Unit
        override fun onStopClick(id: String) = Unit
        override fun onStopDismiss() = Unit
    }

    private var state by mutableStateOf(walking(stop))
    private var window by mutableStateOf(411 to 891)
    private var scale by mutableStateOf(1f)
    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private lateinit var view: View

    private fun string(id: Int) = RuntimeEnvironment.getApplication().getString(id)
    private val locale get() = RuntimeEnvironment.getApplication().resources.configuration.locales[0]

    /** The category as the card shows it: its name, capitalised for running text. */
    private fun category(poi: Poi) = string(poi.category.label).replaceFirstChar { it.titlecase(locale) }

    /** Draws the walk; [window], [scale], [direction] and [state] change it from then on. */
    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(scale) then DeviceConfigurationOverride.LayoutDirection(direction)) {
                    view = LocalView.current
                    UmwegTheme { Box(Modifier.size(window.first.dp, window.second.dp)) { NavigateScreen(state, actions) } }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The card: the node that says its label, which it says first. */
    private fun card(): SemanticsNode = compose.onNode(hasText(string(R.string.nav_passing), substring = true)).fetchSemanticsNode()

    /** A text of the card, by what it shows. */
    private fun text(shown: String): SemanticsNode = compose.onNode(hasText(shown), useUnmergedTree = true).fetchSemanticsNode()

    /**
     * Where the card leaves out its category (and its label), screen readers still say them, and
     * where it shows them they say them once: TalkBack reads no text that is not placed, so the
     * card says its label, its whole title and its category, in that order, and no text of it is
     * read on its own. The card stays a button that opens the stop, a heading, as its title is, and a
     * polite live region.
     */
    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun whereTheCardLeavesOutItsCategoryScreenReadersStillSayIt() {
        window = 411 to 360
        scale = 2f
        show()
        val label = string(R.string.nav_passing)
        val title = stop.name!!
        val category = category(stop)
        val said = listOf(label, title, category).joinToString(string(DesignR.string.parts_separator))
        for ((size, fontScale, shown) in listOf(Triple(411 to 360, 2f, false), Triple(411 to 891, 1f, true))) {
            window = size
            scale = fontScale
            compose.waitForIdle()
            val case = "${size.first} x ${size.second} dp at font $fontScale"
            val provider = view.accessibilityNodeProvider
            val info = provider.createAccessibilityNodeInfo(card().id)
            assertNotNull("TalkBack has the card in $case", info)
            assertEquals("what TalkBack reads in $case", said, info!!.text?.toString())
            assertEquals("the category shows in $case", shown, text(category).layoutInfo.isPlaced)
            assertEquals("the label shows in $case", shown, text(label).layoutInfo.isPlaced)
            assertEquals("the card is a button in $case", "android.widget.Button", info.className?.toString())
            assertTrue(
                "the card opens the stop in $case: ${info.actionList}",
                info.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK && it.label?.toString() == string(R.string.nav_open_stop) },
            )
            assertEquals("the card is a polite live region in $case", View.ACCESSIBILITY_LIVE_REGION_POLITE, info.liveRegion)
            assertTrue("the card is a heading in $case", info.isHeading)
            // Asked for a node it does not give TalkBack, Compose answers with nothing or with an empty node.
            for (shownText in listOf(label, title.lowercase(), category)) {
                val own = provider.createAccessibilityNodeInfo(text(shownText).id)
                assertTrue("TalkBack reads '$shownText' on its own in $case: '${own?.text}'", own == null || own.text == null && own.contentDescription == null)
            }
        }
    }

    /**
     * Right to left, the card's label, title and category each end at its start edge, beside the
     * picture, which is their right side, as left to right they start there, on their left.
     */
    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun rightToLeftTheCardsTextsEndAtItsStartEdge() {
        state = walking(near)
        show()
        val texts = listOf(string(R.string.nav_passing), near.name!!.lowercase(), category(near))
        for (direction in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
            this.direction = direction
            compose.waitForIdle()
            val elsewhere = texts.mapNotNull { shown ->
                val node = text(shown)
                assertTrue("'$shown' shows ${direction.name}", node.layoutInfo.isPlaced)
                val box = node.boundsInRoot
                // The room the texts have, one under the other beside the picture: the layout that places them.
                val room = node.layoutInfo.parentInfo!!.coordinates.boundsInRoot()
                assertTrue("'$shown' ($box) is narrower than the texts' room ($room)", box.width < room.width - 1f)
                val (edge, start) = if (direction == LayoutDirection.Rtl) box.right to room.right else box.left to room.left
                "'$shown' at ${box.left}..${box.right} in ${room.left}..${room.right}".takeIf { abs(edge - start) > SLACK }
            }
            assertEquals("the texts not at the card's start edge ${direction.name}", emptyList<String>(), elsewhere)
        }
    }

    private companion object {
        /** Rounding, in px. */
        const val SLACK = 1f
    }
}
