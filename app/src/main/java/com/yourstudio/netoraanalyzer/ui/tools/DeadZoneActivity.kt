package com.yourstudio.netoraanalyzer.ui.tools

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.HistoryKind
import com.yourstudio.netoraanalyzer.model.SignalQuality
import com.yourstudio.netoraanalyzer.model.SurveyMath
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.ui.common.Format
import com.yourstudio.netoraanalyzer.ui.common.color
import com.yourstudio.netoraanalyzer.ui.common.label
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.common.promptText
import com.yourstudio.netoraanalyzer.ui.common.showSurvey
import com.yourstudio.netoraanalyzer.ui.history.HistoryActivity
import com.yourstudio.netoraanalyzer.ui.history.HistoryDetailActivity
import com.yourstudio.netoraanalyzer.ui.widget.GaugeView
import com.yourstudio.netoraanalyzer.ui.widget.MetricTileView
import com.yourstudio.netoraanalyzer.ui.widget.PlotGridView

/** Records the signal while the user walks around, then reports where it was weak. */
class DeadZoneActivity : BaseToolActivity(ToolType.DEAD_ZONE, R.layout.content_dead_zone) {

    private val viewModel: SurveyViewModel by viewModels {
        viewModelFactory {
            initializer {
                SurveyViewModel(Repositories.wifi(applicationContext), Repositories.surveys(applicationContext))
            }
        }
    }

    private val confirmBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = confirmLeave()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        findViewById<View>(R.id.btnSurvey).setOnClickListener {
            if (viewModel.state.value == null) viewModel.start() else viewModel.stop()
        }
        findViewById<View>(R.id.btnMarkPlace).setOnClickListener {
            promptText(R.string.survey_mark, R.string.survey_mark_hint, onText = viewModel::markPlace)
        }
        findViewById<View>(R.id.btnPastSurveys).setOnClickListener {
            startActivity(HistoryActivity.intent(this, ToolType.DEAD_ZONE))
        }
        onBackPressedDispatcher.addCallback(this, confirmBack)
        observe(viewModel.state, ::render)
        observe(viewModel.events) { event ->
            when (event) {
                SurveyViewModel.Event.NotConnected -> showMessage(R.string.heatmap_connect_first)
                SurveyViewModel.Event.TooShort -> showMessage(R.string.survey_too_short)
                is SurveyViewModel.Event.Saved ->
                    startActivity(HistoryDetailActivity.intent(this, HistoryKind.SURVEY, event.id))
            }
        }
    }

    override fun onReadyChanged(ready: Boolean) {
        viewModel.setActive(ready)
        render(viewModel.state.value)
    }

    override fun onStop() {
        // Rotating keeps measuring; leaving pauses until the user returns.
        if (!isChangingConfigurations) viewModel.setActive(false)
        super.onStop()
    }

    private fun confirmLeave() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.survey_leave_title)
            .setMessage(R.string.survey_leave_message)
            .setNegativeButton(R.string.survey_keep_going, null)
            .setPositiveButton(R.string.survey_stop) { _, _ -> viewModel.stop() }
            .show()
    }

    private fun render(state: SurveyUiState?) {
        val isRunning = state != null
        confirmBack.isEnabled = isRunning
        findViewById<View>(R.id.groupSurvey).isVisible = isRunning
        findViewById<View>(R.id.btnMarkPlace).isVisible = isRunning
        findViewById<View>(R.id.cardSurveyHow).isVisible = !isRunning
        findViewById<View>(R.id.btnPastSurveys).isVisible = !isRunning
        findViewById<Button>(R.id.btnSurvey).apply {
            isEnabled = isReady || isRunning
            setText(if (isRunning) R.string.survey_stop else R.string.survey_start)
        }
        if (isRunning) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        renderSignal(state)
        findViewById<TextView>(R.id.txtSurveyPlace).apply {
            isVisible = isRunning
            text = state?.place?.let { getString(R.string.survey_place, it) } ?: getString(R.string.survey_no_place)
        }
        if (state == null) return
        findViewById<MetricTileView>(R.id.tileDuration)
            .setValue(Format.duration(state.samples.size * SurveyMath.INTERVAL_MS))
        findViewById<MetricTileView>(R.id.tileWeakZones).setValue(state.analysis.weakZones.toString())
        findViewById<MetricTileView>(R.id.tileDeadZones).setValue(state.analysis.deadZones.toString())
        findViewById<PlotGridView>(R.id.plotSurvey).showSurvey(state.samples, state.analysis.zones)
    }

    private fun renderSignal(state: SurveyUiState?) {
        val latest = state?.samples?.lastOrNull()
        val rssi = if (isReady) latest?.rssi else null
        findViewById<GaugeView>(R.id.gaugeSurvey).value = rssi?.toFloat()
        val (text, color) = when {
            state == null -> R.string.survey_ready to R.color.text_secondary
            !isReady -> R.string.survey_paused to R.color.text_secondary
            latest == null -> R.string.signal_unavailable to R.color.text_secondary
            rssi == null -> R.string.survey_disconnected to R.color.signal_weak
            else -> SignalQuality.of(rssi).let { it.label to it.color }
        }
        findViewById<TextView>(R.id.txtSurveyStatus).apply {
            setText(text)
            setTextColor(ContextCompat.getColor(context, color))
        }
    }
}
