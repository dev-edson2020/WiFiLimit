package br.com.edson.wifilimit.family

import android.os.SystemClock
import br.com.edson.wifilimit.BuildConfig
import br.com.edson.wifilimit.domain.BlockPolicy
import br.com.edson.wifilimit.monitor.MonitorState
import br.com.edson.wifilimit.monitor.QuotaRuntime
import java.util.UUID

/** Pure snapshot classifier, used after service reconciliation, not before it. */
object RemoteReading {
    fun from(policy: DevicePolicy, state: MonitorState): AppliedReading? {
        if (!state.running || !state.protectionArmed || state.blockError != null ||
            state.quota.limitMinutes != policy.limitMinutes || state.quota.extraMinutes != (policy.bonus?.deviceMinutes() ?: 0) ||
            state.schedule != policy.schedule || state.manualPaused != policy.manualPause) return null
        val expectedBlock = BlockPolicy.shouldEnforce(state.protectionArmed, state.running,
            state.restriction != null, state.network.connection, state.network.validated, state.network.vpn) &&
            state.network.activeNetwork != null
        if (state.blocking != expectedBlock) return null
        val status = when {
            state.blocking -> DeviceStatus.BLOCKED
            state.counting -> DeviceStatus.COUNTING
            else -> DeviceStatus.PAUSED
        }
        return AppliedReading(policy, (state.quota.usedMs / 1000L).coerceIn(0L, 86400L).toInt(), status, state.quota.extraMinutes)
    }
}

/** Volatile, explicit staging authorization. No remote session in the local
 * variant; no persisted bearer token; a stopped/replaced session cannot apply
 * a delayed result. The service owns the polling lifetime. */
object RemoteMonitorSession {
    class Session internal constructor(val linkId: UUID, internal val elapsedNow: () -> Long) {
        internal var policy: DevicePolicy? = null
        internal var reading: AppliedReading? = null
        internal var revoked = false
        internal var lease = RemotePolicyLease()
        internal lateinit var coordinator: DeviceSyncCoordinator
    }
    private var current: Session? = null

    @Synchronized fun begin(client: FamilyClient, store: CheckpointPersistence, linkId: UUID,
                            elapsedNow: () -> Long = SystemClock::elapsedRealtime): Session {
        check(BuildConfig.FAMILY_REMOTE_ENABLED && current == null)
        val session = Session(linkId, elapsedNow)
        QuotaRuntime.beginFamilyCalendar()
        val control = object : DeviceControl {
            private var verifiedClock = false
            override fun authenticatedClock(serverTime: java.time.Instant?) = synchronized(this@RemoteMonitorSession) {
                if (current === session && !session.revoked) QuotaRuntime.acceptFamilyCalendar(serverTime, SystemClock.elapsedRealtime())
            }
            override fun clockVerified(valid: Boolean) = synchronized(this@RemoteMonitorSession) {
                if (current === session && !session.revoked) {
                    if (!valid && session.policy?.bonus != null) {
                        QuotaRuntime.clearExtra()
                        session.reading = null
                    }
                    verifiedClock = valid
                }
            }
            override fun request(policy: DevicePolicy): Boolean = synchronized(this@RemoteMonitorSession) {
                if (current !== session || session.revoked) return@synchronized false
                if (session.policy == policy && policy.bonus == null) return@synchronized true
                if (!QuotaRuntime.applyStagingPolicy(policy, verifiedClock)) return@synchronized false
                session.policy = policy
                session.reading = null
                true
            }
            override fun verifiedPolicy(policy: DevicePolicy) = synchronized(this@RemoteMonitorSession) {
                if (current === session && !session.revoked && session.policy == policy) {
                    val now = session.elapsedNow()
                    if (!session.lease.validAt(now)) session.reading = null
                    session.lease = session.lease.renewed(now)
                }
            }
            override fun confirmed() = synchronized(this@RemoteMonitorSession) {
                if (current === session && !session.revoked &&
                    session.lease.validAt(session.elapsedNow())) session.reading else null
            }
            override fun releaseAfterRevocation() = synchronized(this@RemoteMonitorSession) {
                if (current === session) {
                    // Disable enforcement immediately. Do not touch quota storage
                    // on the revocation path before the service closes the tunnel.
                    session.revoked = true
                    session.lease = RemotePolicyLease()
                    session.reading = null
                }
            }
        }
        val scopedStore = object : CheckpointPersistence {
            override fun read(): DeviceCheckpoint? = synchronized(this@RemoteMonitorSession) {
                check(current === session)
                store.read()
            }
            override fun save(expected: DeviceCheckpoint?, next: DeviceCheckpoint): Boolean =
                synchronized(this@RemoteMonitorSession) {
                    current === session && !session.revoked && store.save(expected, next)
                }
            override fun clear(expected: DeviceCheckpoint): Boolean =
                synchronized(this@RemoteMonitorSession) {
                    current === session && store.clear(expected)
                }
        }
        session.coordinator = DeviceSyncCoordinator(client, scopedStore, control, linkId)
        current = session
        return session
    }
    @Synchronized fun get() = current
    @Synchronized fun isCurrent(session: Session) = current === session
    @Synchronized fun mayEnforce() = current?.let {
        !it.revoked && it.policy != null && it.lease.validAt(it.elapsedNow())
    } == true
    @Synchronized fun leaseExpired() = current?.let {
        !it.revoked && it.policy != null && !it.lease.validAt(it.elapsedNow())
    } == true
    @Synchronized fun observe(state: MonitorState) {
        val session = current ?: return
        session.reading = if (session.revoked || !session.lease.validAt(session.elapsedNow())) null
            else session.policy?.let { RemoteReading.from(it, state) }
    }
    fun poll(session: Session): SyncOutcome {
        if (!isCurrent(session)) return SyncOutcome.RETRY
        return session.coordinator.poll()
    }
    @Synchronized fun end() {
        val hadBonus = current?.policy?.bonus != null
        current = null
        QuotaRuntime.endFamilyCalendar()
        // Invalidate the session before touching disk, even if that write fails.
        if (hadBonus) runCatching { QuotaRuntime.clearExtra() }
    }
}
