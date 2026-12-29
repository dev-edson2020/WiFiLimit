package br.com.edson.wifilimit.router;

import java.util.Objects;

/** Process-only permission to reuse the isolated router cookie jar.
 * A successful rules read is required; neither credentials nor cookie bytes live here.
 * A new Android logical network, a different known AP, timeout, or explicit sign-out
 * invalidates the lease. After process death there is no lease: clear cookies first.
 */
final class RouterSessionLease {
    private static final long MAX_IDLE_MS = 30 * 60_000L;
    private long handle = -1, confirmedAt = -1;
    private String wifiIdentity;

    synchronized void confirm(long networkHandle, String identity, long now) {
        if (networkHandle <= 0 || now < 0) { clear(); return; }
        handle = networkHandle;
        wifiIdentity = identity;
        confirmedAt = now;
    }
    synchronized boolean matches(long networkHandle, String identity, long now) {
        return handle > 0 && handle == networkHandle && confirmedAt >= 0 &&
            now >= confirmedAt && now - confirmedAt <= MAX_IDLE_MS &&
            Objects.equals(wifiIdentity, identity);
    }
    synchronized void clear() {
        handle = confirmedAt = -1;
        wifiIdentity = null;
    }
}
