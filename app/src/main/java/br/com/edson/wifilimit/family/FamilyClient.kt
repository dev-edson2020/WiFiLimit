package br.com.edson.wifilimit.family

import br.com.edson.wifilimit.domain.WeeklySchedule
import br.com.edson.wifilimit.domain.family.PairingSecret
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

/** Derived by the server from the authenticated account, not from request JSON. */
enum class FamilyRole { PARENT, DEVICE }
enum class DeviceStatus { INACTIVE, COUNTING, BLOCKED, PAUSED, ERROR }
data class ChildProfile(val id: UUID, val name: String)
data class DevicePolicy(
    val revision: Long,
    val limitMinutes: Int,
    val schedule: WeeklySchedule,
    val manualPause: Boolean,
    val bonus: DailyBonus? = null,
) {
    init { require(revision > 0 && limitMinutes in 1..1440) }
}
data class DeviceReport(val revision: Long, val usedSeconds: Int, val status: DeviceStatus, val reportedAt: Instant) {
    init { require(revision >= 0 && usedSeconds in 0..86400) }
}
data class LinkedDevice(
    val id: UUID,
    val role: FamilyRole,
    val childId: UUID?,
    val policy: DevicePolicy?,
    val report: DeviceReport?,
    val bonusCapable: Boolean = false,
    val eligibleDay: LocalDate? = null,
    val serverTime: Instant? = null,
)
class PairingTicket(val id: UUID, private val token: String, val expiresInSeconds: Int, val shortCode: String? = null) {
    init { require(PairingSecret.acceptable(token) && expiresInSeconds == 300) }
    fun secretForTransfer(): String = token
    override fun toString() = "PairingTicket(id=$id, expiresInSeconds=$expiresInSeconds)"
}
class FamilyApiException(val httpStatus: Int, val reason: String) : Exception(reason)
data class FamilyResponse(val status: Int, val json: String) {
    override fun toString() = "FamilyResponse(status=$status)"
}

/** A transport is injected in tests; production must use a dedicated HTTPS origin.
 * Do not pass an app-wide or service-role key as the user's session. */
fun interface FamilyTransport {
    fun exchange(path: String, accessToken: String, body: String?): FamilyResponse
}

/** Intentionally not wired into the local APK. No INTERNET permission or
 * endpoint is added by this reference client. Call only on an IO dispatcher. */
class HttpsFamilyTransport(origin: URI) : FamilyTransport {
    private val base: URI = origin.also {
        require(it.scheme.equals("https", ignoreCase = true) && !it.host.isNullOrBlank() &&
            it.rawUserInfo == null && it.rawQuery == null && it.rawFragment == null &&
            it.rawPath in listOf("", "/")) { "Dedicated HTTPS origin required" }
    }
    override fun exchange(path: String, accessToken: String, body: String?): FamilyResponse {
        require(path in PATHS && validAccessToken(accessToken))
        val connection = base.resolve(path).toURL().openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.requestMethod = if (body == null) "GET" else "POST"
            connection.setRequestProperty("Authorization", "Bearer " + accessToken)
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-store")
            if (body != null) {
                val data = body.toByteArray(Charsets.UTF_8)
                require(data.size <= 8192)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(data.size)
                connection.outputStream.use { it.write(data) }
            }
            val status = connection.responseCode
            if (status in 300..399) throw FamilyApiException(status, "redirect_rejected")
            val type = connection.contentType?.substringBefore(';')?.trim()
            if (!type.equals("application/json", ignoreCase = true)) throw FamilyApiException(status, "invalid_response")
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            if (stream == null) throw FamilyApiException(status, "invalid_response")
            val bytes = stream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > 262_144) throw FamilyApiException(status, "response_limit")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            return FamilyResponse(status, bytes.toString(Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }
}

private val PATHS = setOf(
    "/v1/register", "/v1/children", "/v1/children/create", "/v1/children/rename", "/v1/children/assign",
    "/v1/pairing/invite", "/v1/pairing/claim", "/v1/pairing/claim-code", "/v1/pairing/approve", "/v1/pairing/revoke",
    "/v1/links", "/v1/links/revoke", "/v1/policy", "/v1/report", "/v1/bonus", "/v1/report-clock",
)
private fun validAccessToken(token: String) =
    token.isNotEmpty() && token.length <= 8185 && token.all { it in '!'..'~' }
private fun validName(name: String) =
    name.length in 1..48 && name == name.trim() && name.none { it.code in 0..31 || it.code in 127..159 }
private fun json(vararg pairs: Pair<String, Any>): JSONObject =
    JSONObject().apply { pairs.forEach { (key, value) -> put(key, value) } }
private fun JSONObject.text(key: String): String = get(key) as? String ?: error("text")
private fun JSONObject.flag(key: String): Boolean = get(key) as? Boolean ?: error("boolean")
private fun JSONObject.intExact(key: String): Int {
    val number = get(key)
    require(number is Int || number is Long)
    val value = (number as Number).toLong()
    require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())
    return value.toInt()
}
private fun JSONObject.uuid(key: String): UUID {
    val raw = text(key)
    val id = UUID.fromString(raw)
    require(id.toString().equals(raw, ignoreCase = true))
    return id
}
private fun JSONObject.decimal(key: String): Long {
    val value = text(key)
    require(Regex("0|[1-9][0-9]{0,18}").matches(value))
    return value.toLong()
}
private inline fun <T> JSONObject.nullOr(key: String, block: () -> T): T? {
    require(has(key))
    return if (isNull(key)) null else block()
}
private fun JSONArray.objects(): List<JSONObject> {
    require(length() <= 50)
    return (0 until length()).map { getJSONObject(it) }
}
private fun JSONObject.policy(): DevicePolicy? = nullOr("revision") {
    DevicePolicy(decimal("revision"), intExact("limit_minutes"),
        WeeklySchedule(flag("schedule_enabled"), intExact("day_mask"), intExact("start_minute"), intExact("end_minute")),
        flag("manual_pause"), if (optBoolean("bonus_capable") && intExact("bonus_minutes") != 0)
            DailyBonus(intExact("bonus_minutes"), LocalDate.parse(text("bonus_date")),
                ZoneId.of(text("grant_zone")), Instant.parse(text("bonus_until"))) else null)
}
private fun JSONObject.report(): DeviceReport? = nullOr("applied_revision") {
    DeviceReport(decimal("applied_revision"), intExact("used_seconds"), DeviceStatus.valueOf(text("status").uppercase(java.util.Locale.ROOT)),
        Instant.parse(text("reported_at")))
}

