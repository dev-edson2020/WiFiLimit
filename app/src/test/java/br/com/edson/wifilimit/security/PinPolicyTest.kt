package br.com.edson.wifilimit.security

import org.junit.Assert.*
import org.junit.Test

class PinPolicyTest {
    @Test fun sixDigitsAccepted() = assertTrue(PinPolicy.acceptableNew("492815"))
    @Test fun weakAndRepeatedRejected() {
        assertFalse(PinPolicy.acceptableNew("123456"))
        assertFalse(PinPolicy.acceptableNew("654321"))
        assertFalse(PinPolicy.acceptableNew("111111"))
    }
    @Test fun formatStrictAsciiAndLength() {
        listOf("1234","1234567","12 345","１２３４５６","12a456").forEach { assertFalse(PinPolicy.validFormat(it)) }
    }
    @Test fun correctPinMatchesWrongPinDoesNot() {
        val salt = PinPolicy.salt()
        val verifier = PinPolicy.derive("492815", salt)
        assertEquals(32, verifier.size)
        assertTrue(PinPolicy.matches("492815", salt, verifier))
        assertFalse(PinPolicy.matches("492816", salt, verifier))
    }
    @Test fun saltsProduceDifferentVerifiers() {
        assertFalse(PinPolicy.derive("492815", ByteArray(16)).contentEquals(
            PinPolicy.derive("492815", ByteArray(16) { 1 })))
    }
    @Test fun corruptVerifierNeverMatches() {
        assertFalse(PinPolicy.matches("492815", ByteArray(16), ByteArray(0)))
        assertFalse(PinPolicy.matches("492815", ByteArray(8), ByteArray(32)))
    }
    @Test fun fifthFailureLocksForThirtySeconds() {
        var state = Attempts()
        repeat(5) { state = PinThrottle.onFailure(state, 100_000, 20_000, 7) }
        assertEquals(5, state.failures)
        assertEquals(30_000L, PinThrottle.remaining(state, 100_000, 20_000, 7))
        assertEquals(15_000L, PinThrottle.remaining(state, 115_000, 35_000, 7))
    }
    @Test fun sameBootUsesMonotonicClockNotWallClock() {
        val state = Attempts(5, 130_000, 50_000, 7)
        assertEquals(20_000L, PinThrottle.remaining(state, 999_999, 30_000, 7))
    }
    @Test fun rebootUsesPersistedWallDeadline() {
        val state = Attempts(5, 130_000, 50_000, 7)
        assertEquals(10_000L, PinThrottle.remaining(state, 120_000, 500, 8))
    }
    @Test fun expiredLockStartsNewAttemptSeries() {
        val state = Attempts(5, 130_000, 50_000, 7)
        assertEquals(0L, PinThrottle.remaining(state, 130_000, 50_000, 7))
        assertEquals(1, PinThrottle.onFailure(state, 130_000, 50_000, 7).failures)
    }
    @Test fun activeLockDoesNotResetWhenAnotherAttemptArrives() {
        val state = Attempts(5, 130_000, 50_000, 7)
        assertEquals(state, PinThrottle.onFailure(state, 110_000, 30_000, 7))
    }
}
