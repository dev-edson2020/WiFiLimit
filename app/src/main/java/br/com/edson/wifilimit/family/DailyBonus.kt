package br.com.edson.wifilimit.family

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Immutable for the lifetime of a revision, including after expiry. */
data class DailyBonus(val minutes: Int, val day: LocalDate, val zone: ZoneId, val until: Instant) {
    init {
        require(minutes in 15..1440 && minutes % 15 == 0)
        require(until == day.plusDays(1).atStartOfDay(zone).toInstant())
    }
    fun active(now: Instant) = now.isBefore(until) && now.atZone(zone).toLocalDate() == day
    fun deviceMinutes(now: Instant = Instant.now(), local: ZoneId = ZoneId.systemDefault()) =
        if (local == zone && active(now)) minutes else 0
}