/** Real protocol adapter for a future authenticated session. No simulated
 * successes, no offline write queue for privileged parent commands. */
class FamilyClient(private val transport: FamilyTransport, private val releaseProbe: (() -> Boolean)?, private val sessionToken: () -> String?) {
    constructor(transport:FamilyTransport,sessionToken:()->String?):this(transport,null,sessionToken)
    private fun <T> request(path: String, body: JSONObject? = null, decode: (JSONObject) -> T): T {
        require(path in PATHS)
        val supplied=try {sessionToken()} catch(e:FamilyApiException){throw e} catch(_:Exception){null}
        val token = supplied?.takeIf(::validAccessToken) ?: throw FamilyApiException(401, "authentication_required")
        val response = try { transport.exchange(path, token, body?.toString()) }
        catch (e: FamilyApiException) { throw e }
        catch (_: Exception) { throw FamilyApiException(0, "connection_unavailable") }
        if (response.status !in 200..299) {
            // Do not reflect arbitrary server/body content in errors or logs.
            val code = when (response.status) {
                401 -> "authentication_required"
                403 -> "not_authorized"
                404 -> "not_found"
                409 -> "conflict"
                429 -> "rate_limited"
                in 300..399 -> "redirect_rejected"
                else -> "server_error"
            }
            throw FamilyApiException(response.status, code)
        }
        return try { decode(JSONObject(response.json)) }
        catch (_: Exception) { throw FamilyApiException(response.status, "invalid_response") }
    }
    fun register(consent: Boolean): FamilyRole {
        require(consent)
        return request("/v1/register", json("consent" to true, "noticeVersion" to "family-alpha-v1")) {
            require(it.flag("registered"))
            FamilyRole.valueOf(it.text("role").uppercase(java.util.Locale.ROOT))
        }
    }
    fun children(): List<ChildProfile> = request("/v1/children") { result ->
        result.getJSONArray("children").objects().map { ChildProfile(it.uuid("child_id"), it.text("display_name").also { name -> require(validName(name)) }) }
            .also { require(it.map(ChildProfile::id).toSet().size == it.size) }
    }
    fun createChild(name: String): ChildProfile {
        require(validName(name))
        return request("/v1/children/create", json("displayName" to name)) {
            require(it.text("displayName") == name)
            ChildProfile(it.uuid("childId"), name)
        }
    }
    fun renameChild(childId: UUID, name: String) {
        require(validName(name))
        request("/v1/children/rename", json("childId" to childId.toString(), "displayName" to name)) { require(it.flag("updated")) }
    }
    fun assignChild(childId: UUID, linkId: UUID) =
        request("/v1/children/assign", json("childId" to childId.toString(), "linkId" to linkId.toString())) { require(it.flag("assigned")) }
    fun issueInvite(): PairingTicket = request("/v1/pairing/invite", JSONObject()) {
        PairingTicket(it.uuid("inviteId"), it.text("token"), it.intExact("expiresInSeconds"),
            if (it.has("code")) it.text("code").also { value -> require(value.matches(Regex("[0-9]{6}"))) } else null)
    }
    fun claimShort(code: String, consent: Boolean) {
        require(consent && code.matches(Regex("[0-9]{6}")))
        request("/v1/pairing/claim-code", json("code" to code, "consent" to true)) {
            require(it.text("state") == "claimed" && it.flag("pendingParentApproval"))
        }
    }
    fun claimInvite(inviteId: UUID, token: String, consent: Boolean) {
        require(consent && PairingSecret.acceptable(token))
        request("/v1/pairing/claim", json("inviteId" to inviteId.toString(), "token" to token, "consent" to true)) {
            require(it.text("state") == "claimed" && it.flag("pendingParentApproval"))
        }
    }
    fun approveInvite(inviteId: UUID): UUID =
        request("/v1/pairing/approve", json("inviteId" to inviteId.toString())) {
            require(it.text("state") == "approved"); it.uuid("linkId")
        }
    fun revokeInvite(inviteId: UUID) =
        request("/v1/pairing/revoke", json("inviteId" to inviteId.toString())) { require(it.flag("revoked")) }
    fun revokeLink(linkId: UUID) =
        request("/v1/links/revoke", json("linkId" to linkId.toString())) { require(it.flag("revoked")) }
    fun links(): List<LinkedDevice> = try { readLinks() } catch(e:FamilyApiException) {
        if(e.httpStatus==401&&runCatching { releaseProbe?.invoke()==true }.getOrDefault(false))emptyList()
        else throw e
    }
    private fun readLinks(): List<LinkedDevice> = request("/v1/links") { result ->
        result.getJSONArray("links").objects().map { link ->
            val role = FamilyRole.valueOf(link.text("role").uppercase(java.util.Locale.ROOT))
            val child = link.nullOr("child_id") { link.uuid("child_id") }
            require(role == FamilyRole.PARENT || child == null)
            val capable = link.optBoolean("bonus_capable")
            LinkedDevice(link.uuid("link_id"), role, child, link.policy(), link.report(), capable,
                if (capable && !link.isNull("eligible_day")) LocalDate.parse(link.text("eligible_day")) else null,
                if (link.has("server_time") && !link.isNull("server_time")) Instant.parse(link.text("server_time"))
                else if (capable) error("missing server time") else null)
        }.also { require(it.map(LinkedDevice::id).toSet().size == it.size) }
    }
    /** Returns a published revision, NOT confirmation by the child's device. */
    fun publishPolicy(linkId: UUID, expectedRevision: Long, limitMinutes: Int, schedule: WeeklySchedule, manualPause: Boolean): Long {
        require(expectedRevision in 0 until Long.MAX_VALUE && limitMinutes in 1..1440)
        return request("/v1/policy", json("linkId" to linkId.toString(), "expectedRevision" to expectedRevision.toString(),
            "limitMinutes" to limitMinutes, "scheduleEnabled" to schedule.enabled, "dayMask" to schedule.daysMask,
            "startMinute" to schedule.startMinute, "endMinute" to schedule.endMinute, "manualPause" to manualPause)) {
            require(it.text("status") == "pending_device_confirmation")
            it.decimal("revision").also { revision -> require(revision == expectedRevision + 1) }
        }
    }
    fun grantToday(link: LinkedDevice, minutes: Int, requestId: UUID): Long {
        val revision = requireNotNull(link.policy).revision
        require(link.role == FamilyRole.PARENT && link.bonusCapable && minutes in listOf(15,30,60))
        require(link.report?.revision == revision)
        return request("/v1/bonus", json("linkId" to link.id.toString(), "expectedRevision" to revision.toString(),
            "minutes" to minutes, "day" to requireNotNull(link.eligibleDay).toString(), "requestId" to requestId.toString())) {
            require(it.text("status") == "pending_device_confirmation")
            it.decimal("revision").also { next -> require(next == revision + 1) }
        }
    }

    /** Must be called only from a real locally confirmed monitor snapshot. */
    fun reportStatus(linkId: UUID, appliedRevision: Long, reportSeq: Long, usedSeconds: Int, status: DeviceStatus, extra: Int? = null) {
        require(appliedRevision >= 0 && reportSeq > 0 && usedSeconds in 0..86400)
        val body = json("linkId" to linkId.toString(), "appliedRevision" to appliedRevision.toString(),
            "reportSeq" to reportSeq.toString(), "usedSeconds" to usedSeconds,
            "status" to status.name.lowercase(java.util.Locale.ROOT))
        if (extra != null) {
            val zone = ZoneId.systemDefault()
            body.put("zone", zone.id).put("day", LocalDate.now(zone).toString()).put("extraMinutes", extra)
        }
        request(if (extra == null) "/v1/report" else "/v1/report-clock", body) { require(it.flag("accepted")) }
    }
}
