package com.yourstudio.netoraanalyzer.ui.tools

import android.os.Bundle
import com.google.android.material.chip.ChipGroup
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.ui.widget.PlotGridView

class WifiAnalyzerActivity :
    BaseToolActivity(ToolType.WIFI_ANALYZER, R.layout.content_wifi_analyzer) {

    private lateinit var bands: ChipGroup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bands = findViewById(R.id.chipsBand)
        bands.setOnCheckedStateChangeListener { _, _ -> showBandAxis() }
        showBandAxis()
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        showBandAxis()
    }

    private fun showBandAxis() {
        val channels = when (bands.checkedChipId) {
            R.id.chipBand5 -> listOf("36", "52", "100", "116", "132", "149", "165")
            R.id.chipBand6 -> listOf("1", "49", "97", "145", "193", "233")
            else -> listOf("1", "3", "5", "7", "9", "11", "13")
        }
        findViewById<PlotGridView>(R.id.plotChannels)
            .setAxes(channels, listOf("-30", "-50", "-70", "-90"))
    }
}
