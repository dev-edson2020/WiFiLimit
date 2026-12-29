package br.com.edson.wifilimit.domain

/** Default to accessible connectivity when enforcement or the physical network is uncertain. */
object BlockPolicy {
    fun shouldEnforce(
        armed: Boolean,
        running: Boolean,
        exhausted: Boolean,
        physicalConnection: Connection,
        validated: Boolean,
        externalVpn: Boolean,
    ): Boolean = armed && running && exhausted && validated && !externalVpn &&
        physicalConnection == Connection.WIFI
}
