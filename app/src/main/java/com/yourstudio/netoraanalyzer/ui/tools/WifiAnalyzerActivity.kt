package com.yourstudio.netoraanalyzer.ui.tools

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.model.WifiBand
import com.yourstudio.netoraanalyzer.model.WifiNetwork
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.widget.PlotGridView
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.pow

class WifiAnalyzerActivity :
    BaseToolActivity(ToolType.WIFI_ANALYZER, R.layout.content_wifi_analyzer) {

    private val viewModel: WifiAnalyzerViewModel by viewModels {
        viewModelFactory {
            initializer { WifiAnalyzerViewModel(Repositories.wifi(applicationContext)) }
        }
    }

    private val adapter = WifiNetworkAdapter()
    private val timeFormat = DateFormat.getTimeInstance(DateFormat.MEDIUM)
    private val bandChips = mapOf(
        WifiBand.GHZ_2_4 to R.id.chipBand24,
        WifiBand.GHZ_5 to R.id.chipBand5,
        WifiBand.GHZ_6 to R.id.chipBand6
    )
    private lateinit var plot: PlotGridView
    private lateinit var btnScan: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        plot = findViewById(R.id.plotChannels)
        btnScan = findViewById(R.id.btnScan)
        btnScan.setOnClickListener { viewModel.scan() }
        findViewById<RecyclerView>(R.id.rvNetworks).let {
            it.layoutManager = LinearLayoutManager(this)
            it.adapter = adapter
            it.itemAnimator = null
        }
        bandChips.forEach { (band, id) ->
            findViewById<Chip>(id).apply {
                isSaveEnabled = false // The view model owns the selection.
                setOnClickListener { viewModel.selectBand(band) }
            }
        }
        observe(viewModel.state, ::render)
    }

    override fun onReadyChanged(ready: Boolean) {
        if (ready) viewModel.start() else viewModel.stop()
        render(viewModel.state.value)
    }

    override fun onStop() {
        viewModel.stop()
        super.onStop()
    }

    private fun render(state: WifiAnalyzerUiState) {
        val isScanning = state.status == ScanStatus.SCANNING
        bandChips.forEach { (band, id) -> findViewById<Chip>(id).isChecked = band == state.band }
        btnScan.isEnabled = isReady && !isScanning
        btnScan.setText(if (isScanning) R.string.wifi_scanning else R.string.action_scan)

        // Results from before WiFi or the permission was switched off would pass as current.
        val networks = if (isReady) state.networks else emptyList()
        val isSupported = state.band in state.supportedBands
        findViewById<TextView>(R.id.txtScanStatus).text = scanStatus(state)
        findViewById<TextView>(R.id.txtQuietest).apply {
            val channel = state.quietestChannel.takeIf { networks.isNotEmpty() }
            isVisible = channel != null
            text = getString(R.string.wifi_quietest, channel, state.band.candidates.joinToString(", "))
        }
        findViewById<TextView>(R.id.txtNetworksEmpty).apply {
            isVisible = networks.isEmpty()
            text = when {
                !isSupported -> getString(R.string.wifi_band_unsupported, getString(state.band.label))
                !isReady -> getString(R.string.wifi_networks_empty)
                isScanning -> getString(R.string.wifi_scanning)
                else -> getString(R.string.wifi_band_empty, getString(state.band.label))
            }
        }
        findViewById<TextView>(R.id.txtNetworksTitle).text =
            if (networks.isEmpty()) getString(R.string.wifi_networks)
            else getString(R.string.wifi_networks_count, networks.size)
        adapter.submitList(networks.map { WifiNetworkRow(it, state.overlapCount(it)) })
        renderPlot(state.band, networks)
    }

    private fun scanStatus(state: WifiAnalyzerUiState): String {
        val time = state.scan.timestamp?.let { timeFormat.format(Date(it)) }
        return when {
            !isReady -> getString(R.string.wifi_networks_empty)
            state.status == ScanStatus.LIMITED && time != null -> getString(R.string.wifi_scan_limited, time)
            state.status == ScanStatus.LIMITED -> getString(R.string.wifi_scan_limited_empty)
            time != null -> getString(R.string.wifi_scan_time, time)
            else -> getString(R.string.wifi_scanning)
        }
    }

    // ---- Channel chart

    private fun renderPlot(band: WifiBand, networks: List<WifiNetwork>) {
        plot.setAxes(
            band.tickChannels.map { PlotGridView.Tick(it.toString(), band.position(band.frequencyOf(it).toFloat())) },
            listOf(-90, -70, -50, -30).map { PlotGridView.Tick(it.toString(), level(it)) }
        )
        val labelled = networks.take(MAX_LABELS).toSet()
        // The strongest come first in the list and should be drawn last, on top.
        plot.setCurves(networks.asReversed().map { network ->
            PlotGridView.Curve(
                points = outline(network),
                color = colorOf(network),
                label = network.ssid.takeIf { network in labelled || network.isConnected },
                emphasized = network.isConnected
            )
        })
        plot.contentDescription = resources.getQuantityString(
            R.plurals.wifi_plot_description, networks.size, networks.size, getString(band.label)
        )
    }

    /** Flat-topped hump across the frequencies the network occupies. */
    private fun outline(network: WifiNetwork): List<PlotGridView.Point> = (0..OUTLINE_STEPS).map { step ->
        val offset = step * 2f / OUTLINE_STEPS - 1 // -1 to 1
        PlotGridView.Point(
            network.band.position(network.centerFrequency + offset * network.width / 2f),
            level(network.rssi) * (1 - abs(offset).pow(4))
        )
    }

    private fun WifiBand.position(frequency: Float) =
        (frequency - axis.first) / (axis.last - axis.first)

    private fun level(rssi: Int) = ((rssi - MIN_DBM) / (MAX_DBM - MIN_DBM)).coerceIn(0.02f, 1f)

    /** Stable per access point, so a network keeps its color between scans. */
    private fun colorOf(network: WifiNetwork): Int =
        if (network.isConnected) ContextCompat.getColor(this, R.color.accent)
        else Color.HSVToColor(
            if (isNight) floatArrayOf(hueOf(network.bssid), 0.5f, 0.95f)
            else floatArrayOf(hueOf(network.bssid), 0.9f, 0.55f)
        )

    private val isNight
        get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    /** Addresses of one router differ by a digit; the multiplier spreads them over the color wheel. */
    private fun hueOf(bssid: String) = ((bssid.hashCode() * -1640531527) ushr 1) % 360f

    private companion object {
        const val MAX_LABELS = 5
        const val OUTLINE_STEPS = 24
        const val MIN_DBM = -100f
        const val MAX_DBM = -20f
    }
}
