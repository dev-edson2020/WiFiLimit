package br.com.edson.wifilimit.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class UsageHistoryTest {
    private val current = LocalDate.of(2026, 12, 29)
    private fun row(daysAgo: Long, used: Long = 60_000L) = UsageDay(current.minusDays(daysAgo), used, 120 * 60_000L)

    @Test fun archivesFinishedConsumption() {
        val finished = DailyQuota(current.minusDays(1), 120, 300_000L, 15)
        val records = UsageHistory.rollover(emptyList(), finished, current)
        assertEquals(listOf(UsageDay(finished.day, 300_000L, 135 * 60_000L)), records)
    }
    @Test fun doesNotInventRecordsOnSkippedOrUnobservedDay() {
        val finished = DailyQuota(current.minusDays(2), 120)
        assertTrue(UsageHistory.rollover(emptyList(), finished, current).isEmpty())
    }
    @Test fun lastSevenDaysIncludeTodayAndSixArchivedDays() {
        val records = (1L..12L).map { row(it) }
        val timeline = UsageHistory.timeline(records, DailyQuota(current, 120, 120_000L))
        assertEquals(7, timeline.size)
        assertTrue(timeline.first().current)
        assertEquals(120_000L, timeline.first().recorded?.usedMs)
        assertEquals(current.minusDays(6), timeline.last().date)
    }
    @Test fun missingRecordNotZero() {
        val timeline = UsageHistory.timeline(listOf(row(2)), DailyQuota(current))
        assertNull(timeline[1].recorded)
        assertNotNull(timeline[2].recorded)
    }
    @Test fun malformedRowsAndFutureDatesIgnored() {
        val good = row(1)
        val raw = UsageHistory.encode(listOf(good)) + "\ninvalid\n2026-12-28|-2|60000\n2026-12-30|1000|60000"
        assertEquals(listOf(good), UsageHistory.decode(raw, current))
    }
    @Test fun encodingRoundTripsAndPrunes() {
        val rows = listOf(row(1), row(3), row(6))
        assertEquals(rows, UsageHistory.decode(UsageHistory.encode(rows), current))
        assertEquals(rows, UsageHistory.prune(rows + row(7), current))
    }
    @Test fun rolloverDeduplicatesAndUpdatesExistingDay() {
        val finished = DailyQuota(current.minusDays(1), 15, 120_000L)
        val rows = UsageHistory.rollover(listOf(row(1)), finished, current)
        assertEquals(1, rows.size)
        assertEquals(120_000L, rows.first().usedMs)
    }
    @Test fun backwardDayDoesNotArchiveFutureQuota() {
        val finished = DailyQuota(current, 120, 60_000L)
        assertTrue(UsageHistory.rollover(emptyList(), finished, current.minusDays(1)).isEmpty())
    }
    @Test fun changedBudgetMayBeBelowConsumedTime() {
        val usage = UsageDay.fromQuota(DailyQuota(current, 1, 120_000L))
        assertEquals(120_000L, usage.usedMs)
        assertEquals(60_000L, usage.budgetMs)
    }
}
