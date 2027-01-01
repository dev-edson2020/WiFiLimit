package br.com.edson.wifilimit.router;

import org.json.JSONArray;
import org.json.JSONObject;

/** Reduces an observation to non-identifying evidence. No lease, address or client
 * is retained here. A DHCP correlation cannot attest independent control. */
final class TpLinkPreflight {
    final String reason;
    final int linked, candidates;
    final boolean controllerCorrelated;
    private TpLinkPreflight(String reason,int linked,int candidates,boolean controllerCorrelated) {
        this.reason=reason;
        this.linked=linked;
        this.candidates=candidates;
        this.controllerCorrelated=controllerCorrelated;
    }

    // Display hint only. An empty list or the Internet ACL cannot establish this.
    static boolean filterOff(JSONObject result) {
        RouterAdapters.Profile profile=RouterAdapters.resolve(result.optString("tipo"),
            result.optString("hardware"), result.optString("firmware"));
        JSONObject evidence=result.optJSONObject("evidence");
        JSONObject filter=evidence==null?null:evidence.optJSONObject("wifiFilter");
        return profile!=null && profile.supports(RouterAdapters.Feature.ACL_INSPECTION) &&
            Boolean.TRUE.equals(result.opt("identidadeConfirmada")) && filter!=null &&
            "disabled".equals(filter.opt("selection")) &&
            ("deny".equals(filter.opt("policy")) || "allow".equals(filter.opt("policy")));
    }

