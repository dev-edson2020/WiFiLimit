package br.com.edson.wifilimit.family;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Calendar anchored by the authenticated family API, not by device wall time.
 * Only valid during the current process and for the approved offline lease. */
public final class TrustedFamilyCalendar {
    static final long MAX_AGE_MS=24L*60*60*1000;
    private final Instant instant;
    private final long elapsedMs;
    private final ZoneId zone;

    private TrustedFamilyCalendar(Instant instant,long elapsedMs,ZoneId zone){
        this.instant=instant;this.elapsedMs=elapsedMs;this.zone=zone;
    }

    public static TrustedFamilyCalendar start(Instant instant,long nowMs,ZoneId zone){
        if(instant==null || nowMs<0 || zone==null)return null;
        try { instant.atZone(zone); }
        catch(java.time.DateTimeException e){return null;}
        return new TrustedFamilyCalendar(instant,nowMs,zone);
    }

    public TrustedFamilyCalendar renew(Instant serverTime,long nowMs){
        if(serverTime==null || nowMs<elapsedMs)return null;
        try {
            Instant predicted=instant.plusMillis(nowMs-elapsedMs);
            // Small response timing variations may not move the calendar backwards.
            // A large regression is rejected instead of granting a new date.
            if(serverTime.isBefore(predicted.minusSeconds(30)))return null;
            return start(serverTime.isBefore(predicted)?predicted:serverTime,nowMs,zone);
        }catch(java.time.DateTimeException|ArithmeticException e){return null;}
    }

    public LocalDateTime localAt(long nowMs){
        if(nowMs<elapsedMs || nowMs-elapsedMs>=MAX_AGE_MS)return null;
        try{return LocalDateTime.ofInstant(instant.plusMillis(nowMs-elapsedMs),zone);}
        catch(java.time.DateTimeException|ArithmeticException e){return null;}
    }
}
