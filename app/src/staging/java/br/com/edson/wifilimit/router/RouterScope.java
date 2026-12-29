package br.com.edson.wifilimit.router;

import java.net.URI;

/** Gate the first adapter to its explicitly supported local address. Gateway
 * detection remains generic; firmware is verified by the adapter after login. */
public final class RouterScope {
    static final String GATEWAY = "192.168.1.1";
    static final String HOME = "http://" + GATEWAY + "/";
    public static boolean supportsCandidate(String gateway) { return GATEWAY.equals(gateway); }
    static boolean allowed(String raw) {
        if (raw == null || !raw.startsWith(HOME)) return false;
        try {
            URI u = URI.create(raw);
            return "http".equals(u.getScheme()) && GATEWAY.equals(u.getHost()) &&
                GATEWAY.equals(u.getRawAuthority()) && u.getUserInfo() == null && u.getPort() == -1;
        } catch (IllegalArgumentException e) { return false; }
    }
}
