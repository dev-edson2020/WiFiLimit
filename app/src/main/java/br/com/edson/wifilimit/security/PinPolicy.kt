package br.com.edson.wifilimit.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinPolicy {
    const val LENGTH = 6
    const val ITERATIONS = 210_000
    private val simple = setOf("012345", "123456", "234567", "345678", "456789", "987654", "876543", "765432", "654321")
    fun validFormat(pin: String): Boolean = pin.length == LENGTH && pin.all { it in '0'..'9' }
    fun acceptableNew(pin: String): Boolean = validFormat(pin) && pin.toSet().size > 1 && pin !in simple

    fun salt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }
    fun derive(pin: String, salt: ByteArray): ByteArray {
        require(validFormat(pin) && salt.size == 16)
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
    fun matches(pin: String, salt: ByteArray, expected: ByteArray): Boolean {
        if (!validFormat(pin) || salt.size != 16 || expected.size != 32) return false
        val derived = derive(pin, salt)
        return try { MessageDigest.isEqual(expected, derived) } finally { derived.fill(0) }
    }
}

data class Attempts(
    val failures: Int = 0,
    val wallDeadline: Long = 0,
    val elapsedDeadline: Long = 0,
    val bootCount: Int = -1,
)

object PinThrottle {
    const val MAX_FAILURES = 5
    const val PAUSE_MS = 30_000L

    fun remaining(state: Attempts, nowWall: Long, nowElapsed: Long, bootCount: Int): Long {
        if (state.failures < MAX_FAILURES) return 0
        val remaining = if (state.bootCount >= 0 && state.bootCount == bootCount)
            state.elapsedDeadline - nowElapsed else state.wallDeadline - nowWall
        return remaining.coerceIn(0, PAUSE_MS)
    }

    fun onFailure(state: Attempts, nowWall: Long, nowElapsed: Long, bootCount: Int): Attempts {
        if (remaining(state, nowWall, nowElapsed, bootCount) > 0) return state
        val count = if (state.failures >= MAX_FAILURES) 1 else state.failures.coerceAtLeast(0) + 1
        return if (count >= MAX_FAILURES) Attempts(MAX_FAILURES, nowWall + PAUSE_MS, nowElapsed + PAUSE_MS, bootCount)
            else Attempts(count)
    }
}
