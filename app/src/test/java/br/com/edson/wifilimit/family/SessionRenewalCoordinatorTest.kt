package br.com.edson.wifilimit.family

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.Duration
import java.util.UUID

class SessionRenewalCoordinatorTest {
    private val now=Instant.parse("2026-12-31T00:00:00Z")
    private val old="A".repeat(43)
    private val candidate=java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32){1})
    private val session=CommercialFamilySession(FamilyRole.PARENT,old,now.plus(Duration.ofDays(1)))
    private val proof=RenewalProof(FamilyRole.PARENT,now.plus(Duration.ofDays(30)))
    private class Journal(var record:RenewalRecord?):RenewalJournal {
        var failNext=false
        var failCommit=false
        override fun read()=record
        @Synchronized override fun replace(expectedVersion:UUID,record:RenewalRecord):Boolean {
            if(failNext){failNext=false;return false}
            if(failCommit && record.pending==null)return false
            if(this.record?.version!=expectedVersion)return false
            this.record=record;return true
        }
    }
    private inner class Fixture {
        val journal=Journal(RenewalRecord(UUID.randomUUID(),session))
        var requestCount=0
        var statusCount=0
        var fail:Int?=null
        var statusFail:Int?=null
        var result=proof
        var replaceDuringRequest=false
        val pairs=mutableListOf<Pair<String,String>>()
        val api=object:SafeRenewalTransport{
            override fun renew(old:String,candidate:String):RenewalProof{
                requestCount++;pairs+=old to candidate
                assertEquals(candidate,journal.record?.pending?.tokenForServer())
                if(replaceDuringRequest)journal.record=RenewalRecord(UUID.randomUUID(),session)
                fail?.let {throw FamilyApiException(it,"fixture")}
                return result
            }
            override fun status(candidate:String):RenewalProof{
                statusCount++;statusFail?.let {throw FamilyApiException(it,"fixture")}
                return result
            }
        }
        fun coordinator()=SessionRenewalCoordinator(journal,api,{now},{candidate})
    }
    @Test fun noNetworkIfJournalCannotDurablyStoreCandidate(){
        val f=Fixture();f.journal.failNext=true
        assertEquals(RenewalOutcome.STORAGE_UNAVAILABLE,f.coordinator().renewIfDue())
        assertEquals(0,f.requestCount)
        assertEquals(old,f.journal.record!!.session.tokenForServer())
    }
    @Test fun lostResponseAndProcessRecreationReuseCandidate(){
        val f=Fixture();f.fail=0
        assertEquals(RenewalOutcome.RETRY_LATER,f.coordinator().renewIfDue())
        assertEquals(candidate,f.journal.record!!.pending!!.tokenForServer())
        f.fail=null
        assertEquals(RenewalOutcome.RENEWED,f.coordinator().renewIfDue())
        assertEquals(listOf(old to candidate,old to candidate),f.pairs)
        assertEquals(candidate,f.journal.record!!.session.tokenForServer())
        assertNull(f.journal.record!!.pending)
    }
    @Test fun lostCommitDoesNotDiscardRecoverableCandidate(){
        val f=Fixture();f.journal.failCommit=true
        assertEquals(RenewalOutcome.STORAGE_UNAVAILABLE,f.coordinator().renewIfDue())
        assertEquals(candidate,f.journal.record!!.pending!!.tokenForServer())
        f.journal.failCommit=false
        assertEquals(RenewalOutcome.RENEWED,f.coordinator().renewIfDue())
    }
    @Test fun receiptExpiredCanRecoverByAuthenticatedCandidate(){
        val f=Fixture();f.fail=401
        assertEquals(RenewalOutcome.RENEWED,f.coordinator().renewIfDue())
        assertEquals(1,f.statusCount)
    }
    @Test fun neitherCredentialValidRequiresReauthWithoutDeletingJournal(){
        val f=Fixture();f.fail=401;f.statusFail=401
        assertEquals(RenewalOutcome.REAUTH_REQUIRED,f.coordinator().renewIfDue())
        assertNotNull(f.journal.record!!.pending)
    }
    @Test fun transientErrorsNeverProbeOrClearSession(){
        for(code in listOf(429,503,0)){
            val f=Fixture();f.fail=code
            assertEquals(RenewalOutcome.RETRY_LATER,f.coordinator().renewIfDue())
            assertEquals(0,f.statusCount);assertNotNull(f.journal.record!!.pending)
        }
    }
    @Test fun wrongRoleOrExpiryDoesNotCommit(){
        val f=Fixture();f.result=proof.copy(role=FamilyRole.DEVICE)
        assertEquals(RenewalOutcome.RETRY_LATER,f.coordinator().renewIfDue())
        f.result=proof.copy(expiresAt=now.minusSeconds(1))
        assertEquals(RenewalOutcome.RETRY_LATER,f.coordinator().renewIfDue())
        assertEquals(old,f.journal.record!!.session.tokenForServer())
    }
    @Test fun supersededSessionCannotBeOverwritten(){
        val f=Fixture();f.replaceDuringRequest=true
        assertEquals(RenewalOutcome.SUPERSEDED,f.coordinator().renewIfDue())
        assertEquals(old,f.journal.record!!.session.tokenForServer())
    }
    @Test fun notDueAndExpiredDoNotRotate(){
        val f=Fixture()
        f.journal.record=RenewalRecord(UUID.randomUUID(),CommercialFamilySession(FamilyRole.PARENT,old,now.plus(Duration.ofDays(20))))
        assertEquals(RenewalOutcome.NOT_DUE,f.coordinator().renewIfDue())
        f.journal.record=RenewalRecord(UUID.randomUUID(),CommercialFamilySession(FamilyRole.PARENT,old,now.minusSeconds(1)))
        assertEquals(RenewalOutcome.REAUTH_REQUIRED,f.coordinator().renewIfDue())
        assertEquals(0,f.requestCount)
    }
}
