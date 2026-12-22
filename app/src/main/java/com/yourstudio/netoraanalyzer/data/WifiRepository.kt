package com.yourstudio.netoraanalyzer.data

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import com.yourstudio.netoraanalyzer.model.WifiBand
import com.yourstudio.netoraanalyzer.model.WifiLink
import com.yourstudio.netoraanalyzer.model.WifiMath
import com.yourstudio.netoraanalyzer.model.WifiNetwork
import com.yourstudio.netoraanalyzer.model.WifiSecurity

data class WifiScan(
    /** Strongest first. */
    val networks: List<WifiNetwork>,
    /** Wall-clock time of the newest sighting, or null without results. */
    val timestamp: Long?
)

interface WifiRepository {
    val supportedBands: Set<WifiBand>

    /** Emits whenever Android finishes a scan, with whether it produced new results. */
    val scanCompletions: Flow<Boolean>

    /** False when Android refuses, which it does after four scans within two minutes. */
    fun startScan(): Boolean

    /** Latest results the system holds. Empty without location permission and services. */
    fun latestScan(): WifiScan

    /** Current association once per second while collected; null when there is none. */
    val link: Flow<WifiLink?>

    fun currentLink(): WifiLink?
}

@Suppress("DEPRECATION") // startScan, connectionInfo and SSID have no replacement that covers all versions.
class AndroidWifiRepository(context: Context) : WifiRepository {

    private val appContext = context.applicationContext
    private val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val connectivity =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    override val supportedBands: Set<WifiBand>
        get() = buildSet {
            add(WifiBand.GHZ_2_4)
            if (wifi.is5GHzBandSupported) add(WifiBand.GHZ_5)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wifi.is6GHzBandSupported) {
                add(WifiBand.GHZ_6)
            }
        }

    override val scanCompletions: Flow<Boolean> =
        appContext.broadcasts(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
            .map { it.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, true) }

    override fun startScan(): Boolean = try {
        wifi.startScan()
    } catch (_: SecurityException) {
        false
    }

    @SuppressLint("MissingPermission") // Permission can be revoked at any time, so it is caught instead.
    override fun latestScan(): WifiScan {
        val results = try {
            wifi.scanResults.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
        val connectedBssid = currentLink()?.bssid
        val newest = results.maxOfOrNull { it.timestamp }
        return WifiScan(
            networks = results.mapNotNull { it.toNetwork(connectedBssid) }.sortedByDescending { it.rssi },
            timestamp = newest?.let {
                System.currentTimeMillis() - (SystemClock.elapsedRealtime() - it / 1000)
            }
        )
    }

    override val link: Flow<WifiLink?> = flow {
        while (true) {
            emit(currentLink())
            delay(POLL_INTERVAL_MS)
        }
    }.flowOn(Dispatchers.IO)

    override fun currentLink(): WifiLink? {
        val info = wifi.connectionInfo?.takeIf { it.isAssociated() } ?: activeWifiInfo() ?: return null
        val atLeastQ = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        return WifiLink(
            rssi = info.rssi,
            ssid = info.ssid?.removeSurrounding("\"")
                ?.takeUnless { it.isEmpty() || it == UNKNOWN_SSID },
            bssid = info.bssid?.takeUnless { it == REDACTED_BSSID },
            frequency = info.frequency.takeIf { it > 0 },
            linkSpeedMbps = info.linkSpeed.takeIf { it > 0 },
            txMbps = if (atLeastQ) info.txLinkSpeedMbps.takeIf { it > 0 } else null,
            rxMbps = if (atLeastQ) info.rxLinkSpeedMbps.takeIf { it > 0 } else null,
            standard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) standardName(info.wifiStandard) else null
        )
    }

    /** Newer route to the same data, for devices where the legacy call returns nothing. */
    private fun activeWifiInfo(): WifiInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val info = connectivity.getNetworkCapabilities(connectivity.activeNetwork)?.transportInfo
        return (info as? WifiInfo)?.takeIf { it.isAssociated() }
    }

    private fun WifiInfo.isAssociated() = rssi in VALID_RSSI && (frequency > 0 || linkSpeed > 0)

    private fun ScanResult.toNetwork(connectedBssid: String?): WifiNetwork? {
        val band = WifiBand.of(frequency) ?: return null
        val address = BSSID ?: return null
        val width = when (channelWidth) {
            ScanResult.CHANNEL_WIDTH_40MHZ -> 40
            ScanResult.CHANNEL_WIDTH_80MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 80
            ScanResult.CHANNEL_WIDTH_160MHZ -> 160
            ScanResult.CHANNEL_WIDTH_320MHZ -> 320
            else -> 20
        }
        return WifiNetwork(
            ssid = SSID?.takeUnless { it.isBlank() },
            bssid = address,
            rssi = level,
            frequency = frequency,
            centerFrequency = WifiMath.centerFrequency(frequency, width, centerFreq0, centerFreq1),
            width = width,
            band = band,
            security = WifiSecurity.from(capabilities.orEmpty()),
            isConnected = address.equals(connectedBssid, ignoreCase = true)
        )
    }

    private fun standardName(standard: Int): String? = when (standard) {
        ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g"
        ScanResult.WIFI_STANDARD_11N -> "WiFi 4 (802.11n)"
        ScanResult.WIFI_STANDARD_11AC -> "WiFi 5 (802.11ac)"
        ScanResult.WIFI_STANDARD_11AX -> "WiFi 6 (802.11ax)"
        ScanResult.WIFI_STANDARD_11BE -> "WiFi 7 (802.11be)"
        else -> null
    }

    private companion object {
        const val POLL_INTERVAL_MS = 1_000L
        const val UNKNOWN_SSID = "<unknown ssid>"
        const val REDACTED_BSSID = "02:00:00:00:00:00"

        /** Android uses -127 for "no reading". */
        val VALID_RSSI = -126..0
    }
}
