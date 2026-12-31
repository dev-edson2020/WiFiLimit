package br.com.edson.wifilimit.domain

import java.time.Instant
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test

class ProAccessPolicyTest {
    private val start = Instant.parse("2026-12-31T03:00:00Z")
    private val trial = TrialEvidence(start, true, true, true)
    private val valid = PurchaseEvidence(PurchaseState.PURCHASED, true)
    private fun tier(trial: TrialEvidence? = this.trial, now: Instant? = start, purchase: PurchaseEvidence? = null) =
        ProAccessPolicy.tier(purchase, trial, now)

    @Test fun verifiedPurchaseIsTheOnlyPurchaseEvidenceThatGrantsPro() {
        PurchaseState.entries.forEach { state ->
            listOf(true, false).forEach { verified ->
                val expected = if (state == PurchaseState.PURCHASED && verified) AccessTier.PRO else AccessTier.FREE
                assertEquals(expected, tier(trial = null, now = null, purchase = PurchaseEvidence(state, verified)))
            }
        }
    }

    @Test fun sevenDayTrialBeginsOnlyAfterVerifiedOptInAndSetup() {
        assertEquals(AccessTier.TRIAL, tier())
        assertEquals(AccessTier.FREE, tier(trial = trial.copy(setupCompleted = false)))
        assertEquals(AccessTier.FREE, tier(trial = trial.copy(explicitlyAccepted = false)))
        assertEquals(AccessTier.FREE, tier(trial = trial.copy(verifiedSingleUseReceipt = false)))
    }

    @Test fun expiryIsExactly168HoursRegardlessOfLocalTimezone() {
        val expiry = start.plus(Duration.ofDays(7))
        assertEquals(AccessTier.TRIAL, tier(now = expiry.minusNanos(1)))
        assertEquals(AccessTier.FREE, tier(now = expiry))
        assertEquals(AccessTier.FREE, tier(now = expiry.plusSeconds(1)))
    }

    @Test fun futureReceiptAndUntrustedClockNeverStartTrial() {
        assertEquals(AccessTier.FREE, tier(now = start.minusNanos(1)))
        assertEquals(AccessTier.FREE, tier(now = null))
        assertEquals(AccessTier.FREE, tier(trial = null))
    }

    @Test fun verifiedBuyDoesNotDependOnTrialOrLocalClock() {
        assertEquals(AccessTier.PRO, tier(trial = null, now = null, purchase = valid))
        assertEquals(AccessTier.PRO, tier(now = start.plusSeconds(9999999), purchase = valid))
    }

    @Test fun pendingPaymentCannotGrantProOrEndAnIndependentVerifiedTrial() {
        assertEquals(AccessTier.TRIAL, tier(purchase = PurchaseEvidence(PurchaseState.PENDING, true)))
        assertEquals(AccessTier.FREE, tier(trial = null, purchase = PurchaseEvidence(PurchaseState.PENDING, true)))
    }

    @Test fun extremeInstantsDoNotOverflowOrGrantTrial() {
        assertEquals(AccessTier.FREE, tier(trial = trial.copy(startedAt = Instant.MIN), now = Instant.MAX))
        assertEquals(AccessTier.FREE, tier(trial = trial.copy(startedAt = Instant.MAX), now = Instant.MIN))
    }
}
