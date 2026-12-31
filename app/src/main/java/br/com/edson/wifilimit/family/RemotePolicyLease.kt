package br.com.edson.wifilimit.family

/** Volatile authorization for a verified, locally applied family rule.
 * Always use a monotonic elapsed-realtime clock, never local calendar time.
 * A process restart must obtain a fresh authenticated policy before blocking.
 */
internal data class RemotePolicyLease(private val verifiedAtMs: Long? = null) {
    fun renewed(nowMs: Long): RemotePolicyLease {
        require(nowMs >= 0)
        return RemotePolicyLease(nowMs)
    }

    fun validAt(nowMs: Long): Boolean {
        val verified = verifiedAtMs ?: return false
        return nowMs >= verified && nowMs - verified < MAX_OFFLINE_MS
    }

    companion object {
        const val MAX_OFFLINE_MS = 24L * 60 * 60 * 1000
    }
}
