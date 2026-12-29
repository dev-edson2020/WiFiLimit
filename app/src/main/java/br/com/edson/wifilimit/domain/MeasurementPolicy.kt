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
    fun privateRouterIpv4(address: String?): Boolean {
        val parts = address?.split('.') ?: return false
        if (parts.size != 4 || parts.any { it.isEmpty() || it.length > 3 || it.any { c -> c !in '0'..'9' } }) return false
        val octets = parts.map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return false }
        return octets[0] == 10 || (octets[0] == 172 && octets[1] in 16..31) ||
            (octets[0] == 192 && octets[1] == 168)
    }
}
