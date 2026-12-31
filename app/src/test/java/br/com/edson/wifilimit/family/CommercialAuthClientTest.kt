package br.com.edson.wifilimit.family

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.util.UUID

class CommercialAuthClientTest {
    private val now=Instant.parse("2026-12-29T23:00:00Z")
    private val session="A".repeat(43)
    @Test fun authenticatesGoogleThroughServerAndDoesNotPrintToken() {
        var requests=0
        val api=CommercialAuthClient(CommercialAuthTransport { path,token,body ->
            assertNull(token)
            requests++
            when(path) {
                "/v1/auth/google/challenge"->FamilyResponse(200,JSONObject().put("nonce","B".repeat(43)).put("expiresInSeconds",300).toString())
                "/v1/auth/google"-> {
                    assertTrue(JSONObject(body).getBoolean("consent"))
                    assertEquals("fixture-id-token",JSONObject(body).getString("idToken"))
                    FamilyResponse(200,JSONObject().put("role","parent").put("sessionToken",session).put("expiresInSeconds",300).toString())
                }
                else->error("unexpected route")
            }
        },{now})
        assertEquals("B".repeat(43),api.challenge())
        val verified=api.google("fixture-id-token",true)
        assertEquals(FamilyRole.PARENT,verified.role)
        assertEquals(session,verified.tokenForServer())
        assertFalse(verified.toString().contains(session))
        assertTrue(verified.valid(now))
        assertFalse(verified.valid(now.plusSeconds(300)))
        assertEquals(2,requests)
    }
    @Test fun deviceClaimNeedsConsentAndServerRequiresPendingApproval() {
        val raw=UUID.randomUUID().toString()+":"+"C".repeat(32)
        val parsed=requireNotNull(PairingInput.parse(raw))
        val api=CommercialAuthClient(CommercialAuthTransport { path,bearer,body ->
            assertEquals("/v1/auth/device/claim",path)
            assertNull(bearer)
            assertTrue(JSONObject(body).getBoolean("consent"))
            FamilyResponse(201,JSONObject().put("role","device").put("sessionToken",session)
                .put("expiresInSeconds",300).put("pendingParentApproval",true).toString())
        },{now})
        assertThrows(IllegalArgumentException::class.java){api.claim(parsed,false)}
        assertTrue(api.claim(parsed,true).pendingParentApproval)
        assertNull(PairingInput.parse("https://example.invalid/"+raw))
    }
    @Test fun rejectsWrongServerRoleAndExpiredRenewal() {
        val api=CommercialAuthClient(CommercialAuthTransport { _,_,_ ->
            FamilyResponse(200,JSONObject().put("role","device").put("sessionToken",session).put("expiresInSeconds",300).toString())
        },{now})
        assertThrows(IllegalArgumentException::class.java){api.google("fixture",true)}
        val expired=CommercialFamilySession(FamilyRole.DEVICE,session,now)
        assertThrows(IllegalArgumentException::class.java){api.renew(expired)}
    }
    @Test fun safeRenewalUsesPersistedCandidateAndConfirmsOnlyExactProof() {
        val candidate="E".repeat(43)
        val expires=now.plusSeconds(2592000)
        var requests=0
        val api=CommercialAuthClient(CommercialAuthTransport { path,bearer,body ->
            requests++
            when(path){
                "/v1/auth/renew-safe"->{assertEquals(session,bearer);assertEquals(candidate,JSONObject(body).getString("candidate"))}
                "/v1/auth/session-status"->{assertEquals(candidate,bearer);assertEquals(0,JSONObject(body).length())}
                else->error("Unexpected auth route")
            }
            FamilyResponse(200,JSONObject().put("role","parent").put("expiresAt",expires.toString()).toString())
        },{now}).safeRenewalTransport()
        val proof=api.renew(session,candidate)
        assertEquals(RenewalProof(FamilyRole.PARENT,expires),proof)
        assertEquals(proof,api.status(candidate));assertEquals(2,requests)
        assertThrows(IllegalArgumentException::class.java){api.renew(session,session)}
        assertThrows(IllegalArgumentException::class.java){api.status("B".repeat(43))}
        assertEquals(2,requests)
    }
    @Test fun safeRenewalRejectsUnexpectedOrExpiredProofAndPropagatesUnauthorized() {
        val candidate="E".repeat(43)
        fun transport(response:FamilyResponse)=CommercialAuthClient(CommercialAuthTransport{_,_,_->response},{now}).safeRenewalTransport()
        val bad=JSONObject().put("role","parent").put("expiresAt",now.plusSeconds(300).toString()).put("sessionToken",session)
        assertThrows(IllegalArgumentException::class.java){transport(FamilyResponse(200,bad.toString())).status(candidate)}
        val expired=JSONObject().put("role","parent").put("expiresAt",now.toString())
        assertThrows(IllegalArgumentException::class.java){transport(FamilyResponse(200,expired.toString())).status(candidate)}
        val api=transport(FamilyResponse(401,"{}"))
        assertEquals(401,assertThrows(FamilyApiException::class.java){api.status(candidate)}.httpStatus)
    }
    @Test fun deletionRequiresAdultFreshPurposeChallengeAndExplicitConfirmation(){
        val calls=mutableListOf<String>()
        val adult=CommercialFamilySession(FamilyRole.PARENT,session,now.plusSeconds(300))
        val child=CommercialFamilySession(FamilyRole.DEVICE,session,now.plusSeconds(300))
        val api=CommercialAuthClient(CommercialAuthTransport{path,bearer,body->
            calls+=path;assertEquals(session,bearer)
            if(path.endsWith("/challenge")){
                assertEquals(0,JSONObject(body).length())
                FamilyResponse(200,"""{"nonce":"${"E".repeat(43)}","expiresInSeconds":300}""")
            }else{
                assertEquals("fixture-signed-assertion",JSONObject(body).getString("idToken"))
                assertTrue(JSONObject(body).getBoolean("confirm"))
                FamilyResponse(200,"""{"deleted":true}""")
            }
        },{now})
        assertThrows(IllegalArgumentException::class.java){api.deletionChallenge(child)}
        assertThrows(IllegalArgumentException::class.java){api.deleteAccount(adult,"fixture-signed-assertion",false)}
        assertEquals("E".repeat(43),api.deletionChallenge(adult))
        api.deleteAccount(adult,"fixture-signed-assertion",true)
        assertEquals(listOf("/v1/auth/account-delete/challenge","/v1/auth/account-delete"),calls)
        val falseProof=CommercialAuthClient(CommercialAuthTransport{_,_,_->FamilyResponse(200,"""{"deleted":"true"}""")},{now})
        assertThrows(IllegalArgumentException::class.java){falseProof.deleteAccount(adult,"fixture-signed-assertion",true)}
    }
    @Test fun deletionResolutionOnlyAcceptsExactServerStateAndNeverSendsAssertion(){
        val adult=CommercialFamilySession(FamilyRole.PARENT,session,now.plusSeconds(300))
        var body=FamilyResponse(200,"""{"state":"deleted"}""")
        val api=CommercialAuthClient(CommercialAuthTransport{path,bearer,raw->
            assertEquals("/v1/auth/account-delete/status",path);assertEquals(session,bearer)
            assertEquals(1,JSONObject(raw).length());assertEquals("E".repeat(43),JSONObject(raw).getString("nonce"))
            body
        },{now}).accountDeletionTransport()
        assertEquals(DeletionStatus.DELETED,api.resolve(adult,"E".repeat(43)))
        body=FamilyResponse(200,"""{"state":"active"}""");assertEquals(DeletionStatus.ACTIVE,api.resolve(adult,"E".repeat(43)))
        body=FamilyResponse(200,"""{"state":"unknown"}""");assertEquals(DeletionStatus.UNKNOWN,api.resolve(adult,"E".repeat(43)))
        body=FamilyResponse(200,"""{"state":"ok"}""");assertThrows(IllegalStateException::class.java){api.resolve(adult,"E".repeat(43))}
    }
}
