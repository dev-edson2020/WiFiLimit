package br.com.edson.wifilimit.domain

import java.time.LocalDate

/**
 * Pure daily quota reducer. Android observations and durable storage will be
 * connected as a separate integration step. No network interception here.
 */
enum class Connection { WIFI, CELLULAR, NONE, UNKNOWN }

data class UsageSample(
    val date: LocalDate,
    val elapsedRealtimeMs: Long,
    val connection: Connection,
    val screenInteractive: Boolean,
    val unlocked: Boolean,
    val enabled: Boolean,
) {
    val eligible: Boolean
        get() = enabled && connection == Connection.WIFI && screenInteractive && unlocked
}

data class DailyQuota(
    val day: LocalDate,
    val limitMinutes: Int = 120,
    val usedMs: Long = 0,
    val extraMinutes: Int = 0,
) {
    init {
        require(limitMinutes in 1..1440)
        require(usedMs >= 0)
        require(extraMinutes in 0..1440)
    }
    val budgetMs: Long get() = (limitMinutes.toLong() + extraMinutes).coerceAtMost(1440) * 60_000
    val remainingMs: Long get() = (budgetMs - usedMs).coerceAtLeast(0)
    val exhausted: Boolean get() = remainingMs == 0L
}

data class QuotaState(
    val quota: DailyQuota,
    val previous: UsageSample? = null,
)

object QuotaEngine {
    private const val MAX_SAMPLE_GAP_MS = 5_000L

    /** A verified calendar can correct a stored future date, but the correction
     * is not a new daily allowance. Preserve consumption and discard the bonus. */
    fun correctFutureDay(state: QuotaState, trustedDay: LocalDate): QuotaState =
        if (state.quota.day.isAfter(trustedDay)) QuotaState(state.quota.copy(day = trustedDay, extraMinutes = 0))
        else state

    /** Only count an interval confirmed active at both ends on the same date.
     * A gap from process death, reboot or clock discontinuity is never guessed.
     * Advancing to a new date resets use and bonuses; going backwards does not
     * grant a new quota. Production integration must validate date integrity.
     */
    fun observe(state: QuotaState, current: UsageSample): QuotaState {
        val q = state.quota
        val prev = state.previous
        if (current.date.isAfter(q.day)) {
            return QuotaState(q.copy(day = current.date, usedMs = 0, extraMinutes = 0), current)
        }
        val delta = if (prev != null) current.elapsedRealtimeMs - prev.elapsedRealtimeMs else 0
        val charge = if (
            prev != null && prev.eligible && current.eligible &&
            prev.date == current.date && delta in 1..MAX_SAMPLE_GAP_MS &&
            !q.exhausted
        ) minOf(delta, q.remainingMs) else 0
        return QuotaState(q.copy(usedMs = q.usedMs + charge), current)
    }

    fun setLimit(state: QuotaState, minutes: Int): QuotaState =
        state.copy(quota = state.quota.copy(limitMinutes = minutes))

    /** Explicit developer test reset; caller must gate access to debug builds. */
    fun resetForTest(state: QuotaState, limitMinutes: Int = state.quota.limitMinutes): QuotaState =
        QuotaState(state.quota.copy(limitMinutes = limitMinutes, usedMs = 0L, extraMinutes = 0))

    fun addExtra(state: QuotaState, minutes: Int): QuotaState {
        require(minutes in 1..1440)
        return state.copy(quota = state.quota.copy(
            extraMinutes = (state.quota.extraMinutes + minutes).coerceAtMost(1440)
        ))
    }

    fun clearExtra(state: QuotaState): QuotaState =
        state.copy(quota = state.quota.copy(extraMinutes = 0))

    /** Future enforcement adapter must additionally prove VPN readiness and
     * reliably release the tunnel on disable or loss of Wi-Fi. */
    fun shouldBlock(state: QuotaState): Boolean =
        state.quota.exhausted && state.previous?.let {
            it.enabled && it.connection == Connection.WIFI
        } == true
}
