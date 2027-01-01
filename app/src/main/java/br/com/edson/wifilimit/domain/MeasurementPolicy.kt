package br.com.edson.wifilimit.domain

/** Count only the default, physical Wi-Fi network with validated Internet. */
object MeasurementPolicy {
    fun connectionForQuota(connection: Connection, validated: Boolean, vpn: Boolean): Connection =
        when {
            vpn -> Connection.UNKNOWN
            connection == Connection.WIFI && !validated -> Connection.NONE
            else -> connection
        }

    /** Only offer router administration for a syntactically valid private IPv4 gateway. */
    fun privateRouterIpv4(address: String?): Boolean = GatewayDiscovery.privateIpv4(address)
}
