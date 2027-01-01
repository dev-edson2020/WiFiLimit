package br.com.edson.wifilimit.monitor

import android.app.KeyguardManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Network
import android.os.PowerManager
import br.com.edson.wifilimit.domain.Connection
import br.com.edson.wifilimit.domain.GatewayDiscovery
import br.com.edson.wifilimit.domain.MeasurementPolicy
import java.net.Inet4Address

data class NetworkSnapshot(
    val connection: Connection = Connection.UNKNOWN,
    val activeNetwork: Network? = null,
    val validated: Boolean = false,
    val vpn: Boolean = false,
    val localIp: String? = null,
    val gateway: String? = null,
    val screenInteractive: Boolean = false,
    val unlocked: Boolean = false,
) {
    val quotaConnection get() = MeasurementPolicy.connectionForQuota(connection, validated, vpn)
    val routerAddress get() = gateway?.takeIf {
        connection == Connection.WIFI && !vpn && MeasurementPolicy.privateRouterIpv4(it)
    }
    val description: String get() = when {
        vpn -> "VPN ativa (medição pausada)"
        connection == Connection.WIFI && validated -> "Wi-Fi com internet"
        connection == Connection.WIFI -> "Wi-Fi sem internet validada"
        connection == Connection.CELLULAR -> "Dados móveis"
        connection == Connection.NONE -> "Sem conexão"
        else -> "Rede não identificada"
    }
}

/** Read OS-provided state only; no scanning, SSID/MAC collection or traffic capture. */
object NetworkReader {
    fun read(context: Context): NetworkSnapshot {
        val power = context.getSystemService(PowerManager::class.java)
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val base = NetworkSnapshot(
            screenInteractive = power?.isInteractive == true,
            unlocked = keyguard?.isKeyguardLocked == false,
        )
        return try {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return base
            val active = cm.activeNetwork ?: return base.copy(connection = Connection.NONE)
            val caps = cm.getNetworkCapabilities(active) ?: return base
            val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            val connection = when {
                vpn -> Connection.UNKNOWN
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Connection.WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Connection.CELLULAR
                else -> Connection.UNKNOWN
            }
            val properties = cm.getLinkProperties(active)
            val ip = properties?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
            val defaultIpv4 = properties?.routes.orEmpty().filter { it.isDefaultRoute && it.gateway is Inet4Address }
                .mapNotNull { it.gateway?.hostAddress }
            val gateway = GatewayDiscovery.uniquePrivateIpv4(defaultIpv4)
            // Don't trust a sample if the default network changed while reading it.
            if (active != cm.activeNetwork) return base
            base.copy(
                connection = connection,
                activeNetwork = active,
                validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                vpn = vpn,
                localIp = ip.takeIf { connection == Connection.WIFI && !vpn },
                gateway = gateway.takeIf { connection == Connection.WIFI && !vpn },
            )
        } catch (_: SecurityException) {
            base
        }
    }
}
