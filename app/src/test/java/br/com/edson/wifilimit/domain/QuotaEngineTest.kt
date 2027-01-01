package br.com.edson.wifilimit.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class QuotaEngineTest {
    private val day = LocalDate.of(2026, 12, 28)
    private fun state(limit: Int = 120) = QuotaState(DailyQuota(day, limit))
    private fun sample(
        ms: Long,
        network: Connection = Connection.WIFI,
        screen: Boolean = true,
        unlocked: Boolean = true,
        enabled: Boolean = true,
        date: LocalDate = day,
    ) = UsageSample(date, ms, network, screen, unlocked, enabled)

    private fun seq(initial: QuotaState, vararg events: UsageSample): QuotaState =
        events.fold(initial, QuotaEngine::observe)

    @Test fun firstSampleNeverCharges() {
        assertEquals(0L, seq(state(), sample(2345)).quota.usedMs)
    }
    @Test fun wifiActiveAccumulates() {
        assertEquals(2000L, seq(state(), sample(0), sample(1000), sample(2000)).quota.usedMs)
    }
    @Test fun screenOffDoesNotCount() {
        assertEquals(0L, seq(state(), sample(0), sample(1000, screen=false), sample(2000, screen=false)).quota.usedMs)
    }
    @Test fun lockedDoesNotCount() {
        assertEquals(0L, seq(state(), sample(0,unlocked=false), sample(1000,unlocked=false)).quota.usedMs)
    }
    @Test fun mobileDataDoesNotCount() {
        assertEquals(0L, seq(state(), sample(0,Connection.CELLULAR), sample(1000,Connection.CELLULAR)).quota.usedMs)
    }
    @Test fun unknownConnectionDoesNotCount() {
        assertEquals(0L, seq(state(), sample(0,Connection.UNKNOWN), sample(1000,Connection.UNKNOWN)).quota.usedMs)
    }
    @Test fun reconnectWifiKeepsUsedTime() {
        val s = seq(state(), sample(0), sample(1000),sample(2000,Connection.NONE),sample(3000),sample(4000))
        assertEquals(2000L,s.quota.usedMs)
    }
    @Test fun disabledNeverCounts() {
        assertEquals(0L, seq(state(), sample(0,enabled=false), sample(1000,enabled=false)).quota.usedMs)
    }
    @Test fun longGapDoesNotGuess() {
        assertEquals(0L, seq(state(), sample(0), sample(60_001)).quota.usedMs)
    }
    @Test fun rebootClockDoesNotCharge() {
        assertEquals(0L, seq(state(), sample(30000), sample(10)).quota.usedMs)
    }
    @Test fun capsAtBudgetAndBlocksWifi() {
        val s = QuotaState(DailyQuota(day, 1, 59_500))
        val result = seq(s, sample(0),sample(1000))
        assertEquals(60_000L,result.quota.usedMs)
        assertTrue(QuotaEngine.shouldBlock(result))
    }
    @Test fun exhaustedButCellularNotBlocked() {
        val s = QuotaState(DailyQuota(day, 1,60_000),sample(1000,Connection.CELLULAR))
        assertFalse(QuotaEngine.shouldBlock(s))
    }
    @Test fun disabledWithExhaustedQuotaIsNotBlocked() {
        val s = QuotaState(DailyQuota(day, 1,60_000),sample(1000,enabled=false))
        assertFalse(QuotaEngine.shouldBlock(s))
    }
    @Test fun newDayResetsQuotaAndBonus() {
        val s = seq(QuotaState(DailyQuota(day, 120,60_000,15)),sample(10,date=day.plusDays(1)))
        assertEquals(0L,s.quota.usedMs)
        assertEquals(0,s.quota.extraMinutes)
        assertEquals(day.plusDays(1),s.quota.day)
    }
    @Test fun backwardDateDoesNotReset() {
        val s = seq(QuotaState(DailyQuota(day, 120,60_000)),sample(10,date=day.minusDays(1)))
        assertEquals(60_000L,s.quota.usedMs)
        assertEquals(day,s.quota.day)
    }
    @Test fun authenticatedDayCorrectsFutureDateWithoutGrantingQuota() {
        val original = QuotaState(DailyQuota(day.plusDays(9), 1, 60_000, 15), sample(1000))
        val corrected = QuotaEngine.correctFutureDay(original, day)
        assertEquals(day, corrected.quota.day)
        assertEquals(60_000L, corrected.quota.usedMs)
        assertEquals(0, corrected.quota.extraMinutes)
        assertTrue(corrected.quota.exhausted)
        assertNull(corrected.previous)
        assertEquals(corrected, QuotaEngine.correctFutureDay(corrected, day))
    }
    @Test fun timeExtensionReleasesQuota() {
        val s = QuotaState(DailyQuota(day,1,60_000),sample(1000))
        val extended = QuotaEngine.addExtra(s,15)
        assertFalse(QuotaEngine.shouldBlock(extended))
        assertEquals(900_000L,extended.quota.remainingMs)
    }
    @Test fun limitChangeDoesNotEraseConsumption() {
        val s = QuotaEngine.setLimit(QuotaState(DailyQuota(day,120,60_000)),90)
        assertEquals(60_000L,s.quota.usedMs)
        assertEquals(90,s.quota.limitMinutes)
    }
    @Test fun resetCounterPreservesConfiguredLimitAndClearsBonus() {
        val original = QuotaState(DailyQuota(day, 120, 60_000, 15), sample(1000))
        val reset = QuotaEngine.resetForTest(original)
        assertEquals(day, reset.quota.day)
        assertEquals(120, reset.quota.limitMinutes)
        assertEquals(0L, reset.quota.usedMs)
        assertEquals(0, reset.quota.extraMinutes)
        assertNull(reset.previous)
    }
    @Test fun oneMinuteTestResetsAndAccumulatesToExactlySixtySeconds() {
        val initial = QuotaEngine.resetForTest(QuotaState(DailyQuota(day, 120, 100_000, 15), sample(0)), 1)
        assertEquals(60_000L, initial.quota.remainingMs)
        val exhausted = (0L..60L).fold(initial) { value, second ->
            QuotaEngine.observe(value, sample(second * 1000))
        }
        assertEquals(60_000L, exhausted.quota.usedMs)
        assertTrue(exhausted.quota.exhausted)
    }
    @Test fun resetDiscardsOldSampleBeforeCountingAgain() {
        val initial = QuotaState(DailyQuota(day, 1, 60_000), sample(1000))
        val reset = QuotaEngine.resetForTest(initial)
        assertEquals(0L, QuotaEngine.observe(reset, sample(2000)).quota.usedMs)
        assertEquals(1000L, seq(reset, sample(2000), sample(3000)).quota.usedMs)
    }
    @Test fun retirarBonusPreservaConsumoELimite() {
        val state = QuotaState(DailyQuota(LocalDate.of(2026, 12, 29), limitMinutes = 60, usedMs = 4_000_000, extraMinutes = 20))
        val updated = QuotaEngine.clearExtra(state)
        assertEquals(0, updated.quota.extraMinutes)
        assertEquals(60, updated.quota.limitMinutes)
        assertEquals(4_000_000L, updated.quota.usedMs)
        assertTrue(updated.quota.exhausted)
    }
}
