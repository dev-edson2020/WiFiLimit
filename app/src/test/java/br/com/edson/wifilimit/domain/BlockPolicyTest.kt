package br.com.edson.wifilimit.domain

import org.junit.Assert.*
import org.junit.Test

class BlockPolicyTest {
    private fun should(armed: Boolean = true, running: Boolean = true, exhausted: Boolean = true,
                       connection: Connection = Connection.WIFI, validated: Boolean = true, vpn: Boolean = false) =
        BlockPolicy.shouldEnforce(armed, running, exhausted, connection, validated, vpn)

    @Test fun exhaustedValidatedWifiArmedBlocks() = assertTrue(should())
    @Test fun elapsedQuotaNotExhaustedDoesNotBlock() = assertFalse(should(exhausted = false))
    @Test fun mobileAlwaysOpen() = assertFalse(should(connection = Connection.CELLULAR))
    @Test fun disconnectedAlwaysOpen() = assertFalse(should(connection = Connection.NONE))
    @Test fun unknownNetworkAlwaysOpen() = assertFalse(should(connection = Connection.UNKNOWN))
    @Test fun unvalidatedWifiAlwaysOpen() = assertFalse(should(validated = false))
    @Test fun externalVpnAlwaysOpen() = assertFalse(should(vpn = true))
    @Test fun stoppingAlwaysOpens() = assertFalse(should(running = false))
    @Test fun measurementOnlyAlwaysOpen() = assertFalse(should(armed = false))
}
