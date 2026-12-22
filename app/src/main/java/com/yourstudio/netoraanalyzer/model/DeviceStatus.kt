package com.yourstudio.netoraanalyzer.model

/** Everything outside the app that decides whether a tool can run. */
data class DeviceStatus(
    val connection: ConnectionState,
    val isWifiEnabled: Boolean,
    /** Associated with an access point, even when another network carries the traffic. */
    val isWifiConnected: Boolean,
    val isLocationEnabled: Boolean
)
