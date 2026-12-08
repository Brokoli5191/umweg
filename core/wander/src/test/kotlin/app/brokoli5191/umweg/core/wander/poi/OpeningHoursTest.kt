package app.brokoli5191.umweg.core.wander.poi

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class OpeningHoursTest {
    private fun hours(value: String) = checkNotNull(OpeningHours.parse(value)) { "unreadable: $value" }

    // 2026-12-07 is a Monday.
    private fun at(day: Int, hour: Int, minute: Int = 0, month: Int = 12) = LocalDateTime.of(2026, month, day, hour, minute)

    @Test
    fun allTheTime() {
        val h = hours("24/7")
        assertTrue(h.isOpenAt(at(7, 3)))
        assertTrue(h.isOpenThroughout(at(7, 23, 30), at(8, 0, 30)))
    }

    @Test
    fun timesOnEveryDay() {
        val h = hours("06:30-22:00")
        assertFalse(h.isOpenAt(at(13, 6, 29)))
        assertTrue(h.isOpenAt(at(13, 6, 30)))
        assertTrue(h.isOpenAt(at(13, 21, 59)))
        assertFalse(h.isOpenAt(at(13, 22, 0)))
    }

    @Test
    fun weekdaysAndADayLeftOutIsClosed() {
        val h = hours("Mo-Fr 07:00-19:00; Sa 09:00-12:00,13:00-19:00")
        assertTrue(h.isOpenAt(at(11, 7))) // Friday
        assertFalse(h.isOpenAt(at(12, 12, 30))) // Saturday, lunch
        assertTrue(h.isOpenAt(at(12, 13)))
        assertFalse(h.isOpenAt(at(13, 12))) // Sunday: no rule names it
    }

    /** Augarten, Vienna, as tagged on 2026-12-08: months wrap round the year end, a later rule wins for its days. */
    @Test
    fun monthsWrappingRoundTheYear() {
        val h = hours("Nov-Feb 07:00-17:30; Mar 07:00-19:00; Apr,Aug-Sep 06:30-20:00; May-Jul 06:30-21:00; Oct 06:30-19:00")
        assertTrue(h.isOpenAt(at(7, 17, 29)))
        assertFalse(h.isOpenAt(at(7, 17, 30)))
        assertTrue(h.isOpenAt(LocalDateTime.of(2027, 1, 15, 7, 0)))
        assertTrue(h.isOpenAt(at(15, 20, 59, month = 6)))
        assertFalse(h.isOpenAt(at(15, 21, 0, month = 6)))
        assertTrue(h.isOpenAt(at(15, 19, 59, month = 8)))
    }

    @Test
    fun monthsWithAColonAndWeekdays() {
        val h = hours("Apr-Sep: Mo-Su 07:00-19:00; Oct-Mar: Mo-Su 07:00-15:00")
        assertFalse(h.isOpenAt(at(7, 15, 0)))
        assertTrue(h.isOpenAt(at(7, 18, 59, month = 9)))
    }

    @Test
    fun aSpanPastMidnightRunsIntoTheNextDay() {
        val h = hours("Fr 22:00-02:00")
        assertTrue(h.isOpenAt(at(11, 23)))
        assertTrue(h.isOpenAt(at(12, 1, 59))) // Saturday night
        assertFalse(h.isOpenAt(at(12, 2, 0)))
        assertTrue(hours("Fr 22:00-26:00").isOpenAt(at(12, 1, 0)))
    }

    @Test
    fun aDayOffIsOffAllDay() {
        val h = hours("Mo-Su 06:00-02:00; Tu off")
        assertTrue(h.isOpenAt(at(7, 23))) // Monday night
        assertFalse(h.isOpenAt(at(8, 0))) // Tuesday 00:00 would be Monday's span, but Tuesday is off, all of it
        assertFalse(h.isOpenAt(at(8, 10)))
        assertFalse(h.isOpenAt(at(9, 1))) // and nothing runs over from Tuesday into Wednesday
        assertTrue(h.isOpenAt(at(9, 6)))
        assertTrue(h.isOpenAt(at(10, 1))) // Thursday 01:00, from Wednesday
    }

    /**
     * A later rule that names a day replaces all of it, also the part a span of the day before
     * ran into (the specification's own example: `Sa 16:00-03:00; Su 16:00-23:00` is closed early
     * on Sunday). Where the night's rule is the later one, the night stays open.
     */
    @Test
    fun aLaterRuleForTheDayEndsTheNightBefore() {
        assertFalse(hours("Sa 16:00-03:00; Su 16:00-23:00").isOpenAt(at(6, 1))) // Sunday 01:00
        assertFalse(hours("Mo-Su 08:00-02:00; Su 10:00-20:00").isOpenAt(at(6, 1)))
        assertFalse(hours("Mo-Su 08:00-02:00; Mo 08:00-18:00").isOpenAt(at(7, 1))) // Monday 01:00
        assertFalse(hours("Fr 22:00-02:00; Sa 10:00-12:00").isOpenAt(at(12, 1))) // Saturday 01:00
        assertFalse(hours("Su 10:00-01:00; Mo 08:00-18:00").isOpenThroughout(at(6, 23, 30), at(7, 0, 59)))
        assertTrue(hours("Su 10:00-20:00; Sa 16:00-03:00").isOpenAt(at(6, 1)))
        assertTrue(hours("Mo-Su 08:00-02:00").isOpenAt(at(6, 1)))
    }

    @Test
    fun closedAlone() {
        val h = hours("closed")
        assertFalse(h.isOpenAt(at(7, 12)))
    }

    @Test
    fun throughoutAWindowThatRunsPastClosing() {
        val h = hours("06:50-20:30")
        assertTrue(h.isOpenThroughout(at(7, 19, 0), at(7, 20, 29)))
        assertFalse(h.isOpenThroughout(at(7, 19, 0), at(7, 20, 30)))
        assertFalse(h.isOpenThroughout(at(7, 6, 40), at(7, 8, 0)))
    }

    /** Everything else may mean closed at any time: public holidays, the sun, fallbacks, comments, open-ended times, typos. */
    @Test
    fun whatIsNotReadIsNull() {
        for (value in listOf(
            "Mo-Fr 07:00-19:00; Sa 09:00-19:00; Su,PH 10:00-19:00",
            "Apr-Sep Mo-Fr 07:00-18:00; Oct-Mar Mo-Fr 08:00-17:00; PH closed",
            "Mo-Th,Sa,Su 09:00-sunset; Fr 11:00-sunset; PH 09:00-sunset",
            "sunrise-sunset",
            "Mo-Fr 08:00-12:00 || closed",
            "Mo-Fr 08:00-12:00, We 14:00-18:00",
            "Mo-Fr 08:00-20:00 \"in summer longer\"",
            "Dec 24 off",
            "week 1-20 Mo-Fr 08:00-12:00",
            "Mo[1] 08:00-12:00",
            "08:00+",
            "mo-fr 08:00-12:00",
            "Mo-Fr 8:00-12:00",
            "Mo-Fr 08:00-12:00;",
            "",
            "07:00-25:00-26:00",
        )) {
            assertNull(value, OpeningHours.parse(value))
        }
    }

    @Test
    fun aRuleOfDaysWithoutTimesIsOpenAllDay() {
        val h = hours("Mo-Fr")
        assertTrue(h.isOpenAt(at(7, 3)))
        assertFalse(h.isOpenAt(at(12, 3)))
    }
}
