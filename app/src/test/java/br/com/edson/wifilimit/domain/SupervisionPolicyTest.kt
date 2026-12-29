package br.com.edson.wifilimit.domain

import org.junit.Assert.*
import org.junit.Test

class SupervisionPolicyTest {
    @Test fun supervisionRequiresPinAndSpecificAuthorization() {
        assertFalse(SupervisionPolicy.mayChangeMode(true,false,true))
        assertFalse(SupervisionPolicy.mayChangeMode(true,true,false))
        assertTrue(SupervisionPolicy.mayChangeMode(true,true,true))
    }
    @Test fun exitWithConfiguredPinRequiresAuthorization() {
        assertFalse(SupervisionPolicy.mayChangeMode(false,true,false))
        assertTrue(SupervisionPolicy.mayChangeMode(false,true,true))
        assertTrue(SupervisionPolicy.mayChangeMode(false,false,false))
    }
    @Test fun savedModeRestoresOnlyWithPinStillPresent() {
        assertTrue(SupervisionPolicy.restore(true,true))
        assertFalse(SupervisionPolicy.restore(true,false))
        assertFalse(SupervisionPolicy.restore(false,true))
    }
    @Test fun warningAppearsOnlyWhenActiveAndWithinFiveMinutes() {
        assertFalse(TimeNotice.lowTime(false,false,300_000L))
        assertFalse(TimeNotice.lowTime(true,true,300_000L))
        assertFalse(TimeNotice.lowTime(true,false,300_001L))
        assertTrue(TimeNotice.lowTime(true,false,300_000L))
        assertTrue(TimeNotice.lowTime(true,false,1L))
        assertFalse(TimeNotice.lowTime(true,false,0L))
    }
    @Test fun remainingMinutesRoundUpAndAreBounded() {
        assertEquals(1L,TimeNotice.minutesRemaining(1))
        assertEquals(1L,TimeNotice.minutesRemaining(60_000L))
        assertEquals(2L,TimeNotice.minutesRemaining(60_001L))
        assertEquals(0L,TimeNotice.minutesRemaining(-1))
        assertEquals(1440L, TimeNotice.minutesRemaining(Long.MAX_VALUE))
    }
}
