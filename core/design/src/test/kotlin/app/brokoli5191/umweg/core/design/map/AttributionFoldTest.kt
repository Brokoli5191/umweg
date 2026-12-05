package app.brokoli5191.umweg.core.design.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The attribution text shows for five seconds of resumed map, or until the first touch. */
class AttributionFoldTest {
    private var now = 1_000L
    private val fold = AttributionFold(clock = { now })

    @Test
    fun theFirstMapShowsTheTextForFiveSecondsOnScreen() {
        fold.resume()
        now += 4_999
        fold.check()
        assertFalse(fold.folded)
        assertEquals(1L, fold.remainingMillis())
        now += 1
        fold.check()
        assertTrue(fold.folded)
    }

    @Test
    fun aTouchFoldsItAtOnce() {
        fold.resume()
        now += 300
        fold.touch()
        assertTrue(fold.folded)
    }

    @Test
    fun onlyResumedTimeCounts() {
        // Behind a dialog or in the background from the start: nothing is used up.
        now += 60_000
        fold.check()
        assertFalse(fold.folded)
        fold.resume()
        now += 3_000
        fold.pause()
        now += 60_000
        fold.check()
        assertFalse(fold.folded)
        assertEquals(2_000L, fold.remainingMillis())
        // The next map, after a rotation or back from the walk, shows the rest.
        fold.resume()
        now += 2_000
        fold.check()
        assertTrue(fold.folded)
    }

    @Test
    fun twoMapsResumedAtOnceCountOnce() {
        fold.resume()
        now += 1_000
        fold.resume()
        now += 1_000
        fold.pause()
        assertEquals(3_000L, fold.remainingMillis())
        now += 1_000
        fold.pause()
        assertEquals(2_000L, fold.remainingMillis())
        // A pause too many is ignored.
        fold.pause()
        assertEquals(2_000L, fold.remainingMillis())
    }

    @Test
    fun aNewStartOfTheAppShowsItAgainForItsWholeTime() {
        fold.resume()
        now += 5_000
        fold.check()
        assertTrue(fold.folded)
        fold.reset()
        assertFalse(fold.folded)
        assertEquals(5_000L, fold.remainingMillis())
        now += 4_000
        fold.check()
        assertFalse(fold.folded)
        now += 1_000
        fold.check()
        assertTrue(fold.folded)
    }

    @Test
    fun onceFoldedItStaysFoldedForLaterMaps() {
        fold.touch()
        fold.resume()
        fold.pause()
        assertTrue(fold.folded)
    }
}
