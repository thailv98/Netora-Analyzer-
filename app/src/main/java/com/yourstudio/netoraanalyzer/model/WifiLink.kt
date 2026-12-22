package com.yourstudio.netoraanalyzer.model

/** Live details of the current WiFi association. Null fields were withheld by Android. */
data class WifiLink(
    val rssi: Int,
    val ssid: String?,
    val bssid: String?,
    val frequency: Int?,
    val linkSpeedMbps: Int?,
    val txMbps: Int?,
    val rxMbps: Int?,
    val standard: String?
) {
    val band: WifiBand? get() = frequency?.let(WifiBand::of)
}
