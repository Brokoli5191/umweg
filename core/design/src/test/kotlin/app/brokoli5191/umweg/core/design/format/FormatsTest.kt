package app.brokoli5191.umweg.core.design.format

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** ICU on Robolectric's Android; spaces are normalized (ICU puts no-break spaces before units). */
@RunWith(RobolectricTestRunner::class)
class FormatsTest {
    private val austria = Locale.forLanguageTag("de-AT")
    private val us = Locale.forLanguageTag("en-US")
    private val uk = Locale.forLanguageTag("en-GB")

    @Test
    fun unitsFollowTheLocale() {
        assertEquals(UnitSystem.Metric, UnitSystem.of(austria))
        assertEquals(UnitSystem.Us, UnitSystem.of(us))
        assertEquals(UnitSystem.Uk, UnitSystem.of(uk))
    }

    @Test
    fun metricDistances() {
        assertEquals("850 m", distance(851.0, austria))
        assertEquals("990 m", distance(994.0, austria))
        // Rounds up to a full kilometer: written in kilometers, without a decimal.
        assertEquals("1 km", distance(996.0, austria))
        assertEquals("3,4 km", distance(3_412.0, austria))
        assertEquals("12 km", distance(12_345.0, austria))
        assertEquals("7 m", distance(7.2, austria))
    }

    @Test
    fun imperialDistances() {
        assertEquals("390 ft", distance(120.0, us))
        assertEquals("2.1 mi", distance(3_412.0, us))
        assertEquals("130 yd", distance(120.0, uk))
        assertEquals("0.2 mi", distance(300.0, uk))
    }

    @Test
    fun imperialCanBeAskedForWhereverTheLocaleIsMetric() {
        assertEquals("2,1 mi", Formats.distance(3_412.0, austria, UnitSystem.Us).normalized())
    }

    @Test
    fun durations() {
        assertEquals("41 Min.", duration(2_478.5, austria))
        assertEquals("1 Min.", duration(10.0, austria))
        assertEquals("2 Std.", duration(7_200.0, austria))
        assertEquals("1 Std., 5 Min.", duration(3_900.0, austria))
        assertEquals("41 min", duration(2_478.5, us))
        assertEquals("1 hr, 5 min", duration(3_900.0, us))
    }

    private fun distance(meters: Double, locale: Locale) = Formats.distance(meters, locale).normalized()

    private fun duration(seconds: Double, locale: Locale) = Formats.duration(seconds, locale).normalized()

    private fun String.normalized() = replace('\u00A0', ' ').replace('\u202F', ' ')
}
