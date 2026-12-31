package br.com.edson.wifilimit.family

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.util.UUID

class CommercialSessionLifecycleTest {
    private val now=Instant.parse("2026-12-31T12:00:00Z")
    private val original="A".repeat(43)
    private val candidate="E".repeat(43)
    private fun session(expires:Instant=now.plusSeconds(20*86400L))=
        CommercialFamilySession(FamilyRole.PARENT,original,expires)
    private class Legacy(var value:CommercialFamilySession?):LegacyCommercialSession {
        var clearFails=false;var clearAttempts=0
        override fun hasStoredValue()=value!=null
        override fun readStored()=value
        override fun clearStored():Boolean{clearAttempts++;if(clearFails)return false;value=null;return true}
    }
    private class MemoryJournal:ManagedRenewalJournal {
        var record:RenewalRecord?=null;var readFails=false;var seedFails=false;var clearFails=false
        override fun read():RenewalRecord? {check(!readFails);return record}
        override fun seedLegacy(session:CommercialFamilySession):Boolean {
            if(seedFails||record!=null)return false
            record=RenewalRecord(UUID.randomUUID(),session);return true
        }
        override fun replace(expectedVersion:UUID, record:RenewalRecord):Boolean {
            if(this.record?.version!=expectedVersion||this.record?.logoutPending==true)return false
            this.record=record;return true
        }
        override fun clear(expectedVersion:UUID):Boolean {
            if(clearFails||record?.version!=expectedVersion)return false;record=null;return true
        }
    }
    private class NoRenew:SafeRenewalTransport {
        override fun renew(old:String,candidate:String):RenewalProof=error("unexpected renewal")
        override fun status(candidate:String):RenewalProof=error("unexpected status")
    }
    private fun life(l:Legacy,j:MemoryJournal,t:SafeRenewalTransport=NoRenew(),revoke:(String)->Unit={})=
        CommercialSessionLifecycle(l,j,t,revoke,{now})

