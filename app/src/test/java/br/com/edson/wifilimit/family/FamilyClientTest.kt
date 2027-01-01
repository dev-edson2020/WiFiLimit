package br.com.edson.wifilimit.family

import br.com.edson.wifilimit.domain.WeeklySchedule
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.URI
import java.time.Instant
import java.util.UUID

class FamilyClientTest {
    private val id = UUID.fromString("9e6fc6dd-2d69-4a1f-bb18-d53b95efbd98")
    private val child = UUID.fromString("0e53a515-bef5-45b5-900b-acbea867d0f4")
    private val token = "FakeSessionForLocalTest"
    private val inviteToken = "a".repeat(32)
    private class Fixture {
        var response = FamilyResponse(200, "{}")
        var requests = mutableListOf<Triple<String, String, String?>>()
        val transport = FamilyTransport { path, token, body ->
            requests.add(Triple(path, token, body)); response
        }
    }
    @Test fun httpsOnlyOriginsAndNoPathOrCredentials() {
        for (origin in listOf("http://example.invalid", "https://u:p@example.invalid", "https://example.invalid/api",
            "https://example.invalid/?x=1", "https://example.invalid/#x", "https:///missing")) {
            assertThrows(IllegalArgumentException::class.java) { HttpsFamilyTransport(URI(origin)) }
        }
        HttpsFamilyTransport(URI("https://example.invalid/"))
    }
    @Test fun missingOrHeaderInjectedSessionNeverCallsTransport() {
        val f = Fixture()
        for (value in listOf(null, "", "a\r\nb", "two words", "x".repeat(8190))) {
            val e = assertThrows(FamilyApiException::class.java) { FamilyClient(f.transport) { value }.children() }
            assertEquals(401, e.httpStatus)
        }
        assertTrue(f.requests.isEmpty())
    }
    @Test fun transientSessionRecoveryDoesNotPretendLogoutOrCallTransport(){
        val f=Fixture()
        val error=assertThrows(FamilyApiException::class.java){FamilyClient(f.transport){
            throw FamilyApiException(0,"session_confirmation_unavailable")
        }.children()}
        assertEquals(0,error.httpStatus);assertTrue(f.requests.isEmpty())
    }
    @Test fun explicitConsentIsRequiredBeforeRegisterOrClaim() {
        val f = Fixture(); val api = FamilyClient(f.transport) { token }
        assertThrows(IllegalArgumentException::class.java) { api.register(false) }
        assertThrows(IllegalArgumentException::class.java) { api.claimInvite(id, inviteToken, false) }
        assertTrue(f.requests.isEmpty())
        f.response = FamilyResponse(200, """{"registered":true,"role":"parent"}""")
        assertEquals(FamilyRole.PARENT, api.register(true))
        val body = JSONObject(f.requests.single().third!!)
        assertEquals(setOf("consent", "noticeVersion"), body.keys().asSequence().toSet())
        assertEquals("family-alpha-v1", body.getString("noticeVersion"))
    }
    @Test fun realInviteSecretIsNotPrintedAndDualConfirmationIsDistinct() {
        val f = Fixture(); val api = FamilyClient(f.transport) { token }
        f.response = FamilyResponse(201, """{"inviteId":"$id","token":"$inviteToken","expiresInSeconds":300}""")
        val ticket = api.issueInvite()
        assertEquals(inviteToken, ticket.secretForTransfer())
        assertFalse(ticket.toString().contains(inviteToken))
        assertFalse(f.response.toString().contains(inviteToken))
        f.response = FamilyResponse(200, """{"state":"claimed","pendingParentApproval":true}""")
        api.claimInvite(ticket.id, ticket.secretForTransfer(), true)
        assertEquals("/v1/pairing/claim", f.requests.last().first)
        f.response = FamilyResponse(200, """{"linkId":"$id","state":"approved"}""")
        assertEquals(id, api.approveInvite(ticket.id))
        assertEquals(listOf("/v1/pairing/invite", "/v1/pairing/claim", "/v1/pairing/approve"), f.requests.map { it.first })
    }
    @Test fun profilesWithoutActorIdsAndAssignment() {
        val f = Fixture(); val api = FamilyClient(f.transport) { token }
        f.response = FamilyResponse(201, """{"childId":"$child","displayName":"Ana"}""")
        assertEquals(ChildProfile(child, "Ana"), api.createChild("Ana"))
        assertEquals(setOf("displayName"), JSONObject(f.requests.single().third!!).keys().asSequence().toSet())
        f.response = FamilyResponse(200, """{"updated":true}""")
        api.renameChild(child, "Ana Maria")
        f.response = FamilyResponse(200, """{"assigned":true}""")
        api.assignChild(child, id)
        f.response = FamilyResponse(200, """{"children":[{"child_id":"$child","display_name":"Ana Maria"}]}""")
        assertEquals(listOf(ChildProfile(child,"Ana Maria")),api.children())
        assertNull(f.requests.last().third)
    }
    @Test fun invalidNameDoesNotLeaveDevice() {
        val f=Fixture(); val api=FamilyClient(f.transport){token}
        for(name in listOf("", " Ana", "Ana\nMaria", "a".repeat(49))) assertThrows(IllegalArgumentException::class.java){api.createChild(name)}
        assertTrue(f.requests.isEmpty())
    }
    @Test fun duplicateProfileResponseRejected() {
        val f=Fixture(); val api=FamilyClient(f.transport){token}
        f.response=FamilyResponse(200, """{"children":[{"child_id":"$child","display_name":"Ana"},{"child_id":"$child","display_name":"Ana"}]}""")
        assertEquals("invalid_response", assertThrows(FamilyApiException::class.java){api.children()}.reason)
    }
    @Test fun publishUsesExactRevisionAndNeverPretendsApplied() {
        val f=Fixture(); val api=FamilyClient(f.transport){token}
        val old=9007199254740993L
        f.response=FamilyResponse(200, """{"revision":"9007199254740994","status":"pending_device_confirmation"}""")
        assertEquals(old+1, api.publishPolicy(id,old,120,WeeklySchedule(),true))
        val body=JSONObject(f.requests.single().third!!)
        assertEquals(old.toString(), body.get("expectedRevision"))
        assertFalse(body.has("parentUid"))
        assertTrue(body.getBoolean("manualPause"))
        f.response=FamilyResponse(200, """{"revision":"9007199254740994","status":"confirmed"}""")
        assertEquals("invalid_response", assertThrows(FamilyApiException::class.java){api.publishPolicy(id,old,120,WeeklySchedule(),true)}.reason)
    }
    @Test fun parentChangeChecksLinkBeforeWriteAndExactPolicyAfterRead() {
        val f = Fixture()
        val client = FamilyClient(f.transport) { token }
        val original = DevicePolicy(2,120,WeeklySchedule(),false)
        val device = LinkedDevice(id,FamilyRole.PARENT,child,original,null)
        val sibling = device.copy(id=UUID.randomUUID())
        val change = ParentPolicyChange(device,135,true)
        for (invalid in listOf(emptyList(),listOf(sibling),listOf(device,device),
            listOf(device.copy(childId=null)),listOf(device.copy(role=FamilyRole.DEVICE)),
            listOf(device.copy(policy=original.copy(revision=3))))) {
            assertThrows(IllegalArgumentException::class.java) { change.publish(client,invalid) }
        }
        assertTrue(f.requests.isEmpty())
        f.response=FamilyResponse(200, """{"revision":"3","status":"pending_device_confirmation"}""")
        change.publish(client,listOf(sibling,device))
        val body=JSONObject(f.requests.single().third!!)
        assertEquals(id.toString(),body.getString("linkId"))
        assertEquals(135,body.getInt("limitMinutes"))
        val updated=original.copy(revision=3,limitMinutes=135,manualPause=true)
        val read=device.copy(policy=updated)
        assertTrue(change.confirmedByServer(listOf(read,sibling)))
        assertEquals(ConfirmationKind.WAITING,FamilyOverview.confirmation(read,Instant.EPOCH).kind)
        assertFalse(change.confirmedByServer(listOf(device,sibling.copy(policy=updated))))
        assertFalse(change.confirmedByServer(listOf(read.copy(childId=null))))
        for (wrong in listOf(updated.copy(revision=4),updated.copy(limitMinutes=120),
            updated.copy(manualPause=false),updated.copy(schedule=WeeklySchedule(enabled=true)))) {
            assertFalse(change.confirmedByServer(listOf(read.copy(policy=wrong))))
        }
        assertEquals(1,f.requests.size)
    }

