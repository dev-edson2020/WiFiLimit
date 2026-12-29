package br.com.edson.wifilimit.domain

import java.time.LocalDate

/** Minimal local daily aggregate; no SSID, location, history of sites or app names. */
data class UsageDay(val day: LocalDate, val usedMs: Long, val budgetMs: Long) {
    init {
        require(usedMs in 0L..86_400_000L)
        require(budgetMs in 60_000L..86_400_000L)
    }
    companion object {
        fun fromQuota(quota: DailyQuota) =
            UsageDay(quota.day, quota.usedMs.coerceAtMost(86_400_000L), quota.budgetMs)
    }
}

data class HistoryDay(val date: LocalDate, val recorded: UsageDay?, val current: Boolean)

object UsageHistory {
    const val RETAIN_DAYS = 7

    /** Archive only an observed consumption record; missing days are not zero. */
    fun rollover(previous: List<UsageDay>, finished: DailyQuota, newDay: LocalDate): List<UsageDay> {
        if (!newDay.isAfter(finished.day)) return prune(previous, finished.day)
        val updated = previous.filterNot { it.day == finished.day } +
            if (finished.usedMs > 0) listOf(UsageDay.fromQuota(finished)) else emptyList()
        return prune(updated, newDay)
    }

    fun prune(records: List<UsageDay>, current: LocalDate): List<UsageDay> =
        records.filter { it.day.isBefore(current) && !it.day.isBefore(current.minusDays((RETAIN_DAYS - 1).toLong())) }
            .distinctBy { it.day }.sortedByDescending { it.day }

    fun timeline(records: List<UsageDay>, current: DailyQuota): List<HistoryDay> {
        val archive = prune(records, current.day).associateBy { it.day }
        return (0 until RETAIN_DAYS).map { age ->
            val date = current.day.minusDays(age.toLong())
            HistoryDay(date, if (age == 0) UsageDay.fromQuota(current) else archive[date], age == 0)
        }
    }

    /** Bounded, versioned internal serialization. Malformed rows are discarded. */
    fun encode(records: List<UsageDay>): String =
        records.take(RETAIN_DAYS - 1).joinToString("\n") { "${it.day}|${it.usedMs}|${it.budgetMs}" }

    fun decode(raw: String?, current: LocalDate): List<UsageDay> {
        if (raw.isNullOrBlank() || raw.length > 2048) return emptyList()
        return prune(raw.lineSequence().take(64).mapNotNull { row ->
            val fields = row.split('|')
            if (fields.size != 3) null else runCatching {
                UsageDay(LocalDate.parse(fields[0]), fields[1].toLong(), fields[2].toLong())
            }.getOrNull()
        }.toList(), current)
    }
}
