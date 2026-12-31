package br.com.edson.wifilimit.security

import org.junit.Assert.*
import org.junit.Test

class LocalStopGrantTest {
    @Test fun missingAndWrongTokenCannotAuthorize() {
        var now=100L
        val gate=LocalStopGrant{now}
        assertFalse(gate.consume(null){true})
        val token=gate.issue(PinResult.Success("record-a"))
        assertFalse(gate.consume("wrong"){true})
        assertTrue(gate.consume(token){it=="record-a"})
        assertFalse(gate.consume(token){true})
    }
    @Test fun expiredGrantAndChangedRecordRejected() {
        var now=100L
        val gate=LocalStopGrant{now}
        val expired=gate.issue(PinResult.Success("record-a"))
        now+=15_000
        assertFalse(gate.consume(expired){true})
        val changed=gate.issue(PinResult.Success("record-a"))
        assertFalse(gate.consume(changed){it=="record-b"})
        assertFalse(gate.consume(changed){true})
    }
    @Test fun newerGrantReplacesAndClockRollbackRejected() {
        var now=100L
        val gate=LocalStopGrant{now}
        val old=gate.issue(PinResult.Success("record-a"))
        val new=gate.issue(PinResult.Success("record-a"))
        assertFalse(gate.consume(old){true})
        now=99
        assertFalse(gate.consume(new){true})
    }
}
