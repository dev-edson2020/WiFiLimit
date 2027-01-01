package br.com.edson.wifilimit.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class MeasurementPolicyTest {
    @Test fun validatedWifiCounts() = assertEquals(Connection.WIFI,
        MeasurementPolicy.connectionForQuota(Connection.WIFI, true, false))
    @Test fun captiveOrOfflineWifiDoesNotCount() = assertEquals(Connection.NONE,
        MeasurementPolicy.connectionForQuota(Connection.WIFI, false, false))
    @Test fun cellularIsNotWifi() = assertEquals(Connection.CELLULAR,
        MeasurementPolicy.connectionForQuota(Connection.CELLULAR, true, false))
    @Test fun vpnNeverCountsEvenWithWifiUnderlying() = assertEquals(Connection.UNKNOWN,
        MeasurementPolicy.connectionForQuota(Connection.WIFI, true, true))
    @Test fun disconnectedNeverCounts() = assertEquals(Connection.NONE,
        MeasurementPolicy.connectionForQuota(Connection.NONE, false, false))
    @Test fun privateIpv4GatewaysAllowed() {
        listOf("192.168.1.1", "192.168.100.1", "10.0.0.1", "10.54.80.253", "172.16.0.1", "172.31.255.1").forEach {
            assertTrue(it, MeasurementPolicy.privateRouterIpv4(it))
        }
    }
    @Test fun nonPrivateAndMalformedGatewaysRejected() {
        listOf(null, "", "192.0.2.1", "8.8.8.8", "172.32.0.1", "169.254.10.1",
            "192.168.1.999", "010.0.0.1", "192.168.01.1", "192.168.1.1/path", "router.example", "::1", "127.0.0.1").forEach {
            assertFalse(it ?: "null", MeasurementPolicy.privateRouterIpv4(it))
        }
    }
    @Test fun newServiceSessionDoesNotChargeStoppedInterval() {
        val today = LocalDate.of(2026, 12, 29)
        val old = QuotaState(DailyQuota(today, 120, 31_000),
            UsageSample(today, 1500, Connection.WIFI, true, true, true))
        val newSession = old.copy(previous = null)
        val sampled = QuotaEngine.observe(newSession, UsageSample(today, 3000, Connection.WIFI, true, true, true))
        assertEquals(31_000L, sampled.quota.usedMs)
    }
    @Test fun persistedQuotaAfterMidnightResetsOnlyOnNewDay() {
        val yesterday = LocalDate.of(2026, 12, 28)
        val old = QuotaState(DailyQuota(yesterday, 90, 31_000, 15))
        val next = QuotaEngine.observe(old, UsageSample(yesterday.plusDays(1), 100, Connection.NONE, false, false, false))
        assertEquals(90, next.quota.limitMinutes)
        assertEquals(0L, next.quota.usedMs)
        assertEquals(0, next.quota.extraMinutes)
    }
}
