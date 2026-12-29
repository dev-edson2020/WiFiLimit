package br.com.edson.wifilimit.domain.family

import br.com.edson.wifilimit.domain.WeeklySchedule
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.UUID

/**
 * Pure reference contract for a FUTURE authenticated server.
 * Not called by the Android UI, not an active pairing service. The server must
 * derive actor IDs from authenticated sessions and commit transitions atomically.
 */
class PairingSecret private constructor(private val encoded: String) {
    fun revealForQr(): String = encoded
    override fun toString(): String = "[CONVITE PROTEGIDO]"
    companion object {
        fun generate(): PairingSecret {
            val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
            return try { PairingSecret(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)) }
            finally { bytes.fill(0) }
        }
        fun acceptable(value: String): Boolean = value.length == 32 &&
            value.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }
    }
}

enum class InviteStage { OPEN, CLAIMED, APPROVED, REVOKED }

@ConsistentCopyVisibility
data class FamilyInvite internal constructor(
    val id: UUID,
    val parentUid: UUID,
    internal val tokenDigest: String,
    val issuedAt: Instant,
    val expiresAt: Instant,
    val stage: InviteStage = InviteStage.OPEN,
    val deviceUid: UUID? = null,
) {
    override fun toString(): String = "FamilyInvite(id=$id, stage=$stage)"
}

data class IssuedInvite(val record: FamilyInvite, val secret: PairingSecret)

data class FamilyLink(
    val id: UUID,
    val parentUid: UUID,
    val deviceUid: UUID,
    val active: Boolean = true,
) {
    init { require(parentUid != deviceUid) }
}

object FamilyPairingContract {
    private const val VALID_SECONDS = 300L
    private fun digest(token: String): String = Base64.getEncoder().encodeToString(
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.US_ASCII)))

    fun issue(authenticatedParent: UUID, serverNow: Instant): IssuedInvite {
        val token = PairingSecret.generate()
        return IssuedInvite(FamilyInvite(UUID.randomUUID(), authenticatedParent,
            digest(token.revealForQr()), serverNow, serverNow.plusSeconds(VALID_SECONDS)), token)
    }
    private fun alive(invite: FamilyInvite, serverNow: Instant): Boolean =
        !serverNow.isBefore(invite.issuedAt) && serverNow.isBefore(invite.expiresAt)

    /** Explicit consent on the device, then separate confirmation on parent's phone. */
    fun claim(invite: FamilyInvite, authenticatedDevice: UUID, rawSecret: String,
              deviceConsented: Boolean, serverNow: Instant): FamilyInvite? {
        if (!deviceConsented || invite.stage != InviteStage.OPEN || !alive(invite, serverNow) ||
            authenticatedDevice == invite.parentUid || !PairingSecret.acceptable(rawSecret)) return null
        val valid = MessageDigest.isEqual(invite.tokenDigest.toByteArray(Charsets.US_ASCII),
            digest(rawSecret).toByteArray(Charsets.US_ASCII))
        return if (valid) invite.copy(stage = InviteStage.CLAIMED, deviceUid = authenticatedDevice) else null
    }

    fun approve(invite: FamilyInvite, authenticatedParent: UUID, serverNow: Instant): Pair<FamilyInvite, FamilyLink>? {
        val device = invite.deviceUid ?: return null
        if (invite.stage != InviteStage.CLAIMED || !alive(invite, serverNow) ||
            authenticatedParent != invite.parentUid) return null
        val link = FamilyLink(invite.id, invite.parentUid, device)
        return invite.copy(stage = InviteStage.APPROVED) to link
    }

    fun revoke(invite: FamilyInvite, authenticatedActor: UUID): FamilyInvite? {
        if (authenticatedActor != invite.parentUid && authenticatedActor != invite.deviceUid) return null
        return invite.copy(stage = InviteStage.REVOKED)
    }

    fun revokeLink(link: FamilyLink, authenticatedActor: UUID): FamilyLink? =
        if (authenticatedActor == link.parentUid || authenticatedActor == link.deviceUid) link.copy(active = false) else null
}

/** Future server policy revisions: only approved parent -> linked device, monotonic.
 * Does not silently turn on VPN or bypass local emergency stop.
 */
data class FamilyRuleRevision(
    val linkId: UUID,
    val deviceUid: UUID,
    val revision: Long,
    val dailyMinutes: Int,
    val schedule: WeeklySchedule,
    val manualPause: Boolean,
) {
    init { require(revision > 0L && dailyMinutes in 1..1440) }
}
object FamilyRuleContract {
    fun mayAccept(link: FamilyLink, authenticatedPublisher: UUID, authenticatedReceiver: UUID,
                  rule: FamilyRuleRevision, lastAppliedRevision: Long): Boolean =
        link.active && authenticatedPublisher == link.parentUid && authenticatedReceiver == link.deviceUid &&
            rule.linkId == link.id && rule.deviceUid == link.deviceUid && rule.revision > lastAppliedRevision &&
            lastAppliedRevision >= 0L
}
