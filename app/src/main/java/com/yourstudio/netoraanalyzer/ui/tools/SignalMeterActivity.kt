package com.yourstudio.netoraanalyzer.ui.tools

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.LocationPermission
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.SignalQuality
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.ui.common.color
import com.yourstudio.netoraanalyzer.ui.common.label
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.widget.DetailListView
import com.yourstudio.netoraanalyzer.ui.widget.GaugeView
import com.yourstudio.netoraanalyzer.ui.widget.MetricTileView
import com.yourstudio.netoraanalyzer.ui.widget.PlotGridView

class SignalMeterActivity :
    BaseToolActivity(ToolType.SIGNAL_METER, R.layout.content_signal_meter) {

    private val viewModel: SignalMeterViewModel by viewModels {
        viewModelFactory {
            initializer { SignalMeterViewModel(Repositories.wifi(applicationContext)) }
        }
    }

    private lateinit var plot: PlotGridView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        plot = findViewById(R.id.plotSignal)
        plot.setAxes(
            listOf(0f, 0.25f, 0.5f, 0.75f, 1f).map { PlotGridView.Tick("", it) },
            listOf(-90, -70, -50, -30).map { PlotGridView.Tick(it.toString(), level(it)) }
        )
        findViewById<View>(R.id.btnShowName).setOnClickListener { requestLocationPermission() }
        observe(viewModel.state, ::render)
    }

    override fun onReadyChanged(ready: Boolean) = render(viewModel.state.value)

    private fun render(latest: SignalUiState) {
        // The last reading must not linger after WiFi drops.
        val state = if (isReady) latest else SignalUiState()
        val link = state.link

        findViewById<GaugeView>(R.id.gaugeSignal).value = link?.rssi?.toFloat()
        findViewById<TextView>(R.id.txtSignalQuality).apply {
            isVisible = isReady
            if (link == null) {
                setText(R.string.signal_unavailable)
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            } else {
                val quality = SignalQuality.of(link.rssi)
                setText(quality.label)
                setTextColor(ContextCompat.getColor(context, quality.color))
            }
        }
        findViewById<MetricTileView>(R.id.tileMin).setValue(link?.let { state.min.toString() })
        findViewById<MetricTileView>(R.id.tileAvg).setValue(link?.let { state.average.toString() })
        findViewById<MetricTileView>(R.id.tileMax).setValue(link?.let { state.max.toString() })

        val firstSlot = SignalUiState.WINDOW - state.recent.size
        plot.setCurves(
            listOf(
                PlotGridView.Curve(
                    state.recent.mapIndexed { i, rssi ->
                        PlotGridView.Point((firstSlot + i) / (SignalUiState.WINDOW - 1f), level(rssi))
                    },
                    ContextCompat.getColor(this, R.color.accent),
                    emphasized = true
                )
            )
        )

        val hasLocation = LocationPermission.isGranted(this)
        findViewById<View>(R.id.btnShowName).isVisible = link != null && !hasLocation
        findViewById<DetailListView>(R.id.listLink).submit(
            listOf(
                getString(R.string.link_name) to link?.let {
                    it.ssid ?: getString(R.string.link_name_hidden)
                },
                getString(R.string.link_bssid) to link?.bssid,
                getString(R.string.link_speed) to link?.linkSpeedMbps?.let { getString(R.string.value_mbps, it.toString()) },
                getString(R.string.link_tx) to link?.txMbps?.let { getString(R.string.value_mbps, it.toString()) },
                getString(R.string.link_rx) to link?.rxMbps?.let { getString(R.string.value_mbps, it.toString()) },
                getString(R.string.link_frequency) to link?.frequency?.let { getString(R.string.value_mhz, it) },
                getString(R.string.link_band) to link?.band?.let { getString(it.label) },
                getString(R.string.link_channel) to link?.band?.channelOf(link.frequency ?: 0)?.toString(),
                getString(R.string.link_standard) to link?.standard
            )
        )
    }

    private fun level(rssi: Int) = ((rssi + 100) / 80f).coerceIn(0f, 1f)
}
