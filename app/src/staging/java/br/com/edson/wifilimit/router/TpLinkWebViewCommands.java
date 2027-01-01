package br.com.edson.wifilimit.router;

import android.content.Context;
import android.net.Uri;
import android.webkit.WebView;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * Scoped native-to-WebView command bridge. A verified host/rule inventory and
 * exact target authorization must be supplied by the native caller.
 * No Internet endpoint, JavaScript interface, credentials or global ACL setter.
 */
public final class TpLinkWebViewCommands {
    public interface Gate { boolean permits(); }
    private final WebView web;
    private final Gate gate;
    private final IntSupplier epoch;
    private final String bundle;
    private int preparedEpoch=-1;
    private String preparedScope="";
    private boolean pending;
    private long generation;
    public TpLinkWebViewCommands(Context context,WebView web,Gate gate,IntSupplier epoch) throws Exception {
        this.web=web; this.gate=gate; this.epoch=epoch;
        StringBuilder definitions=new StringBuilder("{");
        String[] names={"tplink_acl_contract.js","tplink_acl_forms.js","tplink_acl_dom.js","tplink_acl_native.js"};
        for(int i=0;i<names.length;i++){
            if(i>0)definitions.append(',');
            definitions.append(JSONObject.quote("./"+names[i])).append(":function(require,module,exports){\n");
            try(InputStream in=context.getAssets().open("router/"+names[i])){
                ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buffer=new byte[8192]; int count;
                while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
                definitions.append(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
            definitions.append("\n}");
        }
        definitions.append('}');
        bundle="(function(){const defs="+definitions+";const cache=Object.create(null);function require(name){"+
                "if(!Object.prototype.hasOwnProperty.call(defs,name))throw Error('unknown module');"+
                "if(cache[name])return cache[name].exports;const module={exports:{}};cache[name]=module;"+
                "defs[name](require,module,module.exports);return module.exports;}return {...require('./tplink_acl_dom.js'),...require('./tplink_acl_native.js')};})()";
    }
    private static JSONObject failure(String reason) {
        try { return new JSONObject().put("ok",false).put("reason",reason); }
        catch(Exception ignored) { return new JSONObject(); }
    }
    private boolean allowed(JSONObject scope) {
        if(!gate.permits()||!TpLinkPreflight.permitsLease(scope)||web.getUrl()==null)return false;
        try {
            Uri page=Uri.parse(web.getUrl()),origin=Uri.parse(scope.getString("origin"));
            return "http".equals(page.getScheme())&&"http".equals(origin.getScheme())&&
                    page.getHost()!=null&&page.getHost().equals(origin.getHost())&&
                    page.getPort()==-1&&origin.getPort()==-1&&
                    ("http://"+origin.getHost()).equals(scope.optString("origin"))&&RouterScope.allowed(web.getUrl(),origin.getHost())&&
                    scope.optBoolean("identityConfirmed")&&!scope.optString("session").isEmpty()&&
                    !scope.optString("route").isEmpty()&&!scope.optString("challenge").isEmpty();
        } catch(Exception ignored){return false;}
    }
    private static String scopeKey(JSONObject scope) {
        return scope.toString();
    }
    private final String prefix="const key=Symbol.for('wfl.tplink.commands');"+
        "const doc=location.pathname==='/mainFrame.htm'?document:document.querySelector('frame#frame2,iframe#frame2')?.contentDocument;"+
        "if(!doc||doc.location.origin!==location.origin||doc.location.pathname!=='/mainFrame.htm'||doc.location.search)return {ok:false,reason:'frame-unverified'};";
    public void clear() {generation++;pending=false;preparedEpoch=-1;preparedScope="";}
    public void prepare(JSONObject request,JSONObject scope,Consumer<JSONObject> done) {
        clear();
        if(!allowed(scope)||request==null){done.accept(failure("native-gate"));return;}
        final int token=epoch.getAsInt();
        final String key=scopeKey(scope);
        final long attempt=generation;
        String script="(function(){try{"+prefix+
            "const api="+bundle+";const holder={scope:"+scope+",receipt:null,api:null};"+
            "holder.api=api.transport(()=>holder.scope);const request="+request+";"+
            "if(!api.authorize(holder.scope,request))return {ok:false,reason:'inventory-unverified'};"+
            "const result=holder.api.prepareToggle(doc,request);"+
            "if(result.ok){holder.receipt=result.receipt;doc[key]=holder;return {ok:true};}"+
            "delete doc[key];return {ok:false,reason:'prepare-refused'};}catch(_){return {ok:false,reason:'prepare-refused'};}})()";
        web.evaluateJavascript(script,raw->{
            if(attempt!=generation){done.accept(failure("superseded"));return;}
            if(epoch.getAsInt()!=token||!allowed(scope)){clear();done.accept(failure("native-gate"));return;}
            JSONObject result=parse(raw);
            if(result.optBoolean("ok")){pending=true;preparedEpoch=token;preparedScope=key;}
            done.accept(result);
        });
    }
    public void commit(JSONObject scope,Consumer<JSONObject> done) {
        if(!pending||epoch.getAsInt()!=preparedEpoch||!allowed(scope)||!preparedScope.equals(scopeKey(scope))){
            clear();done.accept(failure("native-gate"));return;
        }
        final int token=preparedEpoch;
        clear(); // a native receipt is single-use even if the result is uncertain
        String script="(function(){try{"+prefix+"const holder=doc[key];delete doc[key];"+
            "if(!holder||!holder.receipt)return {ok:false,reason:'receipt-missing'};"+
            "holder.scope="+scope+";const result=holder.api.commit(holder.receipt);"+
            "return result.ok?{ok:true,readbackRequired:true}:{ok:false,reason:'commit-refused'};"+
            "}catch(_){return {ok:false,reason:'commit-refused'};}})()";
        web.evaluateJavascript(script,raw->done.accept(epoch.getAsInt()==token&&allowed(scope)?parse(raw):failure("readback-unknown")));
    }
    private static JSONObject parse(String raw) {
        try {
            JSONObject r=new JSONObject(raw);
            if(!r.optBoolean("ok")) {
                String reason=r.optString("reason");
                switch(reason) {
                    case "frame-unverified": case "inventory-unverified": case "prepare-refused":
                    case "receipt-missing": case "commit-refused": return failure(reason);
                    default: return failure("command-refused");
                }
            }
            JSONObject safe=new JSONObject().put("ok",true);
            if(r.optBoolean("readbackRequired"))safe.put("readbackRequired",true);
            return safe;
        } catch(Exception ignored){return failure("command-refused");}
    }
}
