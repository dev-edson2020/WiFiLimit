package br.com.edson.wifilimit.domain.family

import br.com.edson.wifilimit.domain.WeeklySchedule
import java.time.Instant
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class FamilyPairingContractTest {
    private val parent = UUID.randomUUID()
    private val device = UUID.randomUUID()
    private val stranger = UUID.randomUUID()
    private val now = Instant.parse("2026-12-29T05:00:00Z")

    @Test fun validInviteRequiresBothExplicitConsents() {
        val issue = FamilyPairingContract.issue(parent, now)
        assertNull(FamilyPairingContract.approve(issue.record, parent, now))
        val claimed = FamilyPairingContract.claim(issue.record, device, issue.secret.revealForQr(), true, now)!!
        assertEquals(InviteStage.CLAIMED, claimed.stage)
        val (approved, link) = FamilyPairingContract.approve(claimed, parent, now.plusSeconds(1))!!
        assertEquals(InviteStage.APPROVED, approved.stage)
        assertEquals(parent, link.parentUid)
        assertEquals(device, link.deviceUid)
    }
    @Test fun noConsentNoPairing() {
        val issue = FamilyPairingContract.issue(parent, now)
        assertNull(FamilyPairingContract.claim(issue.record, device, issue.secret.revealForQr(), false, now))
    }
    @Test fun wrongSecretCannotClaim() {
        val issue = FamilyPairingContract.issue(parent, now)
        assertNull(FamilyPairingContract.claim(issue.record, device, "x".repeat(32), true, now))
    }
    @Test fun exactExpirationCannotClaimOrApprove() {
        val issue = FamilyPairingContract.issue(parent, now)
        val claimed = FamilyPairingContract.claim(issue.record, device, issue.secret.revealForQr(), true, now)!!
        assertNull(FamilyPairingContract.claim(issue.record, device, issue.secret.revealForQr(), true, now.plusSeconds(300)))
        assertNull(FamilyPairingContract.approve(claimed, parent, now.plusSeconds(300)))
    }
    @Test fun replayAndSelfLinkRejected() {
        val issue = FamilyPairingContract.issue(parent, now)
        assertNull(FamilyPairingContract.claim(issue.record, parent, issue.secret.revealForQr(), true, now))
        val claimed = FamilyPairingContract.claim(issue.record, device, issue.secret.revealForQr(), true, now)!!
        assertNull(FamilyPairingContract.claim(claimed, stranger, issue.secret.revealForQr(), true, now))
        val approved = FamilyPairingContract.approve(claimed, parent, now)!!.first
        assertNull(FamilyPairingContract.approve(approved, parent, now))
    }
    @Test fun anotherParentCannotApproveOrRevoke() {
        val issue = FamilyPairingContract.issue(parent, now)
        val claimed = FamilyPairingContract.claim(issue.record, device, issue.secret.revealForQr(), true, now)!!
        assertNull(FamilyPairingContract.approve(claimed, stranger, now))
        assertNull(FamilyPairingContract.revoke(claimed, stranger))
    }
    @Test fun deviceCanDeclineAndRevokedInviteCannotBeApproved() {
        val issue = FamilyPairingContract.issue(parent, now)
        val claimed = FamilyPairingContract.claim(issue.record, device, issue.secret.revealForQr(), true, now)!!
        val revoked = FamilyPairingContract.revoke(claimed, device)!!
        assertEquals(InviteStage.REVOKED, revoked.stage)
        assertNull(FamilyPairingContract.approve(revoked, parent, now))
    }
    @Test fun secretsNotExposedInToString() {
        val issue = FamilyPairingContract.issue(parent, now)
        val secret = issue.secret.revealForQr()
        assertEquals(32, secret.length)
        assertFalse(issue.toString().contains(secret))
        assertFalse(issue.record.toString().contains(issue.record.tokenDigest))
        assertNotEquals(secret, FamilyPairingContract.issue(parent, now).secret.revealForQr())
    }
    @Test fun revisionsRejectReplayWrongPublisherAndWrongDevice() {
        val link = FamilyLink(UUID.randomUUID(), parent, device)
        val rule = FamilyRuleRevision(link.id, device, 3, 120, WeeklySchedule(), false)
        assertTrue(FamilyRuleContract.mayAccept(link, parent, device, rule, 2))
        assertFalse(FamilyRuleContract.mayAccept(link, parent, device, rule, 3))
        assertFalse(FamilyRuleContract.mayAccept(link, stranger, device, rule, 2))
        assertFalse(FamilyRuleContract.mayAccept(link, parent, stranger, rule, 2))
        assertFalse(FamilyRuleContract.mayAccept(link, parent, device, rule.copy(linkId = UUID.randomUUID()), 2))
    }
    @Test fun revokedLinkStopsRevisions() {
        val link = FamilyLink(UUID.randomUUID(), parent, device)
        val rule = FamilyRuleRevision(link.id, device, 1, 120, WeeklySchedule(), false)
        assertNull(FamilyPairingContract.revokeLink(link, stranger))
        val revoked = FamilyPairingContract.revokeLink(link, device)!!
        assertFalse(FamilyRuleContract.mayAccept(revoked, parent, device, rule, 0))
    }
}
