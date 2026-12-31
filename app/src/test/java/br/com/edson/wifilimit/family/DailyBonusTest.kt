package br.com.edson.wifilimit.family

import java.time.*
import java.util.UUID
import br.com.edson.wifilimit.domain.*
import org.junit.Assert.*
import org.junit.Test

class DailyBonusTest {
    @Test fun midnightAndDst() {
        val zone = ZoneId.of("America/New_York")
        for ((date,hours) in listOf("2026-03-08" to 23L,"2026-11-01" to 25L)) {
            val day = LocalDate.parse(date)
            val end = day.plusDays(1).atStartOfDay(zone).toInstant()
            val award = DailyBonus(30,day,zone,end)
            assertEquals(hours,Duration.between(day.atStartOfDay(zone).toInstant(),end).toHours())
            assertEquals(30,award.deviceMinutes(end.minusSeconds(1),zone))
            assertEquals(0,award.deviceMinutes(end,zone))
            assertEquals(0,award.deviceMinutes(end.minusSeconds(1),ZoneOffset.UTC))
            assertThrows(IllegalArgumentException::class.java) { award.copy(until=end.plusSeconds(1)) }
            val policy = DevicePolicy(1,120,WeeklySchedule(),true,award)
            val cp = DeviceCheckpoint(UUID.randomUUID(),policy,1,1)
            assertEquals(cp,DeviceCheckpointStore.decode(DeviceCheckpointStore.encode(cp)))
        }
    }

    @Test fun bonusDoesNotOverridePauseOrSchedule() {
        val base = QuotaState(DailyQuota(LocalDate.now(),120,7200000))
        for (minutes in listOf(15,30,60)) {
            val q = QuotaEngine.addExtra(base,minutes).quota
            assertEquals(120,q.limitMinutes)
            assertEquals(minutes*60000L,q.remainingMs)
            assertEquals(RestrictionReason.MANUAL,RestrictionPolicy.reason(true,true,q.exhausted))
            assertEquals(RestrictionReason.SCHEDULE,RestrictionPolicy.reason(false,true,q.exhausted))
        }
    }
}
