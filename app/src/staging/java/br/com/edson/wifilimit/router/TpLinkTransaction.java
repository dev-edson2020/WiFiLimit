package br.com.edson.wifilimit.router;

import org.json.JSONObject;
import java.util.function.Consumer;

/** One explicit intent, one submission, no replay even after a missing callback. */
final class TpLinkTransaction {
    interface Inventory {
        void read(Consumer<JSONObject> result);
    }
    private final TpLinkWebViewCommands commands;
    private final Inventory inventory;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private Consumer<String> completion;
    private int generation;
    private boolean submitted;
    private boolean readingBack;

    TpLinkTransaction(TpLinkWebViewCommands commands, Inventory inventory) {
        this.commands=commands;
        this.inventory=inventory;
    }

    void cancel() {
        generation++;
        main.removeCallbacksAndMessages(null);
        commands.clear();
        completion=null;
    }

    private void finish(String status) {
        Consumer<String> callback=completion;
        cancel();
        if(callback!=null) callback.accept(status);
    }

    boolean start(JSONObject request, Consumer<String> done, Runnable pending) {
        if(completion!=null) return false;
        final int token=++generation;
        completion=done;
        pending.run();
        submitted=false;
        readingBack=false;
        main.postDelayed(()->{
            if(generation==token) finish(submitted?"readback-unknown":"preflight-timeout");
        },10000);
        inventory.read(first->{
            if(generation!=token) return;
            if(first==null){finish("inventory-unverified");return;}
            final String before=first.toString();
            commands.prepare(request,first,prepared->{
                if(generation!=token) return;
                if(!prepared.optBoolean("ok")){finish("prepare/"+prepared.optString("reason"));return;}
                inventory.read(fresh->{
                    if(generation!=token || submitted) return;
                    if(fresh==null || !before.equals(fresh.toString())){finish("inventory-changed");return;}
                    submitted=true;
                    Runnable reconcile=()->{
                        if(generation!=token || readingBack) return;
                        readingBack=true;
                        inventory.read(after->{
                            if(generation!=token) return;
                            try {
                                JSONObject expected=new JSONObject(before);
                                boolean enable="enable-owned".equals(request.getString("kind"));
                                expected.getJSONObject("ownedRule").put("enabled",enable);
                                org.json.JSONArray rules=expected.getJSONArray("rules");
                                for(int i=0;i<rules.length();i++){
                                    JSONObject rule=rules.getJSONObject(i);
                                    if(request.getString("name").equals(rule.getString("name"))) rule.put("enabled",enable);
                                }
                                finish(after!=null && expected.toString().equals(after.toString())
                                    ? "rule-confirmed" : "readback-unknown");
                            } catch(Exception invalid){finish("readback-unknown");}
                        });
                    };
                    main.postDelayed(reconcile,3500);
                    commands.commit(fresh,result->{
                        if(generation!=token || readingBack) return;
                        // A missing/uncertain reply triggers only a read, never a second click.
                        if("native-gate".equals(result.optString("reason"))){finish("commit/native-gate");return;}
                        // A vendor click may already have run when a script fails.
                        if("receipt-missing".equals(result.optString("reason")) ||
                           "frame-unverified".equals(result.optString("reason"))){
                            finish("commit/"+result.optString("reason"));return;
                        }
                        reconcile.run();
                    });
                });
            });
        });
        return true;
    }
}
