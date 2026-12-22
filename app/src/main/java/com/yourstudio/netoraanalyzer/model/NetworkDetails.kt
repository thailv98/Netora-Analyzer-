package com.yourstudio.netoraanalyzer.model

/** The active network as reported by the system. Empty or null values were not provided. */
data class NetworkDetails(
    val connection: ConnectionState,
    val isVpn: Boolean = false,
    /** Android confirmed that the network reaches the internet. */
    val isValidated: Boolean = false,
    val isMetered: Boolean = false,
    val interfaceName: String? = null,
    val ipv4: List<String> = emptyList(),
    val ipv6: List<String> = emptyList(),
    val gateways: List<String> = emptyList(),
    val dnsServers: List<String> = emptyList(),
    /** Null when unknown to this Android version. */
    val privateDns: Boolean? = null,
    val mtu: Int? = null
)
