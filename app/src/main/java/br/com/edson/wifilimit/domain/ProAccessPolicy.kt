package br.com.edson.wifilimit.domain

import java.time.Duration
import java.time.Instant

enum class AccessTier { FREE, TRIAL, PRO }
enum class PurchaseState { NONE, PENDING, PURCHASED, REVOKED, UNKNOWN }

/** Input to the policy, not a receipt verifier. Never construct verified
 * evidence from a local preference, a UI preview, or a billing callback alone. */
data class PurchaseEvidence(val state: PurchaseState, val verified: Boolean)
data class TrialEvidence(
    val startedAt: Instant,
    val setupCompleted: Boolean,
    val explicitlyAccepted: Boolean,
    val verifiedSingleUseReceipt: Boolean,
)

/** Pure decision layer; does not start trials, write router rules, collect
 * payment, persist data or change VPN state. Trusted time comes from the
 * eventual verified entitlement service, not the editable device clock.
 * No features are paywalled until their separate product decisions are made. */
object ProAccessPolicy {
    private val duration = Duration.ofDays(7)

    fun tier(purchase: PurchaseEvidence?, trial: TrialEvidence?, trustedNow: Instant?): AccessTier {
        if (purchase?.state == PurchaseState.PURCHASED && purchase.verified) return AccessTier.PRO
        if (trial == null || trustedNow == null || !trial.setupCompleted || !trial.explicitlyAccepted ||
            !trial.verifiedSingleUseReceipt || trustedNow.isBefore(trial.startedAt)) return AccessTier.FREE
        val age = Duration.between(trial.startedAt, trustedNow)
        return if (age < duration) AccessTier.TRIAL else AccessTier.FREE
    }
}
