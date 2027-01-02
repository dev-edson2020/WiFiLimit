package br.com.edson.wifilimit.router;

import java.nio.file.Files;
import java.nio.file.Path;
import org.json.JSONObject;
import org.json.JSONArray;
import static br.com.edson.wifilimit.router.RouterAdapters.Feature.*;

public final class RouterAdaptersTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        String hw="TL-WR840N v6 00000006", fw="0.9.1 3.16 v004c.0 Build 171225 Rel.78450n";
        var tp=RouterAdapters.resolve("tplink_lista",hw,fw);
        var zte=RouterAdapters.resolve("lista","F670L","V9.0.11P3N10");
        var poll=new RouterAdapters.Poll();
        long earlier=poll.begin(7,84,"acl:first");
        long live=poll.begin(8,84,"acl:next");
        check(!poll.take(earlier,8,84,"acl:next"));
        check(!poll.take(live,8,85,"acl:next"));
        check(!poll.take(live,9,84,"acl:next"));
        check(!poll.take(live,8,84,"acl:first"));
        check(poll.take(live,8,84,"acl:next"));
        check(!poll.take(live,8,84,"acl:next"));
        check(TpLinkPreflight.ownsWait(tp,"acl:next",85));
        check(!TpLinkPreflight.ownsWait(zte,"acl:next",85));
        check(!TpLinkPreflight.ownsWait(tp,null,85));
        check(RouterAdapters.zteOwnsInventoryWait(zte,"new-scan",14,4600L));
        check(RouterAdapters.zteOwnsInventoryWait(zte,"new-scan",16,7500L));
        check(!RouterAdapters.zteOwnsInventoryWait(zte,"new-scan",14,7501L));
        check(!RouterAdapters.zteOwnsInventoryWait(zte,"new-scan",3,1000L));
        check(!RouterAdapters.zteOwnsInventoryWait(zte,null,14,1000L));
        check(!RouterAdapters.zteOwnsInventoryWait(tp,"new-scan",14,4600L));
        var wall=java.time.LocalDateTime.parse("2027-01-01T20:58:27");
        check(RouterAdapters.routerClockWarning("2027-01-01T21:58",wall).contains("roteador 21:58 · celular 20:58"));
        check(RouterAdapters.routerClockWarning("2027-01-01T20:59",wall).isEmpty());
        check(RouterAdapters.routerClockWarning("2027-02-30T20:00",wall).isEmpty());
        check(RouterAdapters.routerClockWarning("unsafe",wall).isEmpty());
        check(!RouterAdapters.routerClockWarning("2027-01-02T00:10",java.time.LocalDateTime.parse("2027-01-01T23:10:00")).isEmpty());
        String isolated="https://wlan.invalid/";
        var none=RouterAdapters.WlanTransport.NONE;
        check(RouterAdapters.wlanTransport(null,true,isolated,true,false,false)==RouterAdapters.WlanTransport.OFFLINE_FIXTURE);
        check(RouterAdapters.wlanTransport(tp,true,isolated,true,false,false)==none);
        check(RouterAdapters.wlanTransport(zte,true,isolated,true,false,false)==none);
        check(RouterAdapters.wlanTransport(null,false,isolated,true,false,false)==none);
        check(RouterAdapters.wlanTransport(null,true,isolated,false,false,false)==none);
        check(RouterAdapters.wlanTransport(null,true,isolated,true,true,false)==none);
        check(RouterAdapters.wlanTransport(null,true,isolated,true,false,true)==none);
        check(RouterAdapters.wlanTransport(null,true,isolated+"other",true,false,false)==none);
        check(!tp.supports(WLAN_FILTER_WRITE) && !zte.supports(WLAN_FILTER_WRITE));
        var filter=new JSONObject().put("rows",0).put("listCount",0).put("stationScope","match").put("policy","deny");
        var wireless=new JSONObject().put("wifiFilter",filter);
        check(TpLinkPreflight.counts(wireless,"wifiFilter").equals(" rows=0 listCount=0 TP_MAC_COUNT_MATCH TP_SSID_LABEL_MATCH TP_WIFI_MODE_DENY"));
        filter.put("listCount",1);
        check(TpLinkPreflight.counts(wireless,"wifiFilter").contains("TP_MAC_COUNT_MISMATCH"));
        filter.put("listCount","private").put("stationScope","private").put("policy","private");
        check(TpLinkPreflight.counts(wireless,"wifiFilter").equals(" rows=0 TP_MAC_LIST_UNKNOWN TP_SSID_LABEL_UNKNOWN"));
        check(tp.supports(WLAN_TOTAL_READ) && !zte.supports(WLAN_TOTAL_READ));
        var station=new JSONObject().put("rows",3).put("stations",3);
        var sample=new JSONObject().put("wlan",station);
        check(TpLinkPreflight.counts(sample,"wlan").contains("TP_WLAN_COUNT_MATCH"));
        station.put("stations",0);
        check(TpLinkPreflight.counts(sample,"wlan").contains("TP_WLAN_COUNT_MISMATCH"));
        station.put("stations","private");
        check(TpLinkPreflight.counts(sample,"wlan").equals(" rows=3 TP_WLAN_COUNT_UNKNOWN"));
        check(tp.supports(ACL_INSPECTION) && tp.supports(LOGIN) && !tp.supports(MANUAL));
        check(zte.supports(MANUAL) && zte.supports(SCHEDULE_READ) && !zte.supports(DAILY_LIMIT));
        check(RouterAdapters.resolve("lista",hw,fw)==null);
        check(RouterAdapters.resolve("tplink_lista",hw,fw+"x")==null);
        check(RouterAdapters.resolve("lista","F670L","unknown")==null);
        String reader=RouterAdapters.compose(asset->Files.readString(Path.of("app/src/staging/assets/router",asset)));
        if(args.length>=1) Files.writeString(Path.of(args[0]),reader);
        if(args.length==2) Files.writeString(Path.of(args[1]),RouterAdapters.guarded(
            asset->Files.readString(Path.of("app/src/staging/assets/router",asset)),
            Files.readString(Path.of("app/src/staging/assets/router/zte_create.js"))));

        var report=new JSONObject().put("tipo","tplink_lista").put("hardware",hw).put("firmware",fw)
            .put("identidadeConfirmada",true).put("acl","off").put("visibleRules",0).put("defaultAllow",true);
        var clients=new JSONArray();
        for(String ip:new String[]{"192.0.2.1","192.0.2.2"})
            clients.put(new JSONObject().put("ip",ip).put("rede","Wi-Fi · associado"));
        var evidence=new JSONObject().put("uniqueLeases",true).put("associated",2).put("visibleHosts",0)
            .put("candidates",new JSONArray().put(false).put(false));
        report.put("clientes",clients).put("evidence",evidence);
        check(!TpLinkPreflight.filterOff(report));
        evidence.put("wifiFilter",filter.put("rows",0).put("selection","disabled").put("policy","deny"));
        check(TpLinkPreflight.filterOff(report));
        check(!TpLinkPreflight.filterOff(report.put("firmware","unknown")));
        report.put("firmware",fw);
        filter.put("selection","enabled");
        check(!TpLinkPreflight.filterOff(report));
        filter.remove("selection");
        check(!TpLinkPreflight.filterOff(report));
        String local="192.0.2.1";
        check(TpLinkPreflight.inspect(report,null).reason.equals("controller"));
        check("TP_TABLE_NOT_OBSERVED".equals(TpLinkPreflight.pageDiagnostic(evidence,"hosts")));
        evidence.put("hosts",new JSONObject().put("pages",2));
        check("TP_PAGER_MULTIPLE".equals(TpLinkPreflight.pageDiagnostic(evidence,"hosts")));
        check(TpLinkPreflight.inspect(report,local).reason.equals("pagination"));
        check("TP_UNKNOWN_STAGE".equals(TpLinkPreflight.stopCode(evidence.put("stop","TP_UNLISTED"))));
        check("TP_HOST_TABLE_WAIT".equals(TpLinkPreflight.stopCode(evidence.put("stop","TP_HOST_TABLE_WAIT"))));
        check(!TpLinkPreflight.permitsLease(report));
        for(String key:new String[]{"hosts","rules","dhcp","wlan"})
            evidence.put(key,new JSONObject().put("page",1).put("pages",1).put("more",false)
                .put("rows",key.equals("hosts")||key.equals("rules")?0:2)
                .put("total",key.equals("hosts")||key.equals("rules")?0:2));
        check(TpLinkPreflight.inspect(report,local).reason.equals("independent-control"));
        var hosts=evidence.getJSONObject("hosts");
        hosts.put("filtered",true);
        check(TpLinkPreflight.inspect(report,local).reason.equals("pagination"));
        hosts.remove("filtered");
        for(String s:new String[]{"partial","conflict"}){
            hosts.put("shape",s);
            check(TpLinkPreflight.inspect(report,local).reason.equals("pagination"));
            check(!TpLinkPreflight.permitsLease(report));
        }
        hosts.put("shape","unknown-text").put("declared","private").put("capacity",10000);
        hosts.put("prevCount",1).put("disabled",2).put("markers","private").put("nextCount",129);
        check(TpLinkPreflight.counts(evidence,"hosts").equals(" prevCount=1 disabled=2 rows=0 page=1 pages=1 total=0 TP_FILTERED_VIEW"));
        check(TpLinkPreflight.pageDiagnostic(evidence,"hosts").equals("TP_LEGACY_CONTROLS"));
        check(TpLinkPreflight.inspect(report,local).reason.equals("pagination"));
        report.put("visibleRules",1);
        check(TpLinkPreflight.inspect(report,local).reason.equals("saved-rules"));
        report.put("defaultAllow",false);
        check(TpLinkPreflight.inspect(report,local).reason.equals("policy"));
        clients.getJSONObject(1).put("ip",local);
        check(!TpLinkPreflight.inspect(report,local).controllerCorrelated);
        System.out.println("Registry, firmware gates, controller ambiguity and setup checks passed.");
    }
}
