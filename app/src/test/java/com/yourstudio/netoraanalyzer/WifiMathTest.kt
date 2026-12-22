package com.yourstudio.netoraanalyzer

import com.yourstudio.netoraanalyzer.model.WifiBand
import com.yourstudio.netoraanalyzer.model.WifiMath
import com.yourstudio.netoraanalyzer.model.WifiNetwork
import com.yourstudio.netoraanalyzer.model.WifiSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiMathTest {

    private var nextId = 0

    private fun network(
        band: WifiBand, channel: Int, rssi: Int = -50, width: Int = 20, connected: Boolean = false
    ) = WifiNetwork(
        ssid = "net", bssid = "id${nextId++}", rssi = rssi,
        frequency = band.frequencyOf(channel), centerFrequency = band.frequencyOf(channel),
        width = width, band = band, security = WifiSecurity.WPA2, isConnected = connected
    )

    @Test
    fun mapsFrequenciesToBandAndChannel() {
        mapOf(
            2412 to (WifiBand.GHZ_2_4 to 1), 2437 to (WifiBand.GHZ_2_4 to 6), 2484 to (WifiBand.GHZ_2_4 to 14),
            5180 to (WifiBand.GHZ_5 to 36), 5825 to (WifiBand.GHZ_5 to 165), 5885 to (WifiBand.GHZ_5 to 177),
            5935 to (WifiBand.GHZ_6 to 2), 5955 to (WifiBand.GHZ_6 to 1), 7115 to (WifiBand.GHZ_6 to 233)
        ).forEach { (frequency, expected) ->
            val band = WifiBand.of(frequency)!!
            assertEquals(expected, band to band.channelOf(frequency))
            assertEquals(frequency, band.frequencyOf(band.channelOf(frequency)))
        }
        assertNull(WifiBand.of(58320))
    }

    @Test
    fun findsTheMiddleOfWideChannels() {
        assertEquals(5180, WifiMath.centerFrequency(5180, 20, 0, 0))
        assertEquals(5210, WifiMath.centerFrequency(5180, 80, 5210, 0))
        // 160 MHz is announced in either field.
        assertEquals(5250, WifiMath.centerFrequency(5180, 160, 5250, 0))
        assertEquals(5250, WifiMath.centerFrequency(5180, 160, 5210, 5250))
        // Missing or impossible values fall back to the primary channel.
        assertEquals(5180, WifiMath.centerFrequency(5180, 80, 0, 0))
        assertEquals(5180, WifiMath.centerFrequency(5180, 80, 5775, 0))
    }

    @Test
    fun overlapFollowsChannelSpacing() {
        val six = network(WifiBand.GHZ_2_4, 6)
        assertTrue(six.overlaps(network(WifiBand.GHZ_2_4, 6)))
        assertTrue(six.overlaps(network(WifiBand.GHZ_2_4, 4)))
        assertFalse(six.overlaps(network(WifiBand.GHZ_2_4, 1)))
        assertFalse(six.overlaps(network(WifiBand.GHZ_2_4, 11)))
        assertFalse(six.overlaps(six))
    }

    @Test
    fun quietestChannelWeighsSignalStrength() {
        val networks = listOf(
            network(WifiBand.GHZ_2_4, 1, rssi = -40),
            network(WifiBand.GHZ_2_4, 6, rssi = -85),
            network(WifiBand.GHZ_2_4, 6, rssi = -85),
            network(WifiBand.GHZ_2_4, 11, rssi = -60)
        )
        assertEquals(6, WifiMath.quietestChannel(WifiBand.GHZ_2_4, networks))
    }

    @Test
    fun quietestChannelIgnoresOwnNetworkAndNeedsData() {
        val own = network(WifiBand.GHZ_2_4, 1, rssi = -30, connected = true)
        val other = network(WifiBand.GHZ_2_4, 6, rssi = -80)
        assertEquals(1, WifiMath.quietestChannel(WifiBand.GHZ_2_4, listOf(own, other)))
        assertNull(WifiMath.quietestChannel(WifiBand.GHZ_5, listOf(own, other)))
    }

    @Test
    fun readsSecurityFromCapabilities() {
        assertEquals(WifiSecurity.WPA2, WifiSecurity.from("[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]"))
        assertEquals(WifiSecurity.WPA3, WifiSecurity.from("[RSN-SAE-CCMP][ESS]"))
        assertEquals(WifiSecurity.WPA, WifiSecurity.from("[WPA-PSK-TKIP][ESS]"))
        assertEquals(WifiSecurity.ENHANCED_OPEN, WifiSecurity.from("[RSN-OWE-CCMP][ESS]"))
        assertEquals(WifiSecurity.OPEN, WifiSecurity.from("[ESS]"))
    }
}
