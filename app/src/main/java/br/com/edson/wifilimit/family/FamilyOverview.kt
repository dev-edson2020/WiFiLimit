package br.com.edson.wifilimit.family

import br.com.edson.wifilimit.domain.WeeklySchedule
import java.time.Duration
import java.time.Instant
import java.util.UUID

enum class ConfirmationKind { NOT_CONFIGURED, WAITING, OFFLINE_OR_STALE, CONFIRMED }
data class Confirmation(val kind: ConfirmationKind, val status: DeviceStatus? = null) {
    init { require((kind == ConfirmationKind.CONFIRMED) == (status != null)) }
}
data class DeviceOverview(val device: LinkedDevice, val confirmation: Confirmation)
data class ChildOverview(val profile: ChildProfile, val devices: List<DeviceOverview>) {
    val confirmedBlocked: Int get() = devices.count { it.confirmation == Confirmation(ConfirmationKind.CONFIRMED, DeviceStatus.BLOCKED) }
    val confirmedDevices: Int get() = devices.count { it.confirmation.kind == ConfirmationKind.CONFIRMED }
    val pendingOrUnknown: Int get() = devices.size - confirmedDevices
}
data class ParentOverview(val children: List<ChildOverview>, val unassigned: List<DeviceOverview>)

/** A server readback is distinct from a fresh report on the supervised phone. */
internal class ParentPolicyChange(
    private val selected: LinkedDevice,
    minutes: Int,
    pause: Boolean,
    schedule: WeeklySchedule = selected.policy?.schedule ?: WeeklySchedule(),
) {
    private val before = selected.policy
    private val expected = DevicePolicy((before?.revision ?: 0L) + 1L, minutes, schedule, pause, before?.bonus)

    private fun matches(links: List<LinkedDevice>, policy: DevicePolicy?): Boolean {
        if (selected.role != FamilyRole.PARENT || links.any { it.role != FamilyRole.PARENT }) return false
        val same = links.singleOrNull { it.id == selected.id } ?: return false
        return same.childId == selected.childId && same.policy == policy
    }

    fun publish(client: FamilyClient, current: List<LinkedDevice>) {
        require(matches(current, before))
        val revision = client.publishPolicy(selected.id, before?.revision ?: 0L,
            expected.limitMinutes, expected.schedule, expected.manualPause)
        check(revision == expected.revision)
    }

    fun confirmedByServer(links: List<LinkedDevice>) = matches(links, expected)
}

object FamilyOverview {
    /** Never display an optimistic green/blocked indicator for a sent command. */
    fun confirmation(device: LinkedDevice, now: Instant): Confirmation {
        val policy = device.policy ?: return Confirmation(ConfirmationKind.NOT_CONFIGURED)
        val report = device.report
        if (report == null || report.revision != policy.revision) return Confirmation(ConfirmationKind.WAITING)
        val age = Duration.between(report.reportedAt, now)
        if (age.isNegative || age > Duration.ofMinutes(2)) return Confirmation(ConfirmationKind.OFFLINE_OR_STALE)
        return Confirmation(ConfirmationKind.CONFIRMED, report.status)
    }

    fun parent(children: List<ChildProfile>, links: List<LinkedDevice>, now: Instant): ParentOverview {
        require(children.size <= 50 && links.size <= 50 && links.all { it.role == FamilyRole.PARENT })
        require(children.map { it.id }.toSet().size == children.size && links.map { it.id }.toSet().size == links.size)
        val devices = links.map { DeviceOverview(it, confirmation(it, now)) }.groupBy { it.device.childId }
        val known = children.map { it.id }.toSet()
        return ParentOverview(
            children.map { ChildOverview(it, devices[it.id].orEmpty()) },
            devices.filterKeys { it !in known }.values.flatten(),
        )
    }
}

/** Single-device progress for a previously approved link. Not a runtime switch:
 * accepting a policy never starts the monitor, enables VPN, changes a local
 * PIN, or implies the service applied it. Only a confirmed controller does so. */
data class DeviceCheckpoint(
    val linkId: UUID,
    val cachedPolicy: DevicePolicy? = null,
    val appliedRevision: Long = 0L,
    val reportSequence: Long = 0L,
) {
    init {
        require(appliedRevision >= 0 && reportSequence >= 0)
        require(appliedRevision <= (cachedPolicy?.revision ?: 0L))
    }
    fun receive(link: LinkedDevice): DeviceCheckpoint {
        require(link.role == FamilyRole.DEVICE && link.id == linkId && link.childId == null)
        val incoming = link.policy ?: return this
        val cached = cachedPolicy
        if (cached != null && incoming.revision <= cached.revision) {
            // Contradictory content for a single revision is not a valid update.
            require(incoming.revision != cached.revision || incoming == cached)
            return this
        }
        return copy(cachedPolicy = incoming)
    }

    fun confirmApplied(actual: DevicePolicy): DeviceCheckpoint {
        require(cachedPolicy == actual)
        return copy(appliedRevision = actual.revision)
    }

    /** Reserve before attempting transmission. A lost response must never
     * make us reuse a sequence number after the process restarts. */
    fun reserveReportSequence(): DeviceCheckpoint {
        require(appliedRevision == cachedPolicy?.revision && appliedRevision > 0 && reportSequence < Long.MAX_VALUE)
        return copy(reportSequence = reportSequence + 1L)
    }
}

/** On successful authenticated list response, an absent link is revoked.
 * Timeouts/errors are NOT an empty successful list; caller must retain state.
 * Clearing remote cache does not silently change local protection settings. */
object DeviceLinkReconciliation {
    fun reconcile(checkpoint: DeviceCheckpoint, active: List<LinkedDevice>): DeviceCheckpoint? {
        require(active.all { it.role == FamilyRole.DEVICE })
        require(active.map { it.id }.toSet().size == active.size)
        return active.singleOrNull { it.id == checkpoint.linkId }?.let(checkpoint::receive)
    }
}