    @Test fun v1CopyIsVerifiedBeforeLegacyClearedAndReopenKeepsSameAccess(){
        val s=session();val l=Legacy(s);val j=MemoryJournal();j.seedFails=true
        assertEquals(SessionAccessResult.StorageUnavailable,life(l,j).open());assertEquals(s,l.value);assertEquals(0,l.clearAttempts)
        j.seedFails=false;l.clearFails=true
        assertEquals(SessionAccessResult.StorageUnavailable,life(l,j).open());assertEquals(s,l.value);assertEquals(s,j.record?.session)
        l.clearFails=false
        assertEquals(SessionAccessResult.Ready(s),life(l,j).open());assertNull(l.value)
        assertEquals(SessionAccessResult.Ready(s),life(l,j).open())
    }
    @Test fun corruptionOrMismatchedLegacyNeverFallsBackOrOverwrites(){
        val s=session();val l=Legacy(s);val j=MemoryJournal();j.readFails=true
        assertEquals(SessionAccessResult.StorageUnavailable,life(l,j).open());assertEquals(s,l.value)
        assertFalse(life(l,j).accept(s));j.readFails=false
        j.record=RenewalRecord(UUID.randomUUID(),CommercialFamilySession(FamilyRole.PARENT,candidate,s.expiresAt))
        assertEquals(SessionAccessResult.StorageUnavailable,life(l,j).open());assertEquals(0,l.clearAttempts)
        assertEquals(candidate,j.record?.session?.tokenForServer())
    }
    @Test fun pendingRotationRequiresProofBeforeNewTokenCanBeUsed(){
        val l=Legacy(null);val j=MemoryJournal();val old=session(now.plusSeconds(60));
        j.record=RenewalRecord(UUID.randomUUID(),old,PendingRenewal(candidate))
        var network=false
        val t=object:SafeRenewalTransport{
            override fun renew(old:String,candidate:String):RenewalProof{
                if(!network)throw FamilyApiException(0,"offline")
                assertEquals(original,old);assertEquals(this@CommercialSessionLifecycleTest.candidate,candidate)
                return RenewalProof(FamilyRole.PARENT,now.plusSeconds(2592000))
            }
            override fun status(candidate:String)=error("No status required")
        }
        assertEquals(SessionAccessResult.RetryLater,life(l,j,t).open());assertEquals(original,j.record?.session?.tokenForServer())
        network=true
        val ready=life(l,j,t).open() as SessionAccessResult.Ready
        assertEquals(candidate,ready.session.tokenForServer());assertNull(j.record?.pending)
        assertEquals(SessionAccessResult.Ready(ready.session),life(l,j).open())
    }
    @Test fun logoutPersistedBeforeNetworkAndRevokesBothAfterRestart(){
        val l=Legacy(null);val j=MemoryJournal();j.record=RenewalRecord(UUID.randomUUID(),session(),PendingRenewal(candidate))
        var network=false;val attempts=mutableListOf<String>()
        val revoke:(String)->Unit={token->assertTrue(j.record?.logoutPending==true);attempts+=token;if(!network&&token==candidate)error("offline")}
        assertEquals(SessionAccessResult.LogoutPending,life(l,j,revoke=revoke).logout());assertTrue(j.record?.logoutPending==true)
        assertEquals(listOf(original,candidate),attempts)
        assertFalse(life(l,j).accept(session()))
        attempts.clear();network=true
        assertEquals(SessionAccessResult.Empty,life(l,j,revoke=revoke).open());assertNull(j.record)
        assertEquals(listOf(original,candidate),attempts)
        assertEquals(SessionAccessResult.Empty,life(l,j).open())
    }
    @Test fun revokedButStorageClearFailedRemainsSignedOut(){
        val l=Legacy(null);val j=MemoryJournal();val s=session();assertTrue(life(l,j).accept(s));j.clearFails=true
        assertEquals(SessionAccessResult.StorageUnavailable,life(l,j).logout());assertTrue(j.record?.logoutPending==true)
        assertEquals(SessionAccessResult.StorageUnavailable,life(l,j).open());assertFalse(life(l,j).accept(s))
        j.clearFails=false;assertEquals(SessionAccessResult.Empty,life(l,j).open())
    }
    @Test fun expiredLegacyCanBeExplicitlyClearedWithoutResurrection(){
        val l=Legacy(session(now.minusSeconds(1)));val j=MemoryJournal()
        assertEquals(SessionAccessResult.Reauthenticate,life(l,j).open());assertNotNull(l.value)
        assertEquals(SessionAccessResult.Empty,life(l,j).logout());assertNull(l.value);assertTrue(life(l,j).accept(session()))
    }
    @Test fun releaseProofUsesOnlySavedDeviceCredentialsAndNeverAuthorizesOtherCommands(){
        val l=Legacy(null);val j=MemoryJournal()
        val device=CommercialFamilySession(FamilyRole.DEVICE,original,now.plusSeconds(60))
        j.record=RenewalRecord(UUID.randomUUID(),device,PendingRenewal(candidate))
        val attempts=mutableListOf<String>()
        val transport=FamilyTransport{path,token,body->
            assertEquals("/v1/links",path);assertNull(body);attempts+=token
            if(token==candidate)FamilyResponse(200,"""{"links":[],"releaseOnly":true}""")
            else FamilyResponse(401,"{}")
        }
        val lifecycle=life(l,j)
        val client=FamilyClient(transport,{lifecycle.verifyRelease(transport)}){null}
        assertTrue(client.links().isEmpty())
        assertEquals(listOf(candidate),attempts)
        assertThrows(FamilyApiException::class.java){client.children()}
        assertEquals(listOf(candidate),attempts)
        assertNotNull(j.record?.pending) // no session renewal or clearing by release probe
        j.record=j.record!!.copy(logoutPending=true)
        assertFalse(lifecycle.verifyRelease(transport))
        j.record=RenewalRecord(UUID.randomUUID(),session())
        assertFalse(lifecycle.verifyRelease(transport))
        assertEquals(listOf(candidate),attempts)
    }
    @Test fun releaseFallbackRejectsEmptyListWithoutExplicitProofAndAnyNetworkFailure(){
        val j=MemoryJournal();j.record=RenewalRecord(UUID.randomUUID(),
            CommercialFamilySession(FamilyRole.DEVICE,original,now.plusSeconds(60)),PendingRenewal(candidate))
        val lifecycle=life(Legacy(null),j)
        for(response in listOf(FamilyResponse(401,"{}"),FamilyResponse(503,"{}"),
            FamilyResponse(200,"""{"links":[]}"""),FamilyResponse(200,"""{"links":[],"releaseOnly":"true"}"""),
            FamilyResponse(200,"""{"links":[{}],"releaseOnly":true}"""))){
            assertFalse(lifecycle.verifyRelease(FamilyTransport{_,_,_->response}))
        }
        assertFalse(lifecycle.verifyRelease(FamilyTransport{_,_,_->throw java.io.IOException()}))
        assertTrue(lifecycle.verifyRelease(FamilyTransport{_,token,_->
            if(token==original)FamilyResponse(200,"""{"links":[],"releaseOnly":true}""") else FamilyResponse(401,"{}")
        }))
    }
    @Test fun deletionIsMarkedBeforeDispatchAndConfirmedProofSurvivesStorageFailure(){
        val j=MemoryJournal();val l=Legacy(null);val adult=session()
        j.record=RenewalRecord(UUID.randomUUID(),adult)
        var network=false;var resolutions=0;var requests=0
        val transport=object:AccountDeletionTransport{
            override fun request(session:CommercialFamilySession,assertion:String){
                requests++;assertEquals(candidate,j.record?.deletion?.nonceForServer());assertFalse(j.record!!.deletion!!.confirmed)
                assertEquals("synthetic-assertion",assertion);throw java.io.IOException("lost response")
            }
            override fun resolve(session:CommercialFamilySession,nonce:String):DeletionStatus{
                resolutions++;assertEquals(candidate,nonce)
                if(!network)throw java.io.IOException("offline")
                return DeletionStatus.DELETED
            }
        }
        fun lifecycle()=CommercialSessionLifecycle(l,j,NoRenew(),{error("do not revoke before proof")},{now},transport)
        assertEquals(SessionAccessResult.DeletionPending,lifecycle().deleteAccount(adult,candidate,"synthetic-assertion"))
        assertFalse(lifecycle().accept(adult));assertEquals(1,requests)
        assertEquals(SessionAccessResult.DeletionPending,lifecycle().open());assertEquals(2,resolutions)
        network=true;j.clearFails=true
        assertEquals(SessionAccessResult.StorageUnavailable,lifecycle().open())
        assertTrue(j.record!!.deletion!!.confirmed)
        network=false;j.clearFails=false
        assertEquals(SessionAccessResult.AccountDeleted,lifecycle().open())
        assertNull(j.record);assertEquals(3,resolutions);assertEquals(1,requests)
        assertEquals(SessionAccessResult.Empty,lifecycle().open())
    }
    @Test fun activeProofCancelsPendingDeletionAndUnknownNeverClaimsSuccess(){
        val j=MemoryJournal();val l=Legacy(null);val adult=session()
        j.record=RenewalRecord(UUID.randomUUID(),adult)
        var verdict=DeletionStatus.ACTIVE;var revocations=0
        val transport=object:AccountDeletionTransport{
            override fun request(session:CommercialFamilySession,assertion:String){throw FamilyApiException(401,"not confirmed")}
            override fun resolve(session:CommercialFamilySession,nonce:String)=verdict
        }
        val lifecycle=CommercialSessionLifecycle(l,j,NoRenew(),{revocations++},{now},transport)
        assertEquals(SessionAccessResult.DeletionNotCompleted,lifecycle.deleteAccount(adult,candidate,"fixture"))
        assertNull(j.record!!.deletion);assertEquals(SessionAccessResult.Ready(adult),lifecycle.open())
        verdict=DeletionStatus.UNKNOWN
        assertEquals(SessionAccessResult.DeletionUnknown,lifecycle.deleteAccount(adult,candidate,"fixture"))
        assertNotNull(j.record);assertEquals(0,revocations)
        assertEquals(SessionAccessResult.Empty,lifecycle.logout())
        assertEquals(1,revocations);assertNull(j.record)
    }
    @Test fun staleSessionOrUnconfirmedMarkerCannotDispatchDeletion(){
        val j=MemoryJournal();val l=Legacy(null);val adult=session()
        j.record=RenewalRecord(UUID.randomUUID(),adult)
        var sent=0
        val transport=object:AccountDeletionTransport{
            override fun request(session:CommercialFamilySession,assertion:String){sent++}
            override fun resolve(session:CommercialFamilySession,nonce:String)=DeletionStatus.DELETED
        }
        val lifecycle=CommercialSessionLifecycle(l,j,NoRenew(),{},{now},transport)
        val stale=CommercialFamilySession(FamilyRole.PARENT,candidate,adult.expiresAt)
        assertEquals(SessionAccessResult.StorageUnavailable,lifecycle.deleteAccount(stale,candidate,"fixture"))
        assertEquals(0,sent);assertNull(j.record!!.deletion)
        j.record=j.record!!.copy(pending=PendingRenewal(candidate))
        assertEquals(SessionAccessResult.StorageUnavailable,lifecycle.deleteAccount(adult,candidate,"fixture"))
        assertEquals(0,sent)
        j.record=RenewalRecord(UUID.randomUUID(),adult)
        assertEquals(SessionAccessResult.AccountDeleted,lifecycle.deleteAccount(adult,candidate,"fixture"))
        assertEquals(1,sent);assertNull(j.record)
    }
}
