package app.brokoli5191.umweg.feature.plan

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The picks through a real [android.os.Bundle], as the system keeps them while the process is gone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SavedPlanTest {
    private fun afterProcessDeath(picks: Picks): Picks {
        val first = SavedStateHandle()
        picks.saveTo(first)
        val bundle = first.savedStateProvider().saveState()
        return Picks.from(SavedStateHandle.createHandle(bundle, null))
    }

    @Test
    fun picksSurviveTheBundle() {
        val picks = Picks(place("Fairground").copy(address = listOf("Gate 3", "Somewhere")), place("Station", Here), detourStop = 4, startFieldShown = true)
        assertEquals(picks, afterProcessDeath(picks))
    }

    @Test
    fun noPicksAreNoPicks() {
        val back = afterProcessDeath(Picks(null, null, detourStop = 1, startFieldShown = false))
        assertNull(back.destination)
        assertNull(back.start)
        assertEquals(1, back.detourStop)
    }
}
