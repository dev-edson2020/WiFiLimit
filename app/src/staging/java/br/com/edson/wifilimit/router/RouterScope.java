package br.com.edson.wifilimit.router;

import java.net.URI;
import java.util.Collection;
import br.com.edson.wifilimit.domain.GatewayDiscovery;

/** The selected trusted route may have any private IPv4 address. Opening legacy
 * HTTP also requires the actual Android transport policy. Do not guess a router
 * address or infer a supported brand from the IP.
 */
public final class RouterScope {
    // Preserve previously stored credential key format only, not a network limit.
    static final String LEGACY_VAULT_GATEWAY = "192.168.1.1";
    public static boolean supportsCandidate(String gateway,boolean platformAllowsLegacyHttp) {
        return platformAllowsLegacyHttp && GatewayDiscovery.privateIpv4(gateway);
    }
    static String chooseGateway(Collection<String> defaultIpv4s) {
        return GatewayDiscovery.uniquePrivateIpv4(defaultIpv4s);
    }
    static String home(String selected) {
        return GatewayDiscovery.privateIpv4(selected)?"http://"+selected+"/":null;
    }
    static boolean allowed(String raw, String selected) {
        String home=home(selected);
        if(home==null || raw==null || !raw.startsWith(home)) return false;
        try {
            URI u=URI.create(raw);
            return "http".equals(u.getScheme()) && selected.equals(u.getHost()) &&
                selected.equals(u.getRawAuthority()) && u.getUserInfo()==null && u.getPort()==-1;
        } catch (IllegalArgumentException e) { return false; }
    }
    static String leaseIdentity(String selected,String wifiId) {
        return GatewayDiscovery.privateIpv4(selected)?selected+"|"+(wifiId==null?"":wifiId):null;
    }
}
