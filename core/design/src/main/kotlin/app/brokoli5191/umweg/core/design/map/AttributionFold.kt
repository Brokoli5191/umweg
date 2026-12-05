package app.brokoli5191.umweg.core.design.map

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether the basemap attribution text still stands over the map. It shows over the maps of a
 * new start of the app until they have been on screen for [shownMillis] in all, or until the
 * walker first touches one (a pan, a zoom, a tap), and then folds away until the next start; the
 * map's "i" stays and opens the sources with their licenses. This is how the OSMF attribution
 * guidelines let an app collapse the attribution: shown at startup without interaction, then
 * collapsed after five seconds or on map interaction, the licence still a tap away.
 *
 * Only time the text can be seen counts: while a map is drawn, resumed, in the focused window
 * and not under the keyboard, so a map behind a sheet, a dialog or in the background does not
 * use it up. Several maps counting at once count once. A new start of the app shows the text
 * again ([showMapAttributionAgain]).
 */
internal class AttributionFold(
    private val clock: () -> Long = SystemClock::uptimeMillis,
    private val shownMillis: Long = SHOWN_MILLIS,
) {
    /** The text has folded away, until the next start of the app. */
    var folded by mutableStateOf(false)
        private set

    private var resumed = 0
    private var since = 0L
    private var spent = 0L

    /** A map showing the text is on screen and resumed. */
    fun resume() {
        if (resumed++ == 0) since = clock()
    }

    /** A map showing the text left the screen or paused. */
    fun pause() {
        if (resumed == 0) return
        if (--resumed == 0) spent += clock() - since
        check()
    }

    /** The walker touched the map. */
    fun touch() {
        folded = true
    }

    /** How long the text still shows while a map stays resumed; 0 once it is to fold. */
    fun remainingMillis(): Long {
        val running = if (resumed > 0) clock() - since else 0L
        return (shownMillis - spent - running).coerceAtLeast(0L)
    }

    /** Folds the text once its time is up. */
    fun check() {
        if (remainingMillis() == 0L) folded = true
    }

    /** Shows the text again, for its whole time. */
    fun reset() {
        folded = false
        spent = 0L
        if (resumed > 0) since = clock()
    }

    companion object {
        /** The five seconds the guidelines name. */
        const val SHOWN_MILLIS = 5_000L

        /** The one for this process; a new start of the app resets it. */
        val process = AttributionFold()
    }
}

/**
 * A new start of the app, its activity created afresh rather than restored: the attribution
 * text shows again over the next maps (see [AttributionFold]).
 */
fun showMapAttributionAgain() = AttributionFold.process.reset()
