package app.brokoli5191.umweg.core.design.format

import android.content.Context
import android.provider.Settings
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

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

    @Test
    fun theUnitsAreThoseOfTheSystemsRegionNotOfTheAppLanguage() {
        val english = Locale.forLanguageTag("en")
        // A user in Austria who picks English in the app: the picker sets the bare tag "en", ICU's US.
        assertEquals(UnitSystem.Us, UnitSystem.of(english))
        assertEquals(UnitSystem.Metric, UnitSystem.forDevice(english, system = Locale.forLanguageTag("de-AT")))
        assertEquals(UnitSystem.Metric, UnitSystem.forDevice(english, system = Locale.forLanguageTag("en-AT")))
        assertEquals(UnitSystem.Us, UnitSystem.forDevice(english, system = us))
        assertEquals(UnitSystem.Uk, UnitSystem.forDevice(english, system = uk))
        assertEquals(UnitSystem.Us, UnitSystem.forDevice(austria, system = us))
    }

    @Test
    fun aSystemLocaleWithoutARegionLeavesTheUnitsToTheAppLocale() {
        assertEquals(UnitSystem.Uk, UnitSystem.forDevice(uk, system = Locale.forLanguageTag("de")))
        assertEquals(UnitSystem.Metric, UnitSystem.forDevice(austria, system = Locale.forLanguageTag("en")))
    }

    @Test
    @Config(sdk = [34], qualifiers = "de-rAT")
    fun theSystemLocaleIsReadWithTheLocaleManagerOnAndroid13AndUp() {
        // Robolectric's LocaleManager answers with the system configuration, so this cannot tell it
        // from the app's per-app language; it checks that the call works and reads the region.
        assertEquals(austria, systemLocale(context))
        val system = systemLocale(context)
        assertEquals("850 m", Formats.distance(851.0, Locale.forLanguageTag("en"), UnitSystem.forDevice(Locale.forLanguageTag("en"), system)).normalized())
    }

    @Test
    @Config(sdk = [28], qualifiers = "en-rUS")
    fun theSystemLocaleBelowAndroid13IsTheConfigurationsFirstLocale() {
        assertEquals(us, systemLocale(context))
        val english = Locale.forLanguageTag("en")
        assertEquals("2.1 mi", Formats.distance(3_412.0, english, UnitSystem.forDevice(english, systemLocale(context))).normalized())
        // A German-speaking user in the US still gets what the region uses.
        assertEquals("2,1 mi", Formats.distance(3_412.0, austria, UnitSystem.forDevice(austria, systemLocale(context))).normalized())
    }

    @Test
    fun aValueIsNotBrokenOverTwoLines() {
        // ICU separates number and unit by a plain space in some languages: a line must not end there.
        for (locale in listOf(austria, us, uk, Locale.forLanguageTag("de"), Locale.forLanguageTag("fr-FR"))) {
            val values = listOf(
                Formats.distance(851.0, locale, UnitSystem.Metric),
                Formats.distance(3_412.0, locale, UnitSystem.Us),
                Formats.duration(2_478.5, locale),
                Formats.duration(3_900.0, locale),
                Formats.duration(7_200.0, locale),
                Formats.timeOfDay(noon, locale, is24Hour = false, zone = ZoneOffset.UTC),
            )
            for (value in values) assertFalse("\"$value\" ($locale) has a breakable space", ' ' in value)
        }
    }

    private val noon = ZonedDateTime.of(2026, 3, 1, 14, 35, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun theArrivalTimeIsInTheHoursTheUserWantsAndTheLanguageOfTheApp() {
        val english = Locale.forLanguageTag("en")
        assertEquals("14:35", Formats.timeOfDay(noon, english, is24Hour = true, zone = ZoneOffset.UTC).normalized())
        assertEquals("2:35 PM", Formats.timeOfDay(noon, english, is24Hour = false, zone = ZoneOffset.UTC).normalized())
        assertEquals("14:35", Formats.timeOfDay(noon, austria, is24Hour = true, zone = ZoneOffset.UTC).normalized())
        assertEquals("2:35 PM", Formats.timeOfDay(noon, austria, is24Hour = false, zone = ZoneOffset.UTC).normalized())
        // The zone is the phone's by default, here the one of the arrival.
        assertEquals("16:35", Formats.timeOfDay(noon, english, is24Hour = true, zone = ZoneOffset.ofHours(2)))
    }

    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun theClockIsThatOfTheSystemsRegionUnlessTheUserChoseOne() {
        assertFalse(Formats.is24Hour(context, system = us))
        assertTrue(Formats.is24Hour(context, system = austria))
        assertTrue(Formats.is24Hour(context, system = Locale.forLanguageTag("en-AT")))
    }

    @Test
    fun anExplicitClockSettingWins() {
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
        assertTrue(Formats.is24Hour(context, system = us))
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "12")
        assertFalse(Formats.is24Hour(context, system = austria))
    }

    private fun distance(meters: Double, locale: Locale) = Formats.distance(meters, locale, UnitSystem.of(locale)).normalized()

    private fun duration(seconds: Double, locale: Locale) = Formats.duration(seconds, locale).normalized()

    private fun String.normalized() = replace('\u00A0', ' ').replace('\u202F', ' ')
}
