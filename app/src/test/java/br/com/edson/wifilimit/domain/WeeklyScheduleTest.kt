package br.com.edson.wifilimit.domain

import java.time.DayOfWeek
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class WeeklyScheduleTest {
    private fun monday(hour: Int, minute: Int) = LocalDateTime.of(2026, 12, 28, hour, minute)
    private val mondayMask = 1
    private val mondayNight = WeeklySchedule(true, mondayMask, 22 * 60, 7 * 60)

    @Test fun disabledNeverBlocks() = assertFalse(WeeklySchedule().blocks(monday(23, 59)))
    @Test fun daytimeStartInclusiveEndExclusive() {
        val rule = WeeklySchedule(true, mondayMask, 8 * 60, 9 * 60)
        assertFalse(rule.blocks(monday(7, 59)))
        assertTrue(rule.blocks(monday(8, 0)))
        assertTrue(rule.blocks(monday(8, 59)))
        assertFalse(rule.blocks(monday(9, 0)))
    }
    @Test fun midnightCrossingStartAndEnd() {
        assertFalse(mondayNight.blocks(monday(21, 59)))
        assertTrue(mondayNight.blocks(monday(22, 0)))
        assertTrue(mondayNight.blocks(monday(23, 59)))
        assertTrue(mondayNight.blocks(monday(0, 0).plusDays(1)))
        assertTrue(mondayNight.blocks(monday(6, 59).plusDays(1)))
        assertFalse(mondayNight.blocks(monday(7, 0).plusDays(1)))
    }
    @Test fun selectedDayMeansStartNotEnd() {
        assertFalse(mondayNight.blocks(monday(6, 0)))
        assertFalse(mondayNight.blocks(monday(22, 30).plusDays(1)))
    }
    @Test fun wrapsSundayIntoMonday() {
        val sunday = WeeklySchedule(true, 1 shl (DayOfWeek.SUNDAY.value - 1), 22 * 60, 7 * 60)
        assertTrue(sunday.blocks(monday(0, 15)))
        assertFalse(sunday.blocks(monday(7, 0)))
    }
    @Test fun allDaysNight() {
        val rule = WeeklySchedule(true, 127, 22 * 60, 7 * 60)
        for (offset in 0L..6L) {
            assertTrue(rule.blocks(monday(6, 59).plusDays(offset)))
            assertFalse(rule.blocks(monday(12, 0).plusDays(offset)))
        }
    }
    @Test fun lastMinuteAndZeroEnd() {
        val rule = WeeklySchedule(true, mondayMask, 1439, 0)
        assertTrue(rule.blocks(monday(23, 59)))
        assertFalse(rule.blocks(monday(0, 0).plusDays(1)))
    }
    @Test fun rejectsEnabledEmptyDays() {
        assertThrows(IllegalArgumentException::class.java) { WeeklySchedule(true, 0, 1320, 420) }
    }
    @Test fun rejectsEnabledSameStartAndEnd() {
        assertThrows(IllegalArgumentException::class.java) { WeeklySchedule(true, 127, 420, 420) }
    }
    @Test fun rejectsInvalidMinutesAndDaysMask() {
        assertThrows(IllegalArgumentException::class.java) { WeeklySchedule(false, 128, 1320, 420) }
        assertThrows(IllegalArgumentException::class.java) { WeeklySchedule(false, 127, 1440, 420) }
        assertThrows(IllegalArgumentException::class.java) { WeeklySchedule(false, 127, 1320, -1) }
    }
    @Test fun parsesClockValuesStrictly() {
        assertEquals(1320, WeeklySchedule.parseTime("22:00"))
        assertEquals(420, WeeklySchedule.parseTime("0700"))
        assertEquals(0, WeeklySchedule.parseTime("00:00"))
        assertEquals(1439, WeeklySchedule.parseTime("23:59"))
        listOf("24:00", "23:60", "7:00", "7", "abcdef", "-100", "12 01").forEach {
            assertNull(WeeklySchedule.parseTime(it))
        }
        assertEquals("07:00", WeeklySchedule.formatTime(420))
    }
    @Test fun manualPauseIndependentOfQuotaAndSchedule() {
        assertEquals(RestrictionReason.MANUAL, RestrictionPolicy.reason(true, false, false))
        assertNull(RestrictionPolicy.reason(false, false, false))
    }
    @Test fun takingAwayManualPauseDoesNotOverrideOtherRules() {
        assertEquals(RestrictionReason.MANUAL, RestrictionPolicy.reason(true, true, true))
        assertEquals(RestrictionReason.SCHEDULE, RestrictionPolicy.reason(false, true, true))
        assertEquals(RestrictionReason.QUOTA, RestrictionPolicy.reason(false, false, true))
    }
    @Test fun quotaExtraTimeDoesNotOverrideSchedule() {
        assertEquals(RestrictionReason.SCHEDULE, RestrictionPolicy.reason(false, true, false))
    }
    @Test fun manualScheduleAndQuotaNeverBlockMobileData() {
        val reasons = listOf(RestrictionReason.MANUAL, RestrictionReason.SCHEDULE, RestrictionReason.QUOTA)
        reasons.forEach { _ -> assertFalse(BlockPolicy.shouldEnforce(true, true, true, Connection.CELLULAR, true, false)) }
    }
    @Test fun noMeasurementDuringAppliedBlock() {
        assertFalse(RestrictionPolicy.measurementEnabled(true, true))
        assertTrue(RestrictionPolicy.measurementEnabled(true, false))
        assertFalse(RestrictionPolicy.measurementEnabled(false, false))
    }
}
