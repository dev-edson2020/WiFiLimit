package br.com.edson.wifilimit.family

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import java.time.Instant
import javax.net.ssl.HttpsURLConnection

private val SESSION=Regex("[A-Za-z0-9_-]{43}")
private val AUTH_ROUTES=setOf("/v1/auth/google/challenge","/v1/auth/google","/v1/auth/device/claim","/v1/auth/renew","/v1/auth/renew-safe","/v1/auth/session-status","/v1/auth/logout","/v1/auth/account-delete/challenge","/v1/auth/account-delete","/v1/auth/account-delete/status")

/** Only the server can issue a family session; do not place the raw token in logs or UI. */
class CommercialFamilySession(
    val role:FamilyRole,
    private val token:String,
    val expiresAt:Instant,
    val pendingParentApproval:Boolean=false
) {
    init { require(SESSION.matches(token)) }
    fun tokenForServer()=token
    fun valid(now:Instant=Instant.now())=expiresAt.isAfter(now)
    override fun toString()="CommercialFamilySession(role=$role,expiresAt=$expiresAt)"
}
fun interface CommercialAuthTransport {
    fun post(path:String,bearer:String?,body:String):FamilyResponse
}
class HttpsCommercialAuthTransport(origin:URI):CommercialAuthTransport {
    private val base=origin.also {
        require(it.scheme=="https" && !it.host.isNullOrBlank() &&
            it.rawUserInfo==null && it.rawQuery==null && it.rawFragment==null && it.rawPath in listOf("","/"))
    }
    override fun post(path:String,bearer:String?,body:String):FamilyResponse {
        require(path in AUTH_ROUTES && (bearer==null || SESSION.matches(bearer)))
        val bytes=body.toByteArray(Charsets.UTF_8)
        require(bytes.size<=8192)
        val connection=base.resolve(path).toURL().openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects=false;connection.useCaches=false
            connection.connectTimeout=8_000;connection.readTimeout=8_000
            connection.requestMethod="POST";connection.doOutput=true
            connection.setRequestProperty("Content-Type","application/json")
            connection.setRequestProperty("Accept","application/json")
            connection.setRequestProperty("Cache-Control","no-store")
            if(bearer!=null)connection.setRequestProperty("Authorization","Bearer $bearer")
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            val status=connection.responseCode
            if(status in 300..399)throw FamilyApiException(status,"redirect_rejected")
            if(connection.contentType?.substringBefore(';')?.trim()?.equals("application/json",true)!=true)
                throw FamilyApiException(status,"invalid_response")
            val input=if(status in 200..299)connection.inputStream else connection.errorStream
            if(input==null)throw FamilyApiException(status,"invalid_response")
            val result=input.use {
                val out=ByteArrayOutputStream()
                val buffer=ByteArray(4096)
                while(true) {
                    val n=it.read(buffer);if(n<0)break
                    if(out.size()+n>16_384)throw FamilyApiException(status,"response_limit")
                    out.write(buffer,0,n)
                }
                out.toString(Charsets.UTF_8.name())
            }
            return FamilyResponse(status,result)
        } finally { connection.disconnect() }
    }
}
class CommercialAuthClient(private val transport:CommercialAuthTransport,private val clock:()->Instant={Instant.now()}) {
    private fun call(path:String,json:JSONObject,bearer:String?=null):JSONObject {
        require(path in AUTH_ROUTES)
        val response=try {transport.post(path,bearer,json.toString())}
        catch(e:FamilyApiException){throw e}
        catch(_:Exception){throw FamilyApiException(0,"connection_unavailable")}
        if(response.status !in 200..299) throw FamilyApiException(response.status,
            when(response.status){401->"authentication_required";409->"invite_invalid";429->"rate_limited";else->"authentication_unavailable"})
        return try { JSONObject(response.json) }
        catch(_:Exception){throw FamilyApiException(response.status,"invalid_response")}
    }
    fun challenge():String {
        val json=call("/v1/auth/google/challenge",JSONObject())
        val nonce=json.getString("nonce")
        require(SESSION.matches(nonce) && json.getInt("expiresInSeconds")==300)
        return nonce
    }
    fun google(idToken:String,consent:Boolean):CommercialFamilySession {
        require(consent && idToken.length in 1..8192)
        return decode(call("/v1/auth/google",JSONObject().put("idToken",idToken).put("consent",true)),FamilyRole.PARENT,false)
    }
    fun claim(qr:PairingInput,consent:Boolean):CommercialFamilySession {
        require(consent)
        return decode(call("/v1/auth/device/claim",JSONObject().put("inviteId",qr.id.toString())
            .put("token",qr.secretForClaim()).put("consent",true)),FamilyRole.DEVICE,true)
    }
    fun renew(previous:CommercialFamilySession):CommercialFamilySession {
        require(previous.valid(clock()))
        return decode(call("/v1/auth/renew",JSONObject(),previous.tokenForServer()),previous.role,false)
    }
    /** The journal supplies an already persisted candidate. No second token is
     * accepted from the response, and no redirect can disclose credentials. */
    internal fun safeRenewalTransport():SafeRenewalTransport=object:SafeRenewalTransport {
        override fun renew(old:String,candidate:String):RenewalProof {
            val prior=PendingRenewal(old).tokenForServer()
            require(PendingRenewal(candidate).tokenForServer()!=prior)
            return decodeProof(call("/v1/auth/renew-safe",JSONObject().put("candidate",candidate),prior))
        }
        override fun status(candidate:String):RenewalProof {
            val persisted=PendingRenewal(candidate).tokenForServer()
            return decodeProof(call("/v1/auth/session-status",JSONObject(),persisted))
        }
    }
    private fun decodeProof(json:JSONObject):RenewalProof {
        require(json.length()==2 && json.has("role") && json.has("expiresAt"))
        val role=FamilyRole.valueOf(json.getString("role").uppercase(java.util.Locale.ROOT))
        val expires=Instant.parse(json.getString("expiresAt"))
        val now=clock()
        require(expires.isAfter(now) && !expires.isAfter(now.plusSeconds(2592060)))
        return RenewalProof(role,expires)
    }
    /** Distinct purpose-bound challenge, never a regular Google login nonce. */
    fun deletionChallenge(session:CommercialFamilySession):String {
        require(session.role==FamilyRole.PARENT&&session.valid(clock()))
        val reply=call("/v1/auth/account-delete/challenge",JSONObject(),session.tokenForServer())
        require(reply.length()==2&&reply.getInt("expiresInSeconds")==300)
        return PendingRenewal(reply.getString("nonce")).tokenForServer()
    }
    /** May repeat only the same verified Google assertion after a lost response. */
    fun deleteAccount(session:CommercialFamilySession,idToken:String,confirm:Boolean) {
        require(session.role==FamilyRole.PARENT&&confirm&&idToken.length in 1..8192)
        val reply=call("/v1/auth/account-delete",JSONObject().put("idToken",idToken).put("confirm",true),session.tokenForServer())
        require(reply.length()==1&&reply.opt("deleted")==true)
    }
    internal fun accountDeletionTransport():AccountDeletionTransport=object:AccountDeletionTransport{
        override fun request(session:CommercialFamilySession,assertion:String)=deleteAccount(session,assertion,true)
        override fun resolve(session:CommercialFamilySession,nonce:String):DeletionStatus{
            require(session.role==FamilyRole.PARENT)
            val reply=call("/v1/auth/account-delete/status",JSONObject().put("nonce",PendingRenewal(nonce).tokenForServer()),session.tokenForServer())
            require(reply.length()==1)
            return when(reply.getString("state")){
                "deleted"->DeletionStatus.DELETED
                "active"->DeletionStatus.ACTIVE
                "unknown"->DeletionStatus.UNKNOWN
                else->error("Unrecognized deletion status")
            }
        }
    }
    fun logout(session:CommercialFamilySession) {
        logoutToken(session.tokenForServer())
    }
    internal fun logoutToken(token:String) {
        require(SESSION.matches(token))
        require(call("/v1/auth/logout",JSONObject(),token).getBoolean("revoked"))
    }
    private fun decode(json:JSONObject,expected:FamilyRole,pending:Boolean):CommercialFamilySession {
        val role=FamilyRole.valueOf(json.getString("role").uppercase(java.util.Locale.ROOT))
        require(role==expected && json.getInt("expiresInSeconds") in 1..2592000)
        if(pending)require(json.getBoolean("pendingParentApproval"))
        return CommercialFamilySession(role,json.getString("sessionToken"),clock().plusSeconds(json.getLong("expiresInSeconds")),pending)
    }
}
