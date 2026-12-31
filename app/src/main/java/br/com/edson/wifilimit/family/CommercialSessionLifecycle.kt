package br.com.edson.wifilimit.family

import org.json.JSONObject
import org.json.JSONArray
import java.time.Instant
import java.util.UUID

/** The v1 credential is kept until the v2 journal has a verified copy. */
internal interface LegacyCommercialSession {
    fun hasStoredValue():Boolean
    /** Read even an expired credential; expiry is checked by the caller. */
    fun readStored():CommercialFamilySession?
    fun clearStored():Boolean
}
internal interface ManagedRenewalJournal:RenewalJournal {
    fun seedLegacy(session:CommercialFamilySession):Boolean
    fun clear(expectedVersion:UUID):Boolean
}
internal enum class DeletionStatus { DELETED, ACTIVE, UNKNOWN }
internal interface AccountDeletionTransport {
    fun request(session:CommercialFamilySession,assertion:String)
    fun resolve(session:CommercialFamilySession,nonce:String):DeletionStatus
}
internal sealed interface SessionAccessResult {
    data class Ready(val session:CommercialFamilySession):SessionAccessResult
    data object Empty:SessionAccessResult
    data object RetryLater:SessionAccessResult
    data object Reauthenticate:SessionAccessResult
    data object StorageUnavailable:SessionAccessResult
    data object LogoutPending:SessionAccessResult
    data object DeletionPending:SessionAccessResult
    data object DeletionNotCompleted:SessionAccessResult
    data object DeletionUnknown:SessionAccessResult
    data object AccountDeleted:SessionAccessResult
}

/** Serialize the session lifecycle within the app. All network and storage
 * calls belong on an IO thread. A logout-pending record never authorizes access.
 * Do not store any additional credentials outside the encrypted journal. */
