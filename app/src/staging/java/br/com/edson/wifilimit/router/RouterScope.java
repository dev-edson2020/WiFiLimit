package br.com.edson.wifilimit.router;

import java.net.URI;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Explicit candidates from validated legacy local HTTP configurations.
 * No discovery by probing other LAN hosts: the Activity must pin the unique
 * IPv4 default gateway of the actual Wi-Fi network. Firmware proof is separate.
 */
public final class RouterScope {
    static final String GATEWAY = "192.168.1.1";
    static final String HOME = "http://" + GATEWAY + "/";
    private static final String TP_DEFAULT = "192.168.0.1";
    public static boolean supportsCandidate(String gateway) {
        return GATEWAY.equals(gateway) || TP_DEFAULT.equals(gateway);
    }
    static String chooseGateway(Collection<String> defaultIpv4s) {
        if (defaultIpv4s == null || defaultIpv4s.isEmpty()) return null;
        Set<String> unique = new HashSet<>(defaultIpv4s);
        if (unique.size()!=1) return null; // don't choose between two routers
        String value=unique.iterator().next();
        return supportsCandidate(value)?value:null;
    }
    static String home(String selected) {
        return supportsCandidate(selected)?"http://"+selected+"/":null;
    }
    static boolean allowed(String raw) { return allowed(raw,GATEWAY); }
    static boolean allowed(String raw, String selected) {
        String home=home(selected);
        if (home==null || raw==null || !raw.startsWith(home)) return false;
        try {
            URI u=URI.create(raw);
            return "http".equals(u.getScheme()) && selected.equals(u.getHost()) &&
                selected.equals(u.getRawAuthority()) && u.getUserInfo()==null && u.getPort()==-1;
        } catch (IllegalArgumentException e) { return false; }
    }
    static String leaseIdentity(String selected,String wifiId) {
        return supportsCandidate(selected)?selected+"|"+(wifiId==null?"":wifiId):null;
    }
}
