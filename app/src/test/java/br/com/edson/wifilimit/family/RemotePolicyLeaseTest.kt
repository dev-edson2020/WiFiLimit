package br.com.edson.wifilimit.family

import org.junit.Assert.*
import org.junit.Test

class RemotePolicyLeaseTest {
    private val day = 86_400_000L
    @Test fun noProofNoEnforcement() {
        assertFalse(RemotePolicyLease().validAt(0))
        assertFalse(RemotePolicyLease().validAt(day))
    }
    @Test fun exactApprovedDeadline() {
        val lease = RemotePolicyLease().renewed(10)
        assertTrue(lease.validAt(10))
        assertTrue(lease.validAt(10 + day - 1))
        assertFalse(lease.validAt(10 + day))
        assertFalse(lease.validAt(10 + day + 1))
    }
    @Test fun newAuthenticatedProofRenewsWindow() {
        val lease = RemotePolicyLease().renewed(10).renewed(day + 20)
        assertTrue(lease.validAt(day + 20 + day - 1))
        assertFalse(lease.validAt(day + 20 + day))
    }
    @Test fun monotonicRollbackFailsOpen() {
        val lease = RemotePolicyLease().renewed(100)
        assertFalse(lease.validAt(99))
        assertFalse(lease.validAt(-1))
    }
    @Test fun noOverflowAtLongMaxValue() {
        val lease = RemotePolicyLease().renewed(Long.MAX_VALUE - 1)
        assertTrue(lease.validAt(Long.MAX_VALUE))
        assertFalse(lease.validAt(0))
    }
}
