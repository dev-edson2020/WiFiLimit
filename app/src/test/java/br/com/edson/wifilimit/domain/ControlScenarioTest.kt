package br.com.edson.wifilimit.domain

import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

/**
 * Simulates the pure schedule/quota/authorization decision pipeline.
 * It does not stand in for the Android VPN or real-device tests.
 */
class ControlScenarioTest {
    private val day = LocalDateTime.of(2026, 12, 28, 12, 0)
    private fun blocked(quota: DailyQuota, schedule: WeeklySchedule, now: LocalDateTime,
                        manual: Boolean = false, running: Boolean = true,
                        network: Connection = Connection.WIFI, validated: Boolean = true, armed: Boolean = true): Boolean =
        BlockPolicy.shouldEnforce(armed, running,
            RestrictionPolicy.reason(manual, schedule.blocks(now), quota.exhausted) != null,
            network, validated, false)

    @Test fun manualPauseDoesNotChargeAndReleaseAllowsCounting() {
        val schedule = WeeklySchedule()
        var state = QuotaState(DailyQuota(day.toLocalDate(), 1))
        for (sec in 0..20) {
            val paused = sec in 5..14
            val applied = blocked(state.quota, schedule, day.plusSeconds(sec.toLong()), paused)
            if (sec == 5 || sec == 15) state = state.copy(previous = null)
            state = QuotaEngine.observe(state, UsageSample(day.toLocalDate(), sec * 1000L, Connection.WIFI,
                true, true, RestrictionPolicy.measurementEnabled(true, applied)))
        }
        assertEquals(9_000L, state.quota.usedMs)
        assertFalse(state.quota.exhausted)
    }

    @Test fun extraTimeReleasesQuotaButNotScheduleOrManualPause() {
        val exhausted = DailyQuota(day.toLocalDate(), 1, 60_000)
        val extension = QuotaEngine.addExtra(QuotaState(exhausted), 15).quota
        val disabled = WeeklySchedule()
        val restrictedNow = WeeklySchedule(true, 1, 11 * 60, 13 * 60)
        assertTrue(blocked(exhausted, disabled, day))
        assertFalse(blocked(extension, disabled, day))
        assertTrue(blocked(extension, restrictedNow, day))
        assertTrue(blocked(extension, disabled, day, manual = true))
    }

    @Test fun stoppingOrChangingToMobileAlwaysReleasesRegardlessOfEveryRestriction() {
        val exhausted = DailyQuota(day.toLocalDate(), 1, 60_000)
        val scheduled = WeeklySchedule(true, 1, 11 * 60, 13 * 60)
        assertTrue(blocked(exhausted, scheduled, day, manual = true))
        assertFalse(blocked(exhausted, scheduled, day, manual = true, running = false))
        assertFalse(blocked(exhausted, scheduled, day, manual = true, network = Connection.CELLULAR))
        assertFalse(blocked(exhausted, scheduled, day, manual = true, validated = false))
        assertFalse(blocked(exhausted, scheduled, day, manual = true, armed = false))
    }

    @Test fun midnightResetsQuotaButKeepsOvernightRestrictionUntilMorning() {
        val start = LocalDateTime.of(2026, 12, 28, 23, 59, 59)
        val rule = WeeklySchedule(true, 1, 22 * 60, 7 * 60)
        val old = QuotaState(DailyQuota(start.toLocalDate(), 1, 60_000, 0))
        val next = start.plusSeconds(1)
        val renewed = QuotaEngine.observe(old, UsageSample(next.toLocalDate(), 1000, Connection.WIFI, true, true, false))
        assertEquals(0L, renewed.quota.usedMs)
        assertTrue(blocked(renewed.quota, rule, next))
        assertFalse(blocked(renewed.quota, rule, next.withHour(7)))
    }

    @Test fun scheduleTruthTableAcrossFullWeekMatchesExplicitIntervals() {
        val rules = listOf(
            WeeklySchedule(true, 127, 8 * 60, 12 * 60),
            WeeklySchedule(true, 1, 22 * 60, 7 * 60),
            WeeklySchedule(true, 64, 23 * 60 + 59, 0),
            WeeklySchedule(true, 0b0101010, 0, 23 * 60 + 59),
        )
        val monday = day.withHour(0)
        rules.forEach { rule ->
            val intervals = (-1L..6L).map { monday.plusDays(it) }.filter { rule.selected(it.dayOfWeek) }
                .map { date -> date.plusMinutes(rule.startMinute.toLong()) to date.plusMinutes(rule.endMinute.toLong() +
                            if (rule.endMinute < rule.startMinute) 1440 else 0) }
            for (minute in 0L until 7 * 1440) {
                val time = monday.plusMinutes(minute)
                val expected = intervals.any { (from, to) -> time >= from && time < to }
                assertEquals(time.toString(), expected, rule.blocks(time))
            }
        }
    }
}
