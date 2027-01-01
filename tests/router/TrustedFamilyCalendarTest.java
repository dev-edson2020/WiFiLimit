package br.com.edson.wifilimit.family;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

public final class TrustedFamilyCalendarTest {
    private static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args){
        ZoneId zone=ZoneId.of("America/Sao_Paulo");
        Instant start=Instant.parse("2027-01-02T02:59:59Z");
        TrustedFamilyCalendar clock=TrustedFamilyCalendar.start(start,1000,zone);
        check(clock.localAt(1000).equals(LocalDateTime.of(2027,1,1,23,59,59)),"Brazil date");
        check(clock.localAt(2000).equals(LocalDateTime.of(2027,1,2,0,0)),"real midnight");
        check(clock.localAt(999)==null,"elapsed rollback");
        check(clock.localAt(1000+TrustedFamilyCalendar.MAX_AGE_MS)==null,"24h expired");
        TrustedFamilyCalendar late=clock.renew(start.plusMillis(400),2000);
        check(late.localAt(2000).equals(clock.localAt(2000)),"minor skew cannot rewind");
        check(clock.renew(start.minusSeconds(60),2000)==null,"reject large regression");
        check(clock.renew(start,999)==null,"reject reboot in same session");
        check(clock.renew(null,2000)==null,"missing evidence");
        check(clock.renew(start.plusSeconds(60),61000).localAt(61000).equals(clock.localAt(61000)),"renewed anchor");
        check(TrustedFamilyCalendar.start(start,0,ZoneId.of("America/Manaus")).localAt(0).getHour()==22,"zone");
        System.out.println("TrustedFamilyCalendar: 10 checks passed");
    }
}
