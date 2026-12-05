package app.brokoli5191.umweg.core.design.format

import android.content.Context
import android.content.res.Resources
import android.icu.text.MeasureFormat
import android.icu.text.NumberFormat
import android.icu.text.SimpleDateFormat
import android.icu.util.LocaleData
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.icu.util.TimeZone
import android.icu.util.ULocale
import android.provider.Settings
import android.text.format.DateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** The locale the system is set to; per-app languages do not change it. */
private fun systemLocale(): Locale = Resources.getSystem().configuration.locales[0]

/**
 * How distances are written. It follows the region; there is no setting (docs/SPEC.md, flow D).
 * The app's language is no region: the language picker sets a bare "en", which ICU takes for the
 * US, so a user in Austria who picks English would get feet and miles.
 */
enum class UnitSystem {
    /** Meters and kilometers. */
    Metric,

    /** Feet and miles. */
    Us,

    /** Yards and miles. */
    Uk,
    ;

    companion object {
        fun of(locale: Locale): UnitSystem = when (LocaleData.getMeasurementSystem(ULocale.forLocale(locale))) {
            LocaleData.MeasurementSystem.US -> Us
            LocaleData.MeasurementSystem.UK -> Uk
            else -> Metric
        }

        /**
         * The system for the device: the one of the region the system is set to ([system], by default
         * the first system locale, which the per-app language does not change). A system locale
         * without a region says nothing about units; then [appLocale] decides.
         */
        fun forDevice(appLocale: Locale, system: Locale = systemLocale()): UnitSystem =
            of(if (system.country.isEmpty()) appLocale else system)
    }
}

/**
 * Distances and durations for people, per locale (docs/SPEC.md, section 8). ICU writes the
 * number together with its unit, so no text is assembled from pieces.
 */
object Formats {
    /**
     * A walking distance: "850 m", "3.4 km"; "390 ft", "2.1 mi" in the US. The numbers are written
     * for [locale] (the app's language); the units are the region's, see [UnitSystem.forDevice].
     */
    fun distance(meters: Double, locale: Locale, units: UnitSystem = UnitSystem.forDevice(locale)): String {
        val m = meters.coerceAtLeast(0.0)
        return when (units) {
            UnitSystem.Metric -> distance(m, locale, MeasureUnit.METER, 1.0, MeasureUnit.KILOMETER, 1_000.0, switchAt = 1_000.0)
            UnitSystem.Us -> distance(m, locale, MeasureUnit.FOOT, METERS_PER_FOOT, MeasureUnit.MILE, METERS_PER_MILE, switchAt = METERS_PER_MILE / 10)
            UnitSystem.Uk -> distance(m, locale, MeasureUnit.YARD, METERS_PER_YARD, MeasureUnit.MILE, METERS_PER_MILE, switchAt = METERS_PER_MILE / 10)
        }
    }

    /** A walking time in whole minutes, at least one: "41 min", "1 hr, 5 min". */
    fun duration(seconds: Double, locale: Locale): String {
        val minutes = max(1, (seconds / 60.0).roundToInt())
        val format = MeasureFormat.getInstance(ULocale.forLocale(locale), MeasureFormat.FormatWidth.SHORT)
        val hours = minutes / 60
        val rest = minutes % 60
        return when {
            hours == 0 -> format.format(Measure(minutes, MeasureUnit.MINUTE))
            rest == 0 -> format.format(Measure(hours, MeasureUnit.HOUR))
            else -> format.formatMeasures(Measure(hours, MeasureUnit.HOUR), Measure(rest, MeasureUnit.MINUTE))
        }
    }

    /**
     * The time of day of [millis] as people of [locale] write it, in 24 or 12 hours as [is24Hour] says:
     * "14:35", "2:35 PM". The pattern is ICU's best one for the hour cycle, so the order and the
     * separators are the language's.
     */
    fun timeOfDay(millis: Long, locale: Locale, is24Hour: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        val pattern = DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hm")
        return SimpleDateFormat(pattern, ULocale.forLocale(locale)).apply { timeZone = TimeZone.getTimeZone(java.util.TimeZone.getTimeZone(zone).id) }.format(Date(millis))
    }

    /**
     * Whether the clock is 24 hours: what the user chose in the system's date and time settings
     * ([Settings.System.TIME_12_24]), else the default of the system's region ([system]; the app's
     * language says nothing about it).
     */
    fun is24Hour(context: Context, system: Locale = systemLocale()): Boolean {
        val chosen = try {
            Settings.System.getString(context.contentResolver, Settings.System.TIME_12_24)
        } catch (_: RuntimeException) {
            // No settings to read, as in a preview.
            null
        }
        return when (chosen) {
            "24" -> true
            "12" -> false
            else -> DateFormat.getBestDateTimePattern(system, "j").let { 'H' in it || 'k' in it }
        }
    }

    /**
     * Below [switchAt] meters in the small unit, rounded to tens; above in the large unit with
     * one decimal below ten.
     */
    private fun distance(
        meters: Double,
        locale: Locale,
        small: MeasureUnit,
        smallSize: Double,
        large: MeasureUnit,
        largeSize: Double,
        switchAt: Double,
    ): String {
        val inSmall = meters / smallSize
        val rounded = if (inSmall < 10) inSmall.roundToInt() else (inSmall / 10).roundToInt() * 10
        if (rounded * smallSize < switchAt) return format(locale, Measure(rounded, small), decimals = 0)
        val inLarge = meters / largeSize
        return format(locale, Measure(inLarge, large), decimals = if (inLarge < 10) 1 else 0)
    }

    private fun format(locale: Locale, measure: Measure, decimals: Int): String {
        val uLocale = ULocale.forLocale(locale)
        val number = NumberFormat.getInstance(uLocale).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = decimals
        }
        return MeasureFormat.getInstance(uLocale, MeasureFormat.FormatWidth.SHORT, number).format(measure)
    }

    private const val METERS_PER_FOOT = 0.3048
    private const val METERS_PER_YARD = 0.9144
    private const val METERS_PER_MILE = 1_609.344
}
