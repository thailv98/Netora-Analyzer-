package com.yourstudio.netoraanalyzer.ui.tools

import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.view.isInvisible
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.SpeedTestPhase
import com.yourstudio.netoraanalyzer.model.SpeedTestProgress
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.ui.common.Format
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.widget.GaugeView
import com.yourstudio.netoraanalyzer.ui.widget.MetricTileView

class SpeedTestActivity : BaseToolActivity(ToolType.SPEED_TEST, R.layout.content_speed_test) {

    private val viewModel: SpeedTestViewModel by viewModels {
        viewModelFactory {
            initializer {
                SpeedTestViewModel(
                    Repositories.speedTest(applicationContext),
                    Repositories.network(applicationContext),
                    Repositories.history(applicationContext)
                )
            }
        }
    }

    private lateinit var gauge: GaugeView
    private lateinit var btnStart: Button
    private lateinit var txtPhase: TextView
    private lateinit var progressBar: LinearProgressIndicator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gauge = findViewById(R.id.gaugeSpeed)
        btnStart = findViewById(R.id.btnStartTest)
        txtPhase = findViewById(R.id.txtTestPhase)
        progressBar = findViewById(R.id.barTestProgress)
        btnStart.setOnClickListener {
            when {
                viewModel.state.value is SpeedTestUiState.Running -> viewModel.cancel()
                viewModel.isMetered() -> confirmMetered()
                else -> viewModel.start()
            }
        }
        observe(viewModel.state, ::render)
    }

    override fun onReadyChanged(ready: Boolean) = render(viewModel.state.value)

    override fun onStop() {
        if (!isChangingConfigurations) viewModel.interrupt()
        super.onStop()
    }

    private fun confirmMetered() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.speed_metered_title)
            .setMessage(R.string.speed_metered_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_start_test) { _, _ -> viewModel.start() }
            .show()
    }

    private fun render(state: SpeedTestUiState) {
        val isRunning = state is SpeedTestUiState.Running
        btnStart.isEnabled = isReady || isRunning
        btnStart.setText(
            when (state) {
                is SpeedTestUiState.Running -> R.string.action_stop_test
                SpeedTestUiState.Idle -> R.string.action_start_test
                else -> R.string.action_test_again
            }
        )
        progressBar.isInvisible = !isRunning
        if (isRunning) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        when (state) {
            SpeedTestUiState.Idle -> {
                txtPhase.setText(R.string.speed_idle)
                renderValues(SpeedTestProgress())
            }
            is SpeedTestUiState.Running -> {
                txtPhase.setText(
                    when (state.progress.phase) {
                        SpeedTestPhase.LATENCY -> R.string.speed_phase_latency
                        SpeedTestPhase.DOWNLOAD -> R.string.speed_phase_download
                        else -> R.string.speed_phase_upload
                    }
                )
                progressBar.setProgressCompat((state.progress.fraction * 100).toInt(), true)
                renderValues(state.progress)
            }
            is SpeedTestUiState.Finished -> {
                txtPhase.setText(R.string.speed_done)
                val result = state.result
                renderValues(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.DONE,
                        currentMbps = result.downloadMbps,
                        pingMs = result.pingMs,
                        jitterMs = result.jitterMs,
                        packetLoss = result.packetLoss,
                        downloadMbps = result.downloadMbps,
                        uploadMbps = result.uploadMbps
                    )
                )
            }
            is SpeedTestUiState.Failed -> {
                txtPhase.setText(
                    when (state.reason) {
                        SpeedTestUiState.Reason.NETWORK -> R.string.speed_failed_network
                        SpeedTestUiState.Reason.SERVER_BUSY -> R.string.speed_failed_busy
                        SpeedTestUiState.Reason.INTERRUPTED -> R.string.speed_failed_interrupted
                    }
                )
                renderValues(SpeedTestProgress())
            }
        }
    }

    private fun renderValues(progress: SpeedTestProgress) {
        gauge.valueText = progress.currentMbps?.let(Format::mbps)
        gauge.value = progress.currentMbps?.toFloat()
        tile(R.id.tileDownload, progress.downloadMbps?.let(Format::mbps))
        tile(R.id.tileUpload, progress.uploadMbps?.let(Format::mbps))
        tile(R.id.tilePing, progress.pingMs?.let(Format::ms))
        tile(R.id.tileJitter, progress.jitterMs?.let(Format::ms))
        tile(R.id.tileLoss, progress.packetLoss?.let(Format::percent))
    }

    private fun tile(id: Int, value: String?) = findViewById<MetricTileView>(id).setValue(value)
}