    @Test fun reportIncludesOnlyMinimalContractAndSequence() {
        val f=Fixture(); val api=FamilyClient(f.transport){token}
        f.response=FamilyResponse(200, """{"accepted":true}""")
        api.reportStatus(id,1,991,60,DeviceStatus.BLOCKED)
        val body=JSONObject(f.requests.single().third!!)
        assertEquals(setOf("linkId","appliedRevision","reportSeq","usedSeconds","status"),body.keys().asSequence().toSet())
        assertEquals("991",body.get("reportSeq"));assertEquals("blocked",body.getString("status"))
        assertThrows(IllegalArgumentException::class.java){api.reportStatus(id,1,0,60,DeviceStatus.BLOCKED)}
    }
    @Test fun networkFailureAndRedirectNeverBecomeSuccess() {
        val f=Fixture(); val api=FamilyClient(f.transport){token}
        f.response=FamilyResponse(302, """{"children":[]}""")
        assertEquals("redirect_rejected",assertThrows(FamilyApiException::class.java){api.children()}.reason)
        f.response=FamilyResponse(409, """{"error":"$inviteToken"}""")
        val conflict=assertThrows(FamilyApiException::class.java){api.approveInvite(id)}
        assertEquals("conflict",conflict.reason); assertFalse(conflict.toString().contains(inviteToken))
        val offline=FamilyClient(FamilyTransport { _,_,_ -> error("Network unavailable") }){token}
        assertEquals("connection_unavailable",assertThrows(FamilyApiException::class.java){offline.children()}.reason)
    }
    private fun linkJson(role:String="parent",childValue:String="\"$child\"",revision:String="\"2\"") =
        """{"links":[{"link_id":"$id","role":"$role","child_id":$childValue,"revision":$revision,"limit_minutes":120,"schedule_enabled":false,"day_mask":127,"start_minute":1320,"end_minute":420,"manual_pause":true,"applied_revision":"2","used_seconds":60,"status":"blocked","reported_at":"2026-12-29T15:00:00Z"}]}"""
    @Test fun decodeLinksStrictlyAndKeepUnsignedLongAsDecimalString() {
        val f=Fixture(); val api=FamilyClient(f.transport){token}
        f.response=FamilyResponse(200,linkJson())
        val link=api.links().single()
        assertEquals(child,link.childId);assertEquals(2L,link.policy!!.revision)
        assertEquals(Instant.parse("2026-12-29T15:00:00Z"),link.report!!.reportedAt)
        f.response=FamilyResponse(200,linkJson(revision="2"))
        assertEquals("invalid_response",assertThrows(FamilyApiException::class.java){api.links()}.reason)
        f.response=FamilyResponse(200,linkJson(role="device"))
        assertEquals("invalid_response",assertThrows(FamilyApiException::class.java){api.links()}.reason)
    }
    @Test fun revokeRequiresTrueServerConfirmation() {
        val f=Fixture(); val api=FamilyClient(f.transport){token}
        f.response=FamilyResponse(200, """{"revoked":false}""")
        assertEquals("invalid_response",assertThrows(FamilyApiException::class.java){api.revokeLink(id)}.reason)
        f.response=FamilyResponse(200, """{"revoked":true}""")
        api.revokeLink(id)
    }
}
