package com.yourstudio.netoraanalyzer.ui.tools

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.yourstudio.netoraanalyzer.data.WifiRepository
import com.yourstudio.netoraanalyzer.data.WifiScan
import com.yourstudio.netoraanalyzer.model.WifiBand
import com.yourstudio.netoraanalyzer.model.WifiMath
import com.yourstudio.netoraanalyzer.model.WifiNetwork

enum class ScanStatus {
    IDLE, SCANNING,

    /** Android refused or dropped the request, so the results may be older. */
    LIMITED
}

data class WifiAnalyzerUiState(
    val scan: WifiScan = WifiScan(emptyList(), null),
    val band: WifiBand = WifiBand.GHZ_2_4,
    val status: ScanStatus = ScanStatus.IDLE,
    val supportedBands: Set<WifiBand>
) {
    val networks: List<WifiNetwork> = scan.networks.filter { it.band == band }
    val quietestChannel: Int? = WifiMath.quietestChannel(band, networks)

    fun overlapCount(network: WifiNetwork) = networks.count(network::overlaps)
}

class WifiAnalyzerViewModel(private val wifi: WifiRepository) : ViewModel() {

    private val _state = MutableStateFlow(WifiAnalyzerUiState(supportedBands = wifi.supportedBands))
    val state: StateFlow<WifiAnalyzerUiState> = _state.asStateFlow()

    private var listening: Job? = null
    private var timeout: Job? = null
    private var lastScanAt: Long? = null

    fun selectBand(band: WifiBand) = _state.update { it.copy(band = band) }

    /** Follows scans, including ones other apps request, until [stop]. */
    fun start() {
        if (listening?.isActive == true) return
        listening = viewModelScope.launch {
            launch {
                wifi.scanCompletions.collect { updated ->
                    timeout?.cancel()
                    showLatest(if (updated) ScanStatus.IDLE else ScanStatus.LIMITED)
                }
            }
            val last = lastScanAt
            if (last == null || SystemClock.elapsedRealtime() - last > AUTO_SCAN_AGE_MS) {
                scan()
            } else {
                showLatest(ScanStatus.IDLE)
            }
        }
    }

    fun stop() {
        listening?.cancel()
        timeout?.cancel()
        _state.update { it.copy(status = ScanStatus.IDLE) }
    }

    fun scan() {
        if (_state.value.status == ScanStatus.SCANNING) return
        _state.update { it.copy(status = ScanStatus.SCANNING) }
        timeout?.cancel()
        timeout = viewModelScope.launch {
            val started = withContext(Dispatchers.IO) { wifi.startScan() }
            if (started) {
                lastScanAt = SystemClock.elapsedRealtime()
                showLatest(ScanStatus.SCANNING)
                delay(SCAN_TIMEOUT_MS)
            }
            showLatest(ScanStatus.LIMITED)
        }
    }

    private suspend fun showLatest(status: ScanStatus) {
        val scan = withContext(Dispatchers.IO) { wifi.latestScan() }
        _state.update { it.copy(scan = scan, status = status) }
    }

    private companion object {
        /** Android allows four scans per two minutes; reopening the screen should not use them up. */
        const val AUTO_SCAN_AGE_MS = 30_000L
        const val SCAN_TIMEOUT_MS = 15_000L
    }
}