internal class CommercialSessionLifecycle(
    private val legacy:LegacyCommercialSession,
    private val journal:ManagedRenewalJournal,
    private val transport:SafeRenewalTransport,
    private val revoke:(String)->Unit,
    private val clock:()->Instant=Instant::now,
    private val deletionTransport:AccountDeletionTransport?=null,
) {
    private val renewal=SessionRenewalCoordinator(journal,transport,clock)

    /** Never create an empty replacement on a read/decryption failure. */
    @Synchronized fun open():SessionAccessResult=try {
        val record=prepare()
        if(record==null){
            if(legacy.hasStoredValue()) SessionAccessResult.Reauthenticate else SessionAccessResult.Empty
        }else if(record.logoutPending) finishLogout(record)
        else if(record.deletion!=null) resolveDeletion(record)
        else when(renewal.renewIfDue()){
            RenewalOutcome.NOT_DUE,RenewalOutcome.RENEWED,RenewalOutcome.SUPERSEDED -> {
                val current=journal.read()
                if(current==null)SessionAccessResult.Empty
                else if(current.logoutPending)SessionAccessResult.LogoutPending
                else if(current.deletion!=null)SessionAccessResult.DeletionPending
                else if(current.pending!=null)SessionAccessResult.RetryLater
                else if(!current.session.valid(clock()))SessionAccessResult.Reauthenticate
                else SessionAccessResult.Ready(current.session)
            }
            RenewalOutcome.REAUTH_REQUIRED->SessionAccessResult.Reauthenticate
            RenewalOutcome.RETRY_LATER->SessionAccessResult.RetryLater
            RenewalOutcome.STORAGE_UNAVAILABLE->SessionAccessResult.StorageUnavailable
        }
    }catch(_:Exception){SessionAccessResult.StorageUnavailable}

    /** A failed renewal after account erasure must not strand a blocked
     * supervised device. Probe only the encrypted journal's own credentials,
     * only using GET /v1/links, and accept an explicit release-only proof.
     * Never expose these credentials for normal commands or trust a 401. */
    @Synchronized fun verifyRelease(transport:FamilyTransport):Boolean=runCatching {
        val record=prepare() ?: return@runCatching false
        if(record.logoutPending||record.session.role!=FamilyRole.DEVICE)return@runCatching false
        val tokens=listOfNotNull(record.pending?.tokenForServer(),record.session.tokenForServer()).distinct()
        for(token in tokens){
            val proved=runCatching probe@{
                val response=transport.exchange("/v1/links",token,null)
                if(response.status!=200)return@probe false
                val json=JSONObject(response.json)
                json.length()==2&&json.opt("releaseOnly")==true&&
                    (json.opt("links") as? JSONArray)?.length()==0
            }.getOrDefault(false)
            if(proved&&journal.read()?.version==record.version)return@runCatching true
        }
        false
    }.getOrDefault(false)

    /** A newly authenticated credential cannot overwrite an unresolved old login. */
    @Synchronized fun accept(session:CommercialFamilySession):Boolean=runCatching {
        if(!session.valid(clock())||journal.read()!=null||legacy.hasStoredValue())return@runCatching false
        if(!journal.seedLegacy(session))return@runCatching false
        journal.read()?.let{!it.logoutPending&&it.pending==null&&it.deletion==null&&same(it.session,session)}==true
    }.getOrDefault(false)

    /** Disable access durably FIRST. Revoke old and candidate independently;
     * an interrupted request keeps the encrypted marker and must be retried. */
    @Synchronized fun logout():SessionAccessResult=try {
        val record=prepare()
        if(record==null){
            if(!legacy.hasStoredValue())SessionAccessResult.Empty
            else {
                val expired=legacy.readStored()?:error("Legacy credential unavailable")
                if(expired.valid(clock())||!legacy.clearStored()||legacy.hasStoredValue())SessionAccessResult.StorageUnavailable
                else SessionAccessResult.Empty
            }
        }else if(record.logoutPending)finishLogout(record)
        else if(record.deletion!=null)resolveDeletion(record,abandonUnknown=true)
        else {
            val marked=record.copy(version=UUID.randomUUID(),logoutPending=true)
            if(!journal.replace(record.version,marked))SessionAccessResult.StorageUnavailable
            else finishLogout(marked)
        }
    }catch(_:Exception){SessionAccessResult.StorageUnavailable}

    /** The adult accepted the confirmation and obtained a new signed Google
     * assertion. Persist ONLY the purpose-bound nonce, not the assertion.
     * A crash after dispatch cannot silently restore the previous session. */
    @Synchronized fun deleteAccount(expected:CommercialFamilySession,nonce:String,assertion:String):SessionAccessResult=try {
        val service=deletionTransport?:error("Deletion not configured")
        val record=prepare()?:error("Missing session")
        check(record.session.role==FamilyRole.PARENT&&record.session.valid(clock())&&same(record.session,expected))
        check(record.pending==null&&!record.logoutPending&&record.deletion==null)
        val marked=record.copy(version=UUID.randomUUID(),deletion=PendingDeletion(nonce))
        if(!journal.replace(record.version,marked))SessionAccessResult.StorageUnavailable
        else if(runCatching{service.request(record.session,assertion)}.isSuccess) confirmDeletion(marked)
        else resolveDeletion(marked)
    }catch(_:Exception){SessionAccessResult.StorageUnavailable}

    private fun confirmDeletion(record:RenewalRecord):SessionAccessResult {
        val pending=requireNotNull(record.deletion)
        if(pending.confirmed)
            return if(journal.clear(record.version))SessionAccessResult.AccountDeleted else SessionAccessResult.StorageUnavailable
        val proved=record.copy(version=UUID.randomUUID(),deletion=pending.copy(confirmed=true))
        if(!journal.replace(record.version,proved))return SessionAccessResult.StorageUnavailable
        return if(journal.clear(proved.version))SessionAccessResult.AccountDeleted else SessionAccessResult.StorageUnavailable
    }

    private fun resolveDeletion(record:RenewalRecord,abandonUnknown:Boolean=false):SessionAccessResult {
        val pending=requireNotNull(record.deletion)
        if(pending.confirmed)return confirmDeletion(record)
        val service=deletionTransport?:return SessionAccessResult.DeletionPending
        val state=runCatching{service.resolve(record.session,pending.nonceForServer())}.getOrElse {
            return SessionAccessResult.DeletionPending
        }
        return when(state){
            DeletionStatus.DELETED->confirmDeletion(record)
            DeletionStatus.ACTIVE->{
                // Server canceled the exact in-flight challenge under lock.
                val restored=record.copy(version=UUID.randomUUID(),deletion=null)
                if(journal.replace(record.version,restored))SessionAccessResult.DeletionNotCompleted
                else SessionAccessResult.StorageUnavailable
            }
            DeletionStatus.UNKNOWN->{
                // No receipt is not proof of erasure. The adult may explicitly
                // end this inaccessible session rather than wait indefinitely.
                if(!abandonUnknown)SessionAccessResult.DeletionUnknown
                else if(runCatching{revoke(record.session.tokenForServer())}.isSuccess&&journal.clear(record.version))
                    SessionAccessResult.Empty else SessionAccessResult.DeletionPending
            }
        }
    }

    private fun prepare():RenewalRecord? {
        var record=journal.read()
        if(!legacy.hasStoredValue())return record
        val stored=legacy.readStored()?:error("Legacy credential unavailable")
        if(record==null){
            if(!stored.valid(clock()))return null
            check(journal.seedLegacy(stored))
            record=journal.read()?:error("Journal not durable")
        }
        // Finish migration only while the unchanged source matches the saved
        // copy; never revive a stale legacy credential after journal logout.
        check(same(record.session,stored))
        check(legacy.clearStored())
        check(!legacy.hasStoredValue())
        return record
    }

    private fun finishLogout(record:RenewalRecord):SessionAccessResult {
        check(record.logoutPending)
        val oldRevoked=runCatching{revoke(record.session.tokenForServer())}.isSuccess
        val candidateRevoked=record.pending?.let{runCatching{revoke(it.tokenForServer())}.isSuccess}?:true
        if(!oldRevoked||!candidateRevoked)return SessionAccessResult.LogoutPending
        // A stale worker must not clear a different version.
        return if(journal.clear(record.version))SessionAccessResult.Empty else SessionAccessResult.StorageUnavailable
    }

    private fun same(a:CommercialFamilySession,b:CommercialFamilySession)=
        a.role==b.role&&a.tokenForServer()==b.tokenForServer()&&a.expiresAt==b.expiresAt&&
            a.pendingParentApproval==b.pendingParentApproval
}
