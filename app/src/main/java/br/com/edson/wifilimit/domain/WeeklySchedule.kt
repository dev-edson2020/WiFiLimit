package br.com.edson.wifilimit.domain

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.util.Locale

/** Starts on the selected day; a cross-midnight interval uses the previous
 * day's selection until its exclusive end. Local device time is used. */
data class WeeklySchedule(
    val enabled: Boolean = false,
    val daysMask: Int = 0x7f,
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60,
) {
    init {
        require(daysMask in 0..0x7f)
        require(startMinute in 0..1439 && endMinute in 0..1439)
        require(!enabled || (daysMask != 0 && startMinute != endMinute))
    }

    fun selected(day: DayOfWeek): Boolean = daysMask and (1 shl (day.value - 1)) != 0

    fun blocks(now: LocalDateTime): Boolean {
        if (!enabled) return false
        val minute = now.hour * 60 + now.minute
        return if (startMinute < endMinute) {
            selected(now.dayOfWeek) && minute >= startMinute && minute < endMinute
        } else {
            (selected(now.dayOfWeek) && minute >= startMinute) ||
                (selected(now.minusDays(1).dayOfWeek) && minute < endMinute)
        }
    }

    companion object {
        /** Accept HH:mm or HHmm; never clamp invalid time. */
        fun parseTime(value: String): Int? {
            val v = value.trim()
            val match = Regex("([0-9]{2}):?([0-9]{2})").matchEntire(v) ?: return null
            val hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toInt()
            return if (hour in 0..23 && minute in 0..59) hour * 60 + minute else null
        }

        fun formatTime(minute: Int): String {
            require(minute in 0..1439)
            return String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60)
        }
    }
}

enum class RestrictionReason { MANUAL, SCHEDULE, QUOTA }

object RestrictionPolicy {
    fun measurementEnabled(running: Boolean, blocking: Boolean): Boolean = running && !blocking

    fun reason(manualPause: Boolean, scheduleActive: Boolean, quotaExhausted: Boolean): RestrictionReason? =
        when {
            manualPause -> RestrictionReason.MANUAL
            scheduleActive -> RestrictionReason.SCHEDULE
            quotaExhausted -> RestrictionReason.QUOTA
            else -> null
        }
}
