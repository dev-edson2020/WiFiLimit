package br.com.edson.wifilimit.router;

import java.io.IOException;
import java.util.EnumSet;

/** Adapter order is probe order. An unrecognized reader returns null; an
 * incompatible result stops dispatch. A private gateway is never an identity. */
final class RouterAdapters {
    enum Feature { LOGIN, INVENTORY, WLAN_TOTAL_READ, WLAN_FILTER_WRITE, ACL_INSPECTION, MANUAL, SCHEDULE_READ, SCHEDULE_WRITE, DAILY_LIMIT }
    // Keep the lab separate even if a future model gains a verified writer.
    // An authenticated gateway, matching counts or a fixture result never
    // select a physical transport. No such transport is installed.
    enum WlanTransport { NONE, OFFLINE_FIXTURE }
    static WlanTransport wlanTransport(Profile physical,boolean staging,String url,
                                       boolean networkBlocked,boolean fileAccess,boolean contentAccess) {
        if(physical!=null || !staging || !networkBlocked || fileAccess || contentAccess ||
            !"https://wlan.invalid/".equals(url))return WlanTransport.NONE;
        return WlanTransport.OFFLINE_FIXTURE;
    }
    interface Assets { String read(String asset) throws IOException; }

    static final class Profile {
        final String manufacturer, model, hardware, firmware, asset, listType;
        private final EnumSet<Feature> observed;
        Profile(String manufacturer,String model,String hardware,String firmware,String asset,String listType,Feature... features) {
            this.manufacturer=manufacturer;
            this.model=model;
            this.hardware=hardware;
            this.firmware=firmware;
            this.asset=asset;
            this.listType=listType;
            observed=EnumSet.noneOf(Feature.class);
            java.util.Collections.addAll(observed,features);
        }
        boolean supports(Feature feature) {return observed.contains(feature);}
    }

    // Only verified operations. Reading a schedule is separate from saving it.
    // The generic legacy form detector must stay last.
    private static final Profile[] readers={
        new Profile("TP-Link","TL-WR840N","TL-WR840N v6 00000006","0.9.1 3.16 v004c.0 Build 171225 Rel.78450n",
            "tplink_wr840n_v6.js","tplink_lista",Feature.LOGIN,Feature.INVENTORY,Feature.WLAN_TOTAL_READ,Feature.ACL_INSPECTION),
        new Profile("ZTE","F670L","F670L","V9.0.11P3N10","zte_f670l.js","lista",
            Feature.LOGIN,Feature.INVENTORY,Feature.MANUAL,Feature.SCHEDULE_READ)
    };

    // Scope each asynchronous read to a single dispatch, including consecutive
    // samples of the same step. A new document or refresh changes the epoch.
    static final class Poll {
        private long issued;
        private int epoch,step;
        private String scan;
        long begin(int epoch,int step,String scan) {
            this.epoch=epoch;this.step=step;this.scan=scan;
            return ++issued;
        }
        boolean take(long ticket,int currentEpoch,int currentStep,String currentScan) {
            if(ticket!=issued || epoch!=currentEpoch || step!=currentStep ||
                    !java.util.Objects.equals(scan,currentScan))return false;
            issued++;
            return true;
        }
    }
    static String routerClockWarning(String clock,java.time.LocalDateTime local) {
        if(clock==null || local==null || !clock.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}")) return "";
        try {
            java.time.LocalDateTime wall=java.time.LocalDateTime.parse(clock);
            long minutes=java.time.Duration.between(local.withSecond(0).withNano(0),wall).toMinutes();
            if(Math.abs(minutes)<5) return "";
            java.time.format.DateTimeFormatter hm=java.time.format.DateTimeFormatter.ofPattern("HH:mm",java.util.Locale.ROOT);
            return "Na consulta: roteador "+wall.format(hm)+" · celular "+local.format(hm)+". Use a hora do roteador.";
        } catch(java.time.DateTimeException invalid) {return "";}
    }
    static boolean zteOwnsInventoryWait(Profile profile,String scan,int step,long stalled) {
        return profile!=null && "ZTE".equals(profile.manufacturer) && scan!=null &&
            !scan.startsWith("acl:") && step>=10 && step<=16 && stalled<=7500L;
    }
    static Profile resolve(String type,String hardware,String firmware) {
        Profile match=null;
        for(Profile p:readers) if(p.listType.equals(type) && p.hardware.equals(hardware) && p.firmware.equals(firmware)){
            if(match!=null)return null;
            match=p;
        }
        return match;
    }

    // A pending model can veto a legacy match, never select a reader. Repeat
    // inside each evaluation so a page change also guards login and writes.
    static String guarded(Assets assets, String operation) throws IOException {
        return "(function(...args){if((" + assets.read("router_candidates.js") +
            "\n)(document)!==null)return {tipo:'incompativel'};return (" + operation + "\n)(...args);})";
    }

    static String compose(Assets assets) throws IOException {
        StringBuilder js=new StringBuilder("(function(...args){let result;");
        for(Profile p:readers) {
            js.append("result=(").append(assets.read(p.asset)).append("\n)(...args);")
              .append("if(result!=null){if(result.identidadeConfirmada===true && result.tipo!== '")
              .append(p.listType).append("')return {tipo:'incompativel'};return result;}");
        }
        return guarded(assets,js.append("return {tipo:'incompativel'};})").toString());
    }
}
