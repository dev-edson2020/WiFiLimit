package br.com.edson.wifilimit.family

import br.com.edson.wifilimit.domain.*
import br.com.edson.wifilimit.monitor.MonitorState
import br.com.edson.wifilimit.monitor.NetworkSnapshot
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import java.time.Instant

class DeviceSyncCoordinatorTest {
    private val id = UUID.randomUUID()
    private val p = DevicePolicy(1, 120, WeeklySchedule(), true)
    private class Memory : CheckpointPersistence {
        var stored: DeviceCheckpoint? = null
        var fail = false
        override fun read() = stored
        override fun save(expected: DeviceCheckpoint?, next: DeviceCheckpoint): Boolean {
            if (fail || expected != stored) return false
            stored = next
            return true
        }
        override fun clear(expected: DeviceCheckpoint): Boolean {
            if (fail || expected != stored) return false
            stored = null
            return true
        }
    }
    private class Controller : DeviceControl {
        var requested: DevicePolicy? = null
        var actual: AppliedReading? = null
        var releases = 0
        var requestsSucceed = true
        val verified = mutableListOf<DevicePolicy>()
        val clocks = mutableListOf<Instant?>()
        override fun request(policy: DevicePolicy): Boolean { requested = policy; return requestsSucceed }
        override fun verifiedPolicy(policy: DevicePolicy) { verified.add(policy) }
        override fun authenticatedClock(serverTime: Instant?) { clocks.add(serverTime) }
        override fun confirmed() = actual
        override fun releaseAfterRevocation() { releases++ }
    }
    private inner class Harness {
        var policy = p
        var revoked = false
        var noPolicy = false
        var offline = false
        var linkError: Int? = null
        var loseReport = false
        var role = "device"
        var serverTime: Instant? = null
        val reports = mutableListOf<JSONObject>()
        val store = Memory()
        val control = Controller()
        val client = FamilyClient(FamilyTransport { path, _, body ->
            when (path) {
                "/v1/links" -> {
                    if (offline) throw java.io.IOException()
                    linkError?.let { return@FamilyTransport FamilyResponse(it, """{"error":"authentication_required"}""") }
                    val fields = if (noPolicy) "\"revision\":null" else """
                        "revision":"${policy.revision}","limit_minutes":${policy.limitMinutes},"schedule_enabled":false,
                        "day_mask":127,"start_minute":1320,"end_minute":420,"manual_pause":${policy.manualPause}
                    """.trimIndent()
                    val timestamp = serverTime?.let { ",\"server_time\":\"$it\"" } ?: ""
                    val link = """{"link_id":"$id","role":"$role","child_id":null,$fields,"applied_revision":null$timestamp}"""
                    FamilyResponse(200, """{"links":[${if (revoked) "" else link}]}""")
                }
                "/v1/report" -> {
                    reports.add(JSONObject(body!!))
                    if (loseReport) throw java.io.IOException()
                    FamilyResponse(200, """{"accepted":true}""")
                }
                else -> error("Unexpected path")
            }
        }) { "local-fake-token" }
        val sync = DeviceSyncCoordinator(client, store, control, id)
    }
    @Test fun policyReceiptIsNotReport() {
        val h = Harness()
        assertEquals(SyncOutcome.WAITING_MONITOR, h.sync.poll())
        assertEquals(p, h.control.requested)
        assertEquals(0L, h.store.stored!!.appliedRevision)
        assertTrue(h.reports.isEmpty())
    }
    @Test fun exactLocalConfirmationIsReportedWithMonotonicSequence() {
        val h = Harness()
        h.sync.poll()
        h.control.actual = AppliedReading(p, 45, DeviceStatus.BLOCKED)
        assertEquals(SyncOutcome.REPORTED, h.sync.poll())
        assertEquals("blocked", h.reports.single().getString("status"))
        assertEquals("1", h.reports.single().getString("appliedRevision"))
        assertEquals("1", h.reports.single().getString("reportSeq"))
        assertEquals(1L, h.store.stored!!.appliedRevision)
    }
    @Test fun pendingNewRevisionCannotReportOldState() {
        val h = Harness(); h.sync.poll()
        h.control.actual = AppliedReading(p, 45, DeviceStatus.BLOCKED)
        h.policy = p.copy(revision = 2, manualPause = false)
        assertEquals(SyncOutcome.WAITING_MONITOR, h.sync.poll())
        assertEquals(h.policy, h.control.requested)
        assertTrue(h.reports.isEmpty())
    }
    @Test fun networkFailureDoesNotRevokeOrErase() {
        val h = Harness(); h.sync.poll()
        h.offline = true
        assertEquals(SyncOutcome.OFFLINE, h.sync.poll())
        assertEquals(p, h.store.stored!!.cachedPolicy)
        assertEquals(0, h.control.releases)
    }
    @Test fun unauthorizedOrUnavailableDoesNotMasqueradeAsRevocation() {
        val h = Harness(); h.sync.poll()
        for (code in listOf(401, 403, 503)) {
            h.linkError = code
            assertEquals(SyncOutcome.OFFLINE, h.sync.poll())
            assertEquals(p, h.store.stored!!.cachedPolicy)
            assertEquals(0, h.control.releases)
        }
        h.linkError = null
        h.revoked = true
        assertEquals(SyncOutcome.REVOKED, h.sync.poll())
        assertEquals(1, h.control.releases)
    }
    @Test fun authenticatedMissingLinkReleasesEvenIfDiskFailure() {
        val h = Harness(); h.sync.poll()
        h.revoked = true; h.store.fail = true
        assertEquals(SyncOutcome.REVOKED, h.sync.poll())
        assertEquals(1, h.control.releases)
        assertTrue(h.reports.isEmpty())
    }
    @Test fun noAuthenticatedPolicyProofOnTransportFailureOrRollback() {
        val h = Harness()
        h.policy = p.copy(revision = 2)
        h.sync.poll()
        val proofs = h.control.verified.size
        assertTrue(proofs > 0)
        h.offline = true
        assertEquals(SyncOutcome.OFFLINE, h.sync.poll())
        h.offline = false; h.policy = p
        assertEquals(SyncOutcome.RETRY, h.sync.poll())
        h.role = "parent"
        assertEquals(SyncOutcome.RETRY, h.sync.poll())
        assertEquals(proofs, h.control.verified.size)
    }
    @Test fun authenticatedCalendarOnlyFollowsValidLinkedPolicy() {
        val h = Harness()
        val instant = Instant.parse("2027-01-02T02:59:59Z")
        h.serverTime = instant
        h.policy = p.copy(revision = 2)
        assertEquals(SyncOutcome.WAITING_MONITOR, h.sync.poll())
        assertEquals(listOf(instant), h.control.clocks)
        h.offline = true
        assertEquals(SyncOutcome.OFFLINE, h.sync.poll())
        h.offline = false; h.policy = p
        assertEquals(SyncOutcome.RETRY, h.sync.poll())
        h.role = "parent"
        assertEquals(SyncOutcome.RETRY, h.sync.poll())
        assertEquals(listOf(instant), h.control.clocks)
    }
    @Test fun successfulRevocationClearsCheckpoint() {
        val h = Harness(); h.sync.poll(); h.revoked = true
        assertEquals(SyncOutcome.REVOKED, h.sync.poll())
        assertNull(h.store.stored)
    }
    @Test fun lostReportResponseNeverReusesSequence() {
        val h = Harness(); h.sync.poll()
        h.control.actual = AppliedReading(p, 5, DeviceStatus.BLOCKED)
        h.loseReport = true
        assertEquals(SyncOutcome.RETRY, h.sync.poll())
        h.loseReport = false
        assertEquals(SyncOutcome.REPORTED, h.sync.poll())
        assertEquals(listOf("1","2"), h.reports.map { it.getString("reportSeq") })
    }
    @Test fun persistenceFailurePreventsReportAndApply() {
        val h = Harness(); h.store.fail = true
        assertEquals(SyncOutcome.RETRY, h.sync.poll())
        assertNull(h.control.requested)
        h.store.fail = false; h.sync.poll()
        h.control.actual = AppliedReading(p, 5, DeviceStatus.BLOCKED)
        h.store.fail = true
        assertEquals(SyncOutcome.RETRY, h.sync.poll())
        assertTrue(h.reports.isEmpty())
    }
    @Test fun serverRollbackOrConflictingRevisionRejected() {
        val h = Harness(); h.policy = p.copy(revision = 2); h.sync.poll()
        h.policy = p
        assertEquals(SyncOutcome.RETRY, h.sync.poll())
        h.policy = p.copy(revision = 2, limitMinutes = 80)
        assertEquals(SyncOutcome.RETRY, h.sync.poll())
        assertTrue(h.reports.isEmpty())
    }
    @Test fun wrongRoleDoesNotReleaseOrApply() {
        val h = Harness(); h.role = "parent"
        assertEquals(SyncOutcome.RETRY, h.sync.poll())
        assertNull(h.control.requested)
        assertEquals(0,h.control.releases)
    }
    @Test fun emptyPolicyDoesNotActivate() {
        val h = Harness(); h.noPolicy = true
        assertEquals(SyncOutcome.WAITING_POLICY, h.sync.poll())
        assertNull(h.control.requested)
    }
    @Test fun classifierDoesNotClaimAppliedForStoppedOrMismatchedRule() {
        val state = MonitorState(running = true, protectionArmed = true,
            manualPaused = true, quota = DailyQuota(java.time.LocalDate.now(), limitMinutes = 120),
            network = NetworkSnapshot(connection = Connection.CELLULAR, validated = true))
        assertEquals(DeviceStatus.PAUSED, RemoteReading.from(p,state)!!.status)
        assertNull(RemoteReading.from(p,state.copy(running = false)))
        assertNull(RemoteReading.from(p,state.copy(manualPaused = false)))
        assertNull(RemoteReading.from(p,state.copy(blocking = true)))
        assertNull(RemoteReading.from(p,state.copy(blockError = "VPN revogada")))
        assertNull(RemoteReading.from(p,state.copy(quota=state.quota.copy(extraMinutes=10))))
    }
}
