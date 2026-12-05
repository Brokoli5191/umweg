package app.brokoli5191.umweg.core.design.map

import android.view.View
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What TalkBack reads from the map's view: the description and one action per stop. */
@RunWith(RobolectricTestRunner::class)
class MapAccessibilityTest {
    private val view = View(RuntimeEnvironment.getApplication())
    private val access = MapAccessibility(view)
    private val opened = mutableListOf<String>()

    private fun stops(n: Int) = (1..n).map { MapAccessibility.StopAction("id$it", "Open place $it") }

    private fun run(description: String, stops: List<MapAccessibility.StopAction>) =
        access.update(description, stops) { opened += it }

    /** The custom actions the view reports, label to id, as the screen reader asks for them. */
    private fun actions(): Map<String, Int> {
        val info = AccessibilityNodeInfoCompat.wrap(view.createAccessibilityNodeInfo())
        return info.actionList.filter { it.label != null }.associate { it.label.toString() to it.id }
    }

    @Test
    fun theViewCarriesTheDescriptionAndOneActionPerStop() {
        run("Karte", stops(3))
        // Robolectric's node info leaves the view's own fields empty, so the description is read off the view.
        assertEquals("Karte", view.contentDescription)
        assertEquals(listOf("Open place 1", "Open place 2", "Open place 3"), actions().keys.sorted())
    }

    @Test
    fun anActionOpensItsStop() {
        run("Map", stops(3))
        assertTrue(view.performAccessibilityAction(actions().getValue("Open place 2"), null))
        assertEquals(listOf("id2"), opened)
    }

    @Test
    fun theLatestCallbackIsTheOneThatRuns() {
        run("Map", stops(2))
        val later = mutableListOf<String>()
        access.update("Map", stops(2)) { later += it }
        view.performAccessibilityAction(actions().getValue("Open place 1"), null)
        assertEquals(emptyList<String>(), opened)
        assertEquals(listOf("id1"), later)
    }

    @Test
    fun aSecondRunWithFewerStopsLeavesNoStaleAction() {
        run("Map", stops(5))
        run("Map", stops(2))
        assertEquals(listOf("Open place 1", "Open place 2"), actions().keys.sorted())
        run("Map", emptyList())
        assertEquals(emptyMap<String, Int>(), actions())
    }

    @Test
    fun aSecondRunWithOtherStopsReplacesTheActions() {
        run("Map", stops(2))
        run("Map", listOf(MapAccessibility.StopAction("x", "Open fountain")))
        assertEquals(listOf("Open fountain"), actions().keys.toList())
        view.performAccessibilityAction(actions().getValue("Open fountain"), null)
        assertEquals(listOf("x"), opened)
    }

    @Test
    fun moreStopsThanTheCapGiveExactlyTheCap() {
        run("Map", stops(MapAccessibility.MAX_STOP_ACTIONS + 10))
        assertEquals(MapAccessibility.MAX_STOP_ACTIONS, actions().size)
        assertTrue("Open place 1" in actions())
    }

    @Test
    fun stopsWithTheSameLabelKeepTheFirstOne() {
        run("Map", listOf(MapAccessibility.StopAction("a", "Open art"), MapAccessibility.StopAction("b", "Open art")))
        assertEquals(1, actions().size)
        view.performAccessibilityAction(actions().getValue("Open art"), null)
        assertEquals(listOf("a"), opened)
    }

    private fun labelled(vararg stops: Pair<String, String>) =
        MapAccessibility.actions(stops.toList(), { "Open $it" }, { name, n -> "Open $name ($n)" }).map { it.label }

    @Test
    fun repeatedNamesAreNumberedPerLabelInTheListsOrder() {
        val labels = labelled("a" to "fountain", "b" to "art", "c" to "fountain", "d" to "fountain", "e" to "art")
        assertEquals(
            listOf("Open fountain", "Open art", "Open fountain (2)", "Open fountain (3)", "Open art (2)"),
            labels,
        )
    }

    @Test
    fun twoUnnamedFountainsGiveTalkBackTwoActionsThatOpenTheirOwnStop() {
        val stops = MapAccessibility.actions(
            listOf("a" to "fountain", "b" to "fountain"),
            { "Open $it" },
            { name, n -> "Open $name ($n)" },
        )
        run("Map", stops)
        assertEquals(listOf("Open fountain", "Open fountain (2)"), actions().keys.sorted())
        view.performAccessibilityAction(actions().getValue("Open fountain (2)"), null)
        assertEquals(listOf("b"), opened)
    }
}
