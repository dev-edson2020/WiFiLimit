package br.com.edson.wifilimit.family

import java.util.UUID

/** Only a verified local monitor can produce Applied; mere receipt is insufficient. */
data class AppliedReading(val policy: DevicePolicy, val usedSeconds: Int, val status: DeviceStatus, val extra: Int = 0) {
    init { require(usedSeconds in 0..86400) }
}
interface CheckpointPersistence {
    fun read(): DeviceCheckpoint?
    fun save(expected: DeviceCheckpoint?, next: DeviceCheckpoint): Boolean
    fun clear(expected: DeviceCheckpoint): Boolean
}
interface DeviceControl {
    /** Apply locally, but do not claim the tunnel has changed yet. */
    fun request(policy: DevicePolicy): Boolean
    fun confirmed(): AppliedReading?
    fun clockVerified(valid: Boolean) {}
    fun authenticatedClock(serverTime: java.time.Instant?) {}
    /** Only after authenticated link identity, revision and checkpoint validation. */
    fun verifiedPolicy(policy: DevicePolicy) {}
    fun releaseAfterRevocation()
}
enum class SyncOutcome { REPORTED, WAITING_MONITOR, WAITING_POLICY, OFFLINE, RETRY, REVOKED }

/** One serial poll for an explicitly selected, already approved link.
 * Transport error retains the prior policy within the runtime lease. An authenticated missing link
 * is the only remote revocation signal; never turn a timeout into revocation.
 */
class DeviceSyncCoordinator(
    private val client: FamilyClient,
    private val store: CheckpointPersistence,
    private val control: DeviceControl,
    private val linkId: UUID,
) {
    fun poll(): SyncOutcome {
        val links = try { client.links() } catch (_: FamilyApiException) { return SyncOutcome.OFFLINE }
        if (links.any { it.role != FamilyRole.DEVICE }) return SyncOutcome.RETRY
        val link = links.singleOrNull { it.id == linkId }
        if (link == null) {
            // Release even if persistence fails. No more rules can apply from this session.
            control.releaseAfterRevocation()
            runCatching { store.read()?.takeIf { it.linkId == linkId }?.let(store::clear) }
            return SyncOutcome.REVOKED
        }
        val checkpoint = store.read()
        if (checkpoint != null && checkpoint.linkId != linkId) return SyncOutcome.RETRY
        var current = checkpoint ?: DeviceCheckpoint(linkId).also {
            if (!store.save(null, it)) return SyncOutcome.RETRY
        }
        val next = try { current.receive(link) } catch (_: IllegalArgumentException) { return SyncOutcome.RETRY }
        // Do not confirm a cached revision against a rollback/unconfigured server.
        if (next.cachedPolicy != link.policy) return SyncOutcome.RETRY
        if (next != current) {
            if (!store.save(current, next)) return SyncOutcome.RETRY
            current = next
        }
        val policy = current.cachedPolicy ?: return SyncOutcome.WAITING_POLICY
        control.authenticatedClock(link.serverTime)
        val clockOk = link.serverTime?.let {
            java.time.Duration.between(it, java.time.Instant.now()).abs().seconds <= 30
        } == true
        control.clockVerified(clockOk)
        control.verifiedPolicy(policy)
        val applied = control.confirmed()
        if (applied?.policy != policy) {
            if (control.request(policy)) control.verifiedPolicy(policy)
            return SyncOutcome.WAITING_MONITOR
        }
        val confirmed = current.confirmApplied(policy)
        val reserved = try { confirmed.reserveReportSequence() } catch (_: IllegalArgumentException) { return SyncOutcome.RETRY }
        if (!store.save(current, reserved)) return SyncOutcome.RETRY
        return try {
            client.reportStatus(linkId, policy.revision, reserved.reportSequence, applied.usedSeconds, applied.status, if (link.bonusCapable) applied.extra else null)
            SyncOutcome.REPORTED
        } catch (_: FamilyApiException) { SyncOutcome.RETRY }
    }
}
