package br.com.edson.wifilimit.security

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import java.util.Base64
import java.util.UUID

sealed interface PinResult {
    data class Success(val recordId: String) : PinResult
    data class Incorrect(val attemptsLeft: Int) : PinResult
    data class Locked(val seconds: Long) : PinResult
    data object Unavailable : PinResult
}

/** Local only, no plaintext PIN or server. Call crypto operations off the UI thread. */
class ParentPinStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    companion object {
        private const val NAME = "parent_pin_v1"
        private const val SALT = "salt"
        private const val HASH = "verifier"
        private const val RECORD_ID = "record_id"
        private val credentialLock = Any()
        fun hasPin(context: Context): Boolean {
            val p = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            // Incomplete/corrupt credential must not silently unlock controls.
            return p.contains(SALT) || p.contains(HASH) || p.contains(RECORD_ID)
        }
    }

    fun configured(): Boolean = hasPin(app)
    private fun bootCount(): Int = runCatching {
        Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrDefault(-1)

    private fun attempts() = Attempts(prefs.getInt("failures", 0), prefs.getLong("wallDeadline", 0),
        prefs.getLong("elapsedDeadline", 0), prefs.getInt("bootCount", -1))

    private fun putAttempts(edit: SharedPreferences.Editor, value: Attempts) = edit
        .putInt("failures", value.failures).putLong("wallDeadline", value.wallDeadline)
        .putLong("elapsedDeadline", value.elapsedDeadline).putInt("bootCount", value.bootCount)

    fun save(pin: String, expectedRecord: String? = null): String? = synchronized(credentialLock) {
        if (!PinPolicy.acceptableNew(pin)) return@synchronized null
        if (expectedRecord == null && configured()) return@synchronized null
        if (expectedRecord != null && prefs.getString(RECORD_ID, null) != expectedRecord) return@synchronized null
        runCatching {
            val salt = PinPolicy.salt()
            val digest = PinPolicy.derive(pin, salt)
            try {
                val recordId = UUID.randomUUID().toString()
                val committed = putAttempts(prefs.edit().putString(SALT, Base64.getEncoder().encodeToString(salt))
                    .putString(HASH, Base64.getEncoder().encodeToString(digest))
                    .putString(RECORD_ID, recordId), Attempts()).commit()
                if (committed) recordId else null
            } finally { digest.fill(0); salt.fill(0) }
        }.getOrNull()
    }

    fun verify(pin: String): PinResult = synchronized(credentialLock) {
        if (!PinPolicy.validFormat(pin)) return@synchronized PinResult.Unavailable
        runCatching {
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            val boot = bootCount()
            val state = attempts()
            val wait = PinThrottle.remaining(state, nowWall, nowElapsed, boot)
            if (wait > 0) return@synchronized PinResult.Locked((wait + 999) / 1000)
            val recordId = prefs.getString(RECORD_ID, null) ?: return@synchronized PinResult.Unavailable
            val salt = Base64.getDecoder().decode(prefs.getString(SALT, null) ?: return@synchronized PinResult.Unavailable)
            val hash = Base64.getDecoder().decode(prefs.getString(HASH, null) ?: return@synchronized PinResult.Unavailable)
            if (salt.size != 16 || hash.size != 32) return@synchronized PinResult.Unavailable
            val correct = try { PinPolicy.matches(pin, salt, hash) } finally { hash.fill(0); salt.fill(0) }
            if (correct) {
                if (putAttempts(prefs.edit(), Attempts()).commit()) PinResult.Success(recordId) else PinResult.Unavailable
            } else {
                val next = PinThrottle.onFailure(state, nowWall, nowElapsed, boot)
                if (!putAttempts(prefs.edit(), next).commit()) PinResult.Unavailable
                else if (next.failures >= PinThrottle.MAX_FAILURES) PinResult.Locked(PinThrottle.PAUSE_MS / 1000)
                else PinResult.Incorrect(PinThrottle.MAX_FAILURES - next.failures)
            }
        }.getOrDefault(PinResult.Unavailable)
    }

    fun matchesRecord(record: String?): Boolean = synchronized(credentialLock) {
        record != null && prefs.getString(RECORD_ID, null) == record
    }

    // Called only within an authenticated responsible-adult session.
    fun remove(expectedRecord: String): Boolean = synchronized(credentialLock) {
        if (prefs.getString(RECORD_ID, null) != expectedRecord) return@synchronized false
        runCatching { prefs.edit().clear().commit() }.getOrDefault(false)
    }
}
