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
        check(tp.supports(ACL_INSPECTION) && tp.supports(LOGIN) && !tp.supports(MANUAL));
        check(zte.supports(MANUAL) && zte.supports(SCHEDULE_READ) && !zte.supports(DAILY_LIMIT));
        check(RouterAdapters.resolve("lista",hw,fw)==null);
        check(RouterAdapters.resolve("tplink_lista",hw,fw+"x")==null);
        check(RouterAdapters.resolve("lista","F670L","unknown")==null);
        String reader=RouterAdapters.compose(asset->Files.readString(Path.of("app/src/staging/assets/router",asset)));
        if(args.length==1) Files.writeString(Path.of(args[0]),reader);

        var report=new JSONObject().put("tipo","tplink_lista").put("hardware",hw).put("firmware",fw)
            .put("identidadeConfirmada",true).put("acl","off").put("visibleRules",0).put("defaultAllow",true);
        var clients=new JSONArray();
        for(String ip:new String[]{"192.0.2.1","192.0.2.2"})
            clients.put(new JSONObject().put("ip",ip).put("rede","Wi-Fi · associado"));
        var evidence=new JSONObject().put("uniqueLeases",true).put("associated",2).put("visibleHosts",0)
            .put("candidates",new JSONArray().put(false).put(false));
        report.put("clientes",clients).put("evidence",evidence);
        String local="192.0.2.1";
        check(TpLinkPreflight.inspect(report,null).reason.equals("controller"));
        check("TP_TABLE_NOT_OBSERVED".equals(TpLinkPreflight.pageDiagnostic(evidence,"hosts")));
        evidence.put("hosts",new JSONObject().put("pages",2));
        check("TP_PAGER_MULTIPLE".equals(TpLinkPreflight.pageDiagnostic(evidence,"hosts")));
        check(TpLinkPreflight.inspect(report,local).reason.equals("pagination"));
        check(!TpLinkPreflight.permitsLease(report));
        for(String key:new String[]{"hosts","rules","dhcp","wlan"})
            evidence.put(key,new JSONObject().put("page",1).put("pages",1).put("more",false)
                .put("total",key.equals("hosts")||key.equals("rules")?0:2));
        check(TpLinkPreflight.inspect(report,local).reason.equals("independent-control"));
        report.put("visibleRules",1);
        check(TpLinkPreflight.inspect(report,local).reason.equals("saved-rules"));
        report.put("defaultAllow",false);
        check(TpLinkPreflight.inspect(report,local).reason.equals("policy"));
        clients.getJSONObject(1).put("ip",local);
        check(!TpLinkPreflight.inspect(report,local).controllerCorrelated);
        System.out.println("Registry, firmware gates, controller ambiguity and setup checks passed.");
    }
}
