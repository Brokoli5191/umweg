package app.brokoli5191.umweg.feature.navigate

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Texts of the walk that must hold their shape: no case to get wrong, no split time. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WalkStringsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun theArrivalStaysWithItsTime() {
        assertEquals("arrive\u00A02:35 PM", context.getString(R.string.nav_arrival, "2:35 PM"))
    }

    @Test
    @Config(qualifiers = "de")
    fun theGermanArrivalStaysWithItsTime() {
        assertEquals("Ankunft\u00A014:35", context.getString(R.string.nav_arrival, "14:35"))
    }

    @Test
    @Config(qualifiers = "de")
    fun theGermanLeadInsOfAPlaceNeedNoCase() {
        // The place's name stands on its own line and can be a plural title ("2 Stolpersteine").
        assertEquals("gleich neben dir", context.getString(R.string.nav_passing))
        assertEquals("Gleich neben dir", context.getString(R.string.nav_passing_notification))
    }

    @Test
    @Config(qualifiers = "de")
    fun theGermanLocationLineIsInTheFirstPerson() {
        // The word "ich" itself: "dich", in "Um dich zu Fuß zu führen", does not count.
        assertTrue(Regex("\\bich\\b").containsMatchIn(context.getString(R.string.nav_needs_location_on)))
    }

    @Test
    fun noDetourReadsOnItsOwn() {
        assertEquals("no detour", context.getString(R.string.nav_extra_direct))
    }
}
