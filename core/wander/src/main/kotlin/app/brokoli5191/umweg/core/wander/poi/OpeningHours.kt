package app.brokoli5191.umweg.core.wander.poi

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * The part of OpenStreetMap's `opening_hours` syntax that can be read for sure
 * (<https://wiki.openstreetmap.org/wiki/Key:opening_hours/specification>): rules separated by
 * `;`, each `24/7`, or months (`Nov-Feb`, `Apr,Aug-Sep`, optionally followed by `:`), weekdays
 * (`Mo-Fr`, `Sa,Su`) and times (`06:30-20:00`, several separated by `,`, past midnight as
 * `22:00-02:00` or `22:00-26:00`), or `off`/`closed`. A rule without times is open all day;
 * one without months or weekdays applies to every day. A later rule replaces the earlier ones
 * for the days it names, as the specification says.
 *
 * Anything else, such as public holidays (`PH`), sunrise or dusk, week numbers, dates, fallback
 * rules (`||`) or comments, is not read: [parse] returns null, and the caller must count the
 * place as possibly closed.
 */
class OpeningHours private constructor(private val rules: List<Rule>) {
    private class Rule(val months: Set<Month>?, val days: Set<DayOfWeek>?, val spans: List<IntRange>) {
        fun selects(month: Month, day: DayOfWeek) = (months == null || month in months) && (days == null || day in days)
    }

    /**
     * Whether the place is open at every minute from [from] to [to], each read on the clocks of
     * [from]'s time zone: a minute the clocks skip in spring is not there, and one they repeat
     * in autumn counts twice.
     */
    fun isOpenThroughout(from: ZonedDateTime, to: ZonedDateTime): Boolean {
        var t = from.truncatedTo(ChronoUnit.MINUTES)
        while (!t.isAfter(to)) {
            if (!isOpenAt(t.toLocalDateTime())) return false
            t = t.plusMinutes(1)
        }
        return true
    }

    /** Whether the place is open at every minute from [from] to [to], on clocks that are never put forward or back. */
    fun isOpenThroughout(from: LocalDateTime, to: LocalDateTime): Boolean =
        isOpenThroughout(from.atZone(ZoneOffset.UTC), to.atZone(ZoneOffset.UTC))

    /** Whether the place is open at [time], to the minute. */
    fun isOpenAt(time: LocalDateTime): Boolean {
        val minute = time.hour * 60 + time.minute
        val today = ruleFor(time.month, time.dayOfWeek)
        if (today != null && today.spans.any { minute in it }) return true
        // A day that is off is off all day, also where a span of the day before runs into it.
        if (today != null && today.spans.isEmpty()) return false
        // A span of the day before that runs past midnight, unless a later rule names today: that
        // rule replaces all of today, also what the night before ran into it.
        val before = time.minusDays(1)
        val yesterday = ruleFor(before.month, before.dayOfWeek) ?: return false
        if (today != null && rules.indexOf(today) > rules.indexOf(yesterday)) return false
        return yesterday.spans.any { minute + MINUTES_A_DAY in it }
    }

    /** The rule that holds for a day: the last one that names it. */
    private fun ruleFor(month: Month, day: DayOfWeek): Rule? = rules.lastOrNull { it.selects(month, day) }

    companion object {
        private const val MINUTES_A_DAY = 24 * 60

        private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        private val DAYS = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
        private val TIME_SPAN = Regex("""(\d\d):(\d\d)-(\d\d):(\d\d)""")

        /** The hours [value] gives, or null where it says anything this class does not read. */
        fun parse(value: String): OpeningHours? {
            val rules = value.split(';').map { it.trim() }
            if (rules.isEmpty() || rules.any { it.isEmpty() }) return null
            return OpeningHours(rules.map { parseRule(it) ?: return null })
        }

        private fun parseRule(text: String): Rule? {
            if (text == "24/7") return Rule(null, null, listOf(0 until MINUTES_A_DAY))
            var tokens = text.split(' ').filter { it.isNotEmpty() }
            var months: Set<Month>? = null
            var days: Set<DayOfWeek>? = null
            tokens.firstOrNull()?.let { first ->
                ranges(first.removeSuffix(":"), MONTHS)?.let { found ->
                    months = found.map { Month.of(it + 1) }.toSet()
                    tokens = tokens.drop(1)
                }
            }
            tokens.firstOrNull()?.let { first ->
                ranges(first.removeSuffix(":"), DAYS)?.let { found ->
                    days = found.map { DayOfWeek.of(it + 1) }.toSet()
                    tokens = tokens.drop(1)
                }
            }
            if (months == null && days == null && tokens.isEmpty()) return null
            val spans = when {
                tokens.isEmpty() -> listOf(0 until MINUTES_A_DAY)
                tokens.size == 1 && (tokens[0] == "off" || tokens[0] == "closed") -> emptyList()
                tokens.size == 1 -> tokens[0].split(',').map { span(it) ?: return null }
                else -> return null
            }
            return Rule(months, days, spans)
        }

        /** `Nov-Feb,Apr` as indices into [names], ranges wrapping round; null if it is not such a list. */
        private fun ranges(text: String, names: List<String>): Set<Int>? {
            val found = mutableSetOf<Int>()
            for (part in text.split(',')) {
                val ends = part.split('-')
                if (ends.size !in 1..2) return null
                val from = names.indexOf(ends[0]).takeIf { it >= 0 } ?: return null
                val to = names.indexOf(ends.last()).takeIf { it >= 0 } ?: return null
                var i = from
                while (true) {
                    found += i
                    if (i == to) break
                    i = (i + 1) % names.size
                }
            }
            return found
        }

        /** `06:30-20:00` as the minutes of the day it covers; past midnight beyond 24 * 60. */
        private fun span(text: String): IntRange? {
            val m = TIME_SPAN.matchEntire(text) ?: return null
            val (h1, m1, h2, m2) = m.destructured.toList().map { it.toInt() }
            if (h1 > 24 || m1 > 59 || h2 > 48 || m2 > 59) return null
            val from = h1 * 60 + m1
            var to = h2 * 60 + m2
            if (from >= MINUTES_A_DAY) return null
            if (to <= from) to += MINUTES_A_DAY
            if (to > 2 * MINUTES_A_DAY) return null
            return from until to
        }
    }
}
