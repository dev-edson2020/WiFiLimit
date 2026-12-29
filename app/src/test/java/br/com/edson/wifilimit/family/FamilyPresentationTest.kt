package br.com.edson.wifilimit.family

import br.com.edson.wifilimit.domain.WeeklySchedule
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.util.UUID

class FamilyPresentationTest {
    private val id = UUID.fromString("12345678-1234-1234-1234-123456789abc")
    private val secret = "a".repeat(32)
    private val now = Instant.parse("2026-12-29T15:00:00Z")
    @Test fun fullClipboardInviteIsAcceptedAndRedacted() {
        val value = PairingInput.parse("  `$id : $secret`\n")!!
        assertEquals(id, value.id)
        assertEquals(secret, value.secretForClaim())
        assertFalse(value.toString().contains(secret))
    }
    @Test fun incompleteLoginOrMalformedCodeRejected() {
        listOf(secret, "a".repeat(43), "$id:", "1-1-1-1-1:$secret", "$id:$secret:x", "$id:${secret}!", "$id:${secret.dropLast(1)}").forEach {
            assertNull(PairingInput.parse(it))
        }
    }
    @Test fun pendingAndOfflineNeverLookLikeConfirmedBlock() {
        val policy = DevicePolicy(2, 120, WeeklySchedule(), true)
        val report = DeviceReport(1, 2700, DeviceStatus.BLOCKED, now)
        val link = LinkedDevice(id, FamilyRole.PARENT, null, policy, report)
        val pending = FamilyPresentation.card(link, now, true)
        assertEquals(StateTone.NEUTRAL, pending.tone)
        assertNull(pending.remainingSeconds)
        assertEquals("Aguardando confirmação", pending.label)
        val confirmed = link.copy(report = report.copy(revision = 2))
        assertEquals(StateTone.NEUTRAL, FamilyPresentation.card(confirmed, now, false).tone)
        assertNull(FamilyPresentation.card(confirmed, now.plusSeconds(121), true).remainingSeconds)
        val blocked = FamilyPresentation.card(confirmed, now, true)
        assertEquals(StateTone.NEGATIVE, blocked.tone)
        assertEquals(4500, blocked.remainingSeconds)
        assertEquals("1h 15m", FamilyPresentation.remainingLabel(blocked.remainingSeconds!!))
    }
    @Test fun noRuleAndNeutralStatesNeverClaimWifiIsFree() {
        val link = LinkedDevice(id, FamilyRole.PARENT, null, null, null)
        assertEquals(StateTone.NEUTRAL, FamilyPresentation.card(link, now, true).tone)
        val policy = DevicePolicy(1, 1, WeeklySchedule(), false)
        val report = DeviceReport(1, 500, DeviceStatus.PAUSED, now)
        val paused = FamilyPresentation.card(link.copy(policy = policy, report = report), now, true)
        assertEquals(StateTone.NEUTRAL, paused.tone)
        assertEquals(0, paused.remainingSeconds)
    }
}
