package com.yourstudio.netoraanalyzer.ui.tools

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.BufferbloatGrade
import com.yourstudio.netoraanalyzer.model.BufferbloatProgress
import com.yourstudio.netoraanalyzer.model.BufferbloatResult
import com.yourstudio.netoraanalyzer.model.SpeedTestPhase
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.ui.common.Format
import com.yourstudio.netoraanalyzer.ui.common.color
import com.yourstudio.netoraanalyzer.ui.common.confirmMeteredTest
import com.yourstudio.netoraanalyzer.ui.common.message
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.common.showLatency
import com.yourstudio.netoraanalyzer.ui.history.ReportFactory
import com.yourstudio.netoraanalyzer.ui.widget.DetailListView
import com.yourstudio.netoraanalyzer.ui.widget.MetricTileView
import com.yourstudio.netoraanalyzer.ui.widget.PlotGridView

class BufferbloatActivity : BaseToolActivity(ToolType.BUFFERBLOAT, R.layout.content_bufferbloat) {

    private val viewModel: BufferbloatViewModel by viewModels {
        viewModelFactory {
            initializer {
                BufferbloatViewModel(
                    Repositories.speedTest(applicationContext),
                    Repositories.network(applicationContext),
                    Repositories.history(applicationContext)
                )
            }
        }
    }

    private lateinit var btnStart: Button
    private lateinit var txtStatus: TextView
    private lateinit var progressBar: LinearProgressIndicator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        btnStart = findViewById(R.id.btnBloat)
        txtStatus = findViewById(R.id.txtBloatStatus)
        progressBar = findViewById(R.id.barBloat)
        findViewById<DetailListView>(R.id.listCriteria).submit(
            BufferbloatGrade.entries.map { grade ->
                grade.name to (grade.limitMs?.let { getString(R.string.bloat_below, it) }
                    ?: getString(R.string.bloat_from, BufferbloatGrade.D.limitMs))
            }
        )
        btnStart.setOnClickListener {
            when {
                viewModel.state.value is BufferbloatUiState.Running -> viewModel.cancel()
                viewModel.isMetered() -> confirmMeteredTest(viewModel::start)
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

    private fun render(state: BufferbloatUiState) {
        val isRunning = state is BufferbloatUiState.Running
        btnStart.isEnabled = isReady || isRunning
        btnStart.setText(
            when (state) {
                is BufferbloatUiState.Running -> R.string.action_stop_test
                BufferbloatUiState.Idle -> R.string.action_start_test
                else -> R.string.action_test_again
            }
        )
        progressBar.isInvisible = !isRunning
        if (isRunning) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        val result = (state as? BufferbloatUiState.Finished)?.result
        renderGrade(result)
        when (state) {
            BufferbloatUiState.Idle -> {
                txtStatus.setText(R.string.speed_idle)
                renderValues(BufferbloatProgress())
            }
            is BufferbloatUiState.Running -> {
                txtStatus.setText(
                    when (state.progress.phase) {
                        SpeedTestPhase.LATENCY -> R.string.bloat_phase_idle
                        SpeedTestPhase.DOWNLOAD -> R.string.bloat_phase_download
                        else -> R.string.bloat_phase_upload
                    }
                )
                progressBar.setProgressCompat((state.progress.fraction * 100).toInt(), true)
                renderValues(state.progress)
            }
            is BufferbloatUiState.Finished -> {
                txtStatus.setText(state.result.grade.message)
                renderValues(
                    BufferbloatProgress(
                        idleMs = state.result.idleMs,
                        downloadMs = state.result.downloadMs,
                        uploadMs = state.result.uploadMs,
                        samples = state.result.samples
                    )
                )
            }
            is BufferbloatUiState.Failed -> {
                txtStatus.setText(
                    when (state.reason) {
                        SpeedTestUiState.Reason.NETWORK -> R.string.speed_failed_network
                        SpeedTestUiState.Reason.SERVER_BUSY -> R.string.speed_failed_busy
                        SpeedTestUiState.Reason.INTERRUPTED -> R.string.speed_failed_interrupted
                    }
                )
                renderValues(BufferbloatProgress())
            }
        }
    }

    private fun renderGrade(result: BufferbloatResult?) {
        findViewById<TextView>(R.id.txtGrade).apply {
            text = result?.grade?.name ?: getString(R.string.no_value)
            contentDescription = result?.let { getString(R.string.bloat_grade, it.grade.name) }
                ?: getString(R.string.no_reading)
            setTextColor(ContextCompat.getColor(context, result?.grade?.color ?: R.color.text_secondary))
        }
        findViewById<View>(R.id.cardBloatDetails).isVisible = result != null
        result?.let { findViewById<DetailListView>(R.id.listBloat).submit(ReportFactory(this).bufferbloatRows(it)) }
    }

    private fun renderValues(progress: BufferbloatProgress) {
        findViewById<MetricTileView>(R.id.tileIdle).setValue(progress.idleMs?.let(Format::ms))
        findViewById<MetricTileView>(R.id.tileLoadedDown).setValue(progress.downloadMs?.let(Format::ms))
        findViewById<MetricTileView>(R.id.tileLoadedUp).setValue(progress.uploadMs?.let(Format::ms))
        findViewById<PlotGridView>(R.id.plotBloat).showLatency(progress.samples)
    }
}
