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
}
