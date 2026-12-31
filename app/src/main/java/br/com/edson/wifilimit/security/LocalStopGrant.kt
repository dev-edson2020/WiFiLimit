package br.com.edson.wifilimit.security

import java.util.UUID

/** One-use, short-lived in-process authorization. Never persists PIN or token.
 * The caller must have just verified the local responsible adult's PIN.
 */
internal class LocalStopGrant(private val clock: () -> Long) {
    private data class Grant(val token: String, val recordId: String, val issuedAt: Long)
    private var pending: Grant? = null

    @Synchronized fun issue(verified: PinResult.Success): String {
        return UUID.randomUUID().toString().also {
            pending = Grant(it, verified.recordId, clock())
        }
    }

    @Synchronized fun consume(token: String?, recordStillCurrent: (String) -> Boolean): Boolean {
        val grant = pending ?: return false
        if (token == null || token != grant.token) return false
        pending = null
        val now = clock()
        return now >= grant.issuedAt && now - grant.issuedAt < 15_000 && recordStillCurrent(grant.recordId)
    }
}

internal object StagingStopAuthorization {
    private val grants = LocalStopGrant(android.os.SystemClock::elapsedRealtime)
    fun issue(verified: PinResult.Success) = grants.issue(verified)
    fun consume(token: String?, recordStillCurrent: (String) -> Boolean) = grants.consume(token, recordStillCurrent)
}
