package app.brokoli5191.umweg.core.design.map

import android.view.View
import androidx.core.view.ViewCompat

/**
 * What a screen reader gets from the map: its description and one action per stop, set on the
 * [view] itself. Compose's accessibility tree takes an interop view as the view, not as the
 * semantics node of its `AndroidView`, so `contentDescription` and `customActions` set through
 * a `Modifier.semantics` never reach TalkBack (checked in ui-android 1.13.1,
 * `AndroidComposeViewAccessibilityDelegateCompat`).
 */
internal class MapAccessibility(private val view: View) {
    private var addedIds = IntArray(0)
    private var shown: Pair<CharSequence, List<StopAction>>? = null
    private var onOpen: (String) -> Unit = {}

    /** One "Open ..." action: [id] is the stop's, [label] what the screen reader says. */
    data class StopAction(val id: String, val label: String)

    /**
     * Sets the description and the actions; the ones of an earlier call go away. At most
     * [MAX_STOP_ACTIONS] stops get one, and of stops with the same label only the first
     * (a guard: [actions] numbers repeated names): androidx.core's
     * `ViewCompat.addAccessibilityAction` keys an action by its label.
     * [onOpen] is called with the stop's id when its action runs; the latest one is used.
     */
    fun update(description: CharSequence, stops: List<StopAction>, onOpen: (String) -> Unit) {
        this.onOpen = onOpen
        val actions = stops.distinctBy { it.label }.take(MAX_STOP_ACTIONS)
        val next = description to actions
        if (next == shown) return
        shown = next
        view.contentDescription = description
        for (id in addedIds) ViewCompat.removeAccessibilityAction(view, id)
        // addAccessibilityAction gives back -1 when no resource id is left (it has 32 of them,
        // shared with whatever else puts custom actions on the view): such a stop gets none.
        addedIds = actions.mapNotNull { stop ->
            ViewCompat.addAccessibilityAction(view, stop.label) { _, _ ->
                this.onOpen(stop.id)
                true
            }.takeIf { it != -1 }
        }.toIntArray()
    }

    companion object {
        /**
         * One [StopAction] per stop, in the list's order, with a label of its own: [open] makes
         * the label of the first stop with a name, [openNumbered] the one of the second and later
         * ones with the same name and its count ("Open fountain (2)"). Unnamed places carry their
         * category as the name, so two fountains would otherwise share one label, and
         * `addAccessibilityAction` would give TalkBack only the first.
         */
        fun actions(
            stops: List<Pair<String, String>>,
            open: (String) -> String,
            openNumbered: (String, Int) -> String,
        ): List<StopAction> {
            val seen = mutableMapOf<String, Int>()
            return stops.map { (id, name) ->
                val count = (seen[name] ?: 0) + 1
                seen[name] = count
                StopAction(id, if (count == 1) open(name) else openNumbered(name, count))
            }
        }

        /** Leaves one of the 32 resource ids androidx.core has for custom actions free. */
        const val MAX_STOP_ACTIONS = 31
    }
}