    static TpLinkPreflight inspect(JSONObject result,String localAddress) {
        JSONObject evidence=result.optJSONObject("evidence");
        JSONArray clients=result.optJSONArray("clientes");
        RouterAdapters.Profile profile=RouterAdapters.resolve(result.optString("tipo"),
            result.optString("hardware"),result.optString("firmware"));
        if(profile==null || !profile.supports(RouterAdapters.Feature.ACL_INSPECTION) ||
            !result.optBoolean("identidadeConfirmada") || evidence==null || clients==null)
            return new TpLinkPreflight("incomplete",0,0,false);
        int matches=0,linked=0,candidates=0;
        boolean correlated=false;
        JSONArray rows=evidence.optJSONArray("candidates");
        for(int i=0;i<clients.length();i++){
            JSONObject c=clients.optJSONObject(i);
            if(c==null) return new TpLinkPreflight("incomplete",0,0,false);
            boolean associated="Wi-Fi · associado".equals(c.optString("rede"));
            boolean local=localAddress!=null && !localAddress.isEmpty() && localAddress.equals(c.optString("ip"));
            if(local){matches++;correlated=associated;}
            if(associated && !c.optString("ip").isEmpty()){
                linked++;
                if(!local && rows!=null && rows.optBoolean(i,false))candidates++;
            }
        }
        correlated=correlated && matches==1 && evidence.optBoolean("uniqueLeases");
        String policy=result.optString("acl");
        boolean off="off".equals(policy);
        int visible=result.optInt("visibleRules",-1);
        String reason;
        if("deny".equals(policy) || (off && !result.optBoolean("defaultAllow"))) reason="policy";
        else if((!off && !"allow".equals(policy)) || visible<0 || evidence.optInt("visibleHosts",-1)<0) reason="incomplete";
        else if(!result.optBoolean("defaultAllow")) reason="policy";
        else if(off && visible>0) reason="saved-rules";
        else if(!evidence.optBoolean("uniqueLeases") || evidence.optInt("associated",-1)<0) reason="association";
        else if(!correlated) reason="controller";
        else if(linked<2) reason="target";
        else if(!singlePage(evidence,"dhcp",rows==null?-1:rows.length()) ||
                !singlePage(evidence,"wlan",evidence.optInt("associated",-1)) ||
                !singlePage(evidence,"hosts",evidence.optInt("visibleHosts",-1)) ||
                !singlePage(evidence,"rules",visible)) reason="pagination";
        else if(!off && (visible!=evidence.optInt("candidateCount",-1) || candidates!=visible || candidates==0)) reason="ownership";
        // Even four consistent counters are observations only. No attested
        // second controller or physical direction proof exists on this build.
        else reason="independent-control";
        return new TpLinkPreflight(reason,linked,correlated?candidates:0,correlated);
    }
    static boolean ownsWait(RouterAdapters.Profile profile,String scan,int phase) {
        return profile!=null && profile.supports(RouterAdapters.Feature.ACL_INSPECTION) &&
            scan!=null && phase>=81 && phase<=89;
    }
    static String stopCode(JSONObject evidence) {
        String code=evidence==null?"":evidence.optString("stop");
        switch(code) {
            case "TP_READ_OK": case "TP_ACL_LINK": case "TP_RULE_LINK": case "TP_HOST_LINK":
            case "TP_ACL_MENU_WAIT": case "TP_FRAME_LOADING": case "TP_POLICY_WAIT":
            case "TP_HOST_MENU_WAIT": case "TP_RULE_MENU_WAIT": case "TP_HOST_TABLE_WAIT":
            case "TP_RULE_TABLE_WAIT": case "TP_TABLE_LIMIT": case "TP_HOST_HEADER_WAIT":
            case "TP_RULE_HEADER_WAIT": case "TP_AMBIGUOUS_ROW": case "TP_AMBIGUOUS_TARGET":
            case "TP_HOST_UNSTABLE": case "TP_RULE_POLICY_WAIT": case "TP_POLICY_CHANGED":
                return code;
            default: return "TP_UNKNOWN_STAGE";
        }
    }
    static String counts(JSONObject evidence,String table) {
        JSONObject page=evidence==null?null:evidence.optJSONObject(table);
        if(page==null)return "";
        StringBuilder out=new StringBuilder();
        for(String key:new String[]{"markers","prevCount","nextCount","disabled"}) {
            Object value=page.opt(key);
            if(value instanceof Integer && (int)value>=0 && (int)value<=128)
                out.append(' ').append(key).append('=').append(value);
        }
        for(String key:new String[]{"rows","stations","tableRows","page","pages","total","declared","capacity","size","index","pageCount"}) {
            Object value=page.opt(key);
            if(!(value instanceof Integer))continue;
            int n=(int)value;
            boolean zeroAllowed="stations".equals(key)||"tableRows".equals(key)||"rows".equals(key)||"declared".equals(key)||"total".equals(key);
            if(n>9999 || n<(zeroAllowed?0:1))continue;
            out.append(' ').append(key).append('=').append(n);
        }
        if ("wifiFilter".equals(table)) {
            Object list=page.opt("listCount"), rendered=page.opt("rows");
            if(list instanceof Integer && (int)list>=0 && (int)list<=512){
                out.append(" listCount=").append(list);
                if(rendered instanceof Integer && (int)rendered>=0 && (int)rendered<=512)
                    out.append(list.equals(rendered)?" TP_MAC_COUNT_MATCH":" TP_MAC_COUNT_MISMATCH");
                else out.append(" TP_MAC_ROWS_UNKNOWN");
            }else out.append(" TP_MAC_LIST_UNKNOWN");
            switch(page.optString("stationScope")){
                case "match":out.append(" TP_SSID_LABEL_MATCH");break;
                case "different":out.append(" TP_SSID_LABEL_MISMATCH");break;
                default:out.append(" TP_SSID_LABEL_UNKNOWN");
            }
            if ("deny".equals(page.optString("policy")))out.append(" TP_WIFI_MODE_DENY");
            else if ("allow".equals(page.optString("policy")))out.append(" TP_WIFI_MODE_ALLOW");
        }
        if ("wlan".equals(table)) {
            Object total=page.opt("stations"), rows=page.opt("rows");
            if(total instanceof Integer && (int)total>=0 && (int)total<=511 &&
                    rows instanceof Integer && (int)rows>=0 && (int)rows<=511)
                out.append(total.equals(rows)?" TP_WLAN_COUNT_MATCH":" TP_WLAN_COUNT_MISMATCH");
            else out.append(" TP_WLAN_COUNT_UNKNOWN");
        }
        if ("hosts".equals(table)||"rules".equals(table))out.append(" TP_FILTERED_VIEW");
        if ("dhcp".equals(table))out.append(" TP_LEASES_ONLY");
        switch(page.optString("shape")){
            case "conflict":out.append(" TP_META_CONFLICT");break;
            case "partial":out.append(" TP_META_PARTIAL");break;
            case "hint":out.append(" TP_META_HINT");break;
            case "absent":out.append(" TP_META_ABSENT");break;
            default:break;
        }
        return out.toString();
    }
    static String pageDiagnostic(JSONObject evidence,String key) {
        JSONObject page=evidence==null?null:evidence.optJSONObject(key);
        if(page==null)return "TP_TABLE_NOT_OBSERVED";
        if("wifiFilter".equals(key)){
            switch(page.optString("selection")){
                case "enabled":return "TP_WIFI_FILTER_SELECTED_ON";
                case "disabled":return "TP_WIFI_FILTER_SELECTED_OFF";
                default:return "TP_WIFI_FILTER_UNKNOWN";
            }
        }
        if(page.optBoolean("more") || page.optInt("pages")>1)return "TP_PAGER_MULTIPLE";
        if(page.optInt("prevCount")>0 || page.optInt("nextCount")>0)return "TP_LEGACY_CONTROLS";
        if(page.optInt("page")!=1 || page.optInt("pages")!=1)return "TP_PAGER_UNKNOWN";
        return page.optInt("total",-1)<0?"TP_TOTAL_UNKNOWN":"TP_SINGLE_PAGE_HINT";
    }
    private static boolean singlePage(JSONObject evidence,String key,int count) {
        JSONObject page=evidence.optJSONObject(key);
        if(page!=null && "wlan".equals(key) && page.has("stations") &&
                !Integer.valueOf(count).equals(page.opt("stations")))return false;
        return count>=0 && page!=null && !page.optBoolean("filtered") && !"conflict".equals(page.optString("shape")) &&
            !"partial".equals(page.optString("shape")) && page.optInt("rows",-1)==count &&
            page.optInt("prevCount")==0 && page.optInt("nextCount")==0 &&
            page.optInt("page")==1 && page.optInt("pages")==1 &&
            !page.optBoolean("more",true) && page.optInt("total",-1)==count;
    }

    // A display report must never substitute for the independently supplied
    // command lease. The transport additionally verifies the exact target/DOM.
    static boolean permitsLease(JSONObject s) {
        if(s==null)return false;
        RouterAdapters.Profile p=RouterAdapters.resolve("tplink_lista",s.optString("hardware"),s.optString("firmware"));
        if(p==null || !p.supports(RouterAdapters.Feature.ACL_INSPECTION))return false;
        for(String proof:new String[]{"identityConfirmed","globalEnabled","defaultAllow","allPagesVerified",
                "aclComplete","hostsComplete","independentControlVerified","directionVerified"})
            if(!Boolean.TRUE.equals(s.opt(proof)))return false;
        return Boolean.FALSE.equals(s.opt("foreignOverlap")) && s.optJSONObject("ownedRule")!=null;
    }
}
