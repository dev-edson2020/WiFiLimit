package br.com.edson.wifilimit.family

import java.security.SecureRandom
import java.time.Instant
import java.time.Duration
import java.util.Base64
import java.util.UUID

/** QA contract only: no runtime caller or production endpoint. A future
 * encrypted journal must atomically compare versions across process restarts.
 */
internal data class PendingRenewal(private val token: String) {
    init {
        require(Regex("[A-Za-z0-9_-]{43}").matches(token))
        val bytes=Base64.getUrlDecoder().decode(token)
        require(bytes.size==32 && Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)==token)
    }
    fun tokenForServer() = token
    override fun toString() = "PendingRenewal(redacted)"
}
internal data class PendingDeletion(private val nonce:String,val confirmed:Boolean=false) {
    init { PendingRenewal(nonce) }
    fun nonceForServer()=nonce
    override fun toString()="PendingDeletion(confirmed=$confirmed)"
}
internal data class RenewalRecord(val version: UUID, val session: CommercialFamilySession,
                                  val pending: PendingRenewal? = null, val logoutPending:Boolean=false,
                                  val deletion:PendingDeletion?=null) {
    init { require(deletion==null || (session.role==FamilyRole.PARENT && pending==null && !logoutPending)) }
    override fun toString() = "RenewalRecord(version=$version,role=${session.role},pending=${pending != null},logoutPending=$logoutPending,deletionPending=${deletion!=null})"
}
internal interface RenewalJournal {
    fun read(): RenewalRecord?
    /** Must be durable before returning true. Never overwrite a newer record. */
    fun replace(expectedVersion: UUID, record: RenewalRecord): Boolean
}
internal data class RenewalProof(val role: FamilyRole, val expiresAt: Instant)
internal interface SafeRenewalTransport {
    fun renew(old: String, candidate: String): RenewalProof
    fun status(candidate: String): RenewalProof
}
internal enum class RenewalOutcome { NOT_DUE, RENEWED, RETRY_LATER, REAUTH_REQUIRED, STORAGE_UNAVAILABLE, SUPERSEDED }

/** Persist the candidate before making any request that can invalidate the
 * active token. Serialize locally; journal CAS and server idempotency protect
 * other concurrent instances. Never silently erase a session on an error.
 */
internal class SessionRenewalCoordinator(
    private val journal: RenewalJournal,
    private val transport: SafeRenewalTransport,
    private val clock: () -> Instant = Instant::now,
    private val generate: () -> String = {
        Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(SecureRandom()::nextBytes))
    },
) {
    @Synchronized fun renewIfDue(): RenewalOutcome {
        var record = runCatching { journal.read() }.getOrElse { return RenewalOutcome.STORAGE_UNAVAILABLE }
            ?: return RenewalOutcome.REAUTH_REQUIRED
        if(record.logoutPending||record.deletion!=null)return RenewalOutcome.REAUTH_REQUIRED
        if (record.pending == null) {
            if (!record.session.valid(clock())) return RenewalOutcome.REAUTH_REQUIRED
            if (Duration.between(clock(), record.session.expiresAt) > Duration.ofDays(7)) return RenewalOutcome.NOT_DUE
            val candidate = runCatching { PendingRenewal(generate()) }.getOrElse { return RenewalOutcome.RETRY_LATER }
            if (candidate.tokenForServer() == record.session.tokenForServer()) return RenewalOutcome.RETRY_LATER
            val next = record.copy(version=UUID.randomUUID(),pending=candidate)
            if (!persist(record,next)) return RenewalOutcome.STORAGE_UNAVAILABLE
            record = next
        }
        val candidate = requireNotNull(record.pending).tokenForServer()
        val proof = try {
            transport.renew(record.session.tokenForServer(),candidate)
        } catch (e: FamilyApiException) {
            if (e.httpStatus != 401) return RenewalOutcome.RETRY_LATER
            // Receipt may have expired after a successful rotation. Probe only
            // the encrypted journal's already-generated candidate, not guesses.
            try { transport.status(candidate) }
            catch (status: FamilyApiException) {
                return if(status.httpStatus==401) RenewalOutcome.REAUTH_REQUIRED else RenewalOutcome.RETRY_LATER
            } catch (_: Exception) { return RenewalOutcome.RETRY_LATER }
        } catch (_: Exception) { return RenewalOutcome.RETRY_LATER }
        val now=clock()
        if (proof.role!=record.session.role || !proof.expiresAt.isAfter(now) ||
            proof.expiresAt.isAfter(now.plus(Duration.ofDays(30)).plusSeconds(60))) return RenewalOutcome.RETRY_LATER
        val next = RenewalRecord(UUID.randomUUID(), CommercialFamilySession(proof.role,candidate,proof.expiresAt,
            record.session.pendingParentApproval))
        if (!persist(record,next)) {
            val latest=runCatching { journal.read() }.getOrNull()
            return if(latest!=null && latest.version!=record.version) RenewalOutcome.SUPERSEDED else RenewalOutcome.STORAGE_UNAVAILABLE
        }
        return RenewalOutcome.RENEWED
    }
    private fun persist(expected:RenewalRecord,next:RenewalRecord):Boolean =
        runCatching { journal.replace(expected.version,next) }.getOrDefault(false)
}
