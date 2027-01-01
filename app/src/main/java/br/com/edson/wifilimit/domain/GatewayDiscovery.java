package br.com.edson.wifilimit.domain;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** The router address comes from Android's active default route, not a guessed IP.
 * This is discovery only; a matching firmware adapter and the platform's
 * transport policy are separate prerequisites to opening the router.
 */
public final class GatewayDiscovery {
    private GatewayDiscovery() {}
    public static boolean privateIpv4(String address) {
        if(address==null) return false;
        String[] pieces=address.split("\\.",-1);
        if(pieces.length!=4) return false;
        int[] values=new int[4];
        for(int i=0;i<4;i++){
            // Canonical dotted decimal only; reject ambiguous leading zero/octal.
            if(!pieces[i].matches("0|[1-9][0-9]{0,2}")) return false;
            values[i]=Integer.parseInt(pieces[i]);
            if(values[i]>255) return false;
        }
        return values[0]==10 || (values[0]==172 && values[1]>=16 && values[1]<=31) ||
            (values[0]==192 && values[1]==168);
    }
    public static String uniquePrivateIpv4(Collection<String> defaults) {
        if(defaults==null || defaults.isEmpty()) return null;
        Set<String> unique=new HashSet<>(defaults);
        if(unique.size()!=1) return null;
        String value=unique.iterator().next();
        return privateIpv4(value)?value:null;
    }
}
