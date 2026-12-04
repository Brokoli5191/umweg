package app.brokoli5191.umweg.core.design.format

import android.icu.text.MeasureFormat
import android.icu.text.NumberFormat
import android.icu.util.LocaleData
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.icu.util.ULocale
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** How distances are written. It follows the locale; there is no setting (docs/SPEC.md, flow D). */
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
    }
}

/**
 * Distances and durations for people, per locale (docs/SPEC.md, section 8). ICU writes the
 * number together with its unit, so no text is assembled from pieces.
 */
object Formats {
    /** A walking distance: "850 m", "3.4 km"; "390 ft", "2.1 mi" in the US. */
    fun distance(meters: Double, locale: Locale, units: UnitSystem = UnitSystem.of(locale)): String {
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
