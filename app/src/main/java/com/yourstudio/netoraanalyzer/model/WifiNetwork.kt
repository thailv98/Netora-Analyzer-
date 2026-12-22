package com.yourstudio.netoraanalyzer.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** One access point seen by a scan. Frequencies and widths are in MHz. */
data class WifiNetwork(
    /** Null for hidden networks. */
    val ssid: String?,
    val bssid: String,
    val rssi: Int,
    val frequency: Int,
    val centerFrequency: Int,
    val width: Int,
    val band: WifiBand,
    val security: WifiSecurity,
    val isConnected: Boolean
) {
    val channel: Int get() = band.channelOf(frequency)
    val low: Int get() = centerFrequency - width / 2
    val high: Int get() = centerFrequency + width / 2

    fun overlaps(other: WifiNetwork) =
        bssid != other.bssid && low < other.high && other.low < high
}

enum class WifiSecurity(val label: String) {
    OPEN("Open"), WEP("WEP"), WPA("WPA"), WPA2("WPA2"), WPA3("WPA3"), ENHANCED_OPEN("Enhanced Open");

    companion object {
        /** Strongest scheme named in a scan result's capabilities string. */
        fun from(capabilities: String): WifiSecurity = when {
            "SAE" in capabilities || "SUITE_B" in capabilities -> WPA3
            "RSN" in capabilities || "WPA2" in capabilities -> if ("OWE" in capabilities) ENHANCED_OPEN else WPA2
            "OWE" in capabilities -> ENHANCED_OPEN
            "WPA" in capabilities -> WPA
            "WEP" in capabilities -> WEP
            else -> OPEN
        }
    }
}

enum class SignalQuality {
    EXCELLENT, GOOD, FAIR, WEAK;

    companion object {
        fun of(rssi: Int) = when {
            rssi >= -50 -> EXCELLENT
            rssi >= -60 -> GOOD
            rssi >= -70 -> FAIR
            else -> WEAK
        }
    }
}

object WifiMath {

    /**
     * Android reports the middle of a wide channel in one of two fields, depending on the
     * width and on how the access point announces it. Falls back to the primary channel.
     */
    fun centerFrequency(primary: Int, width: Int, center0: Int, center1: Int): Int {
        if (width <= 20) return primary
        val candidates = if (width >= 160) listOf(center1, center0) else listOf(center0)
        return candidates.firstOrNull { it > 0 && abs(it - primary) < width / 2 } ?: primary
    }

    /** Candidate channel with the least competing signal power, or null without scan data. */
    fun quietestChannel(band: WifiBand, networks: List<WifiNetwork>): Int? {
        val inBand = networks.filter { it.band == band }
        if (inBand.isEmpty()) return null
        // The user's own network would move along with the channel, so it does not compete.
        val competing = inBand.filterNot { it.isConnected }
        return band.candidates.minByOrNull { channel ->
            val center = band.frequencyOf(channel)
            competing.sumOf { it.powerWithin(center - 10, center + 10) }
        }
    }

    private fun WifiNetwork.powerWithin(from: Int, to: Int): Double {
        val shared = min(high, to) - max(low, from)
        return if (shared <= 0) 0.0 else 10.0.pow(rssi / 10.0) * shared / width
    }
}
