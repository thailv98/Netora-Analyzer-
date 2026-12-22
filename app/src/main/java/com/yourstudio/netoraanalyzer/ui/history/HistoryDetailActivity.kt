package com.yourstudio.netoraanalyzer.ui.history

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.HistoryEntry
import com.yourstudio.netoraanalyzer.model.HistoryKind
import com.yourstudio.netoraanalyzer.model.SurveyMath
import com.yourstudio.netoraanalyzer.model.SurveySample
import com.yourstudio.netoraanalyzer.ui.common.Sharing
import com.yourstudio.netoraanalyzer.ui.common.StatePanel
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.common.showLatency
import com.yourstudio.netoraanalyzer.ui.common.showSurvey
import com.yourstudio.netoraanalyzer.ui.premium.PremiumGate
import com.yourstudio.netoraanalyzer.ui.widget.DetailListView
import com.yourstudio.netoraanalyzer.ui.widget.PlotGridView
import kotlinx.coroutines.launch
import java.io.IOException

/** Full results of one saved test, survey or lookup. */
class HistoryDetailActivity : BaseActivity() {

    private val viewModel: HistoryDetailViewModel by viewModels {
        viewModelFactory {
            initializer {
                HistoryDetailViewModel(
                    Repositories.history(applicationContext),
                    HistoryKind.valueOf(intent.getStringExtra(EXTRA_KIND)!!),
                    intent.getLongExtra(EXTRA_ID, 0)
                )
            }
        }
    }

    private lateinit var statePanel: StatePanel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history_detail)
        setupToolbar(R.string.utility_results)
        statePanel = StatePanel(findViewById(R.id.statePanel))
        findViewById<ImageButton>(R.id.btnToolbarAction).apply {
            setImageResource(R.drawable.ic_delete)
            contentDescription = getString(R.string.action_delete)
            setOnClickListener { confirmDelete() }
        }
        observe(viewModel.state, ::render)
    }

    // Premium may have been bought in the meantime.
    override fun onResume() {
        super.onResume()
        render(viewModel.state.value)
    }

    private fun render(state: HistoryDetailState) {
        val entry = (state as? HistoryDetailState.Loaded)?.entry
        findViewById<View>(R.id.btnToolbarAction).isVisible = entry != null
        findViewById<View>(R.id.btnShareReport).isVisible = entry != null
        when (state) {
            HistoryDetailState.Loading -> statePanel.showLoading()
            HistoryDetailState.Gone -> finish()
            is HistoryDetailState.Loaded -> {
                statePanel.hide()
                show(state.entry)
            }
        }
    }

    private fun show(entry: HistoryEntry) {
        val report = ReportFactory(this).create(entry)
        findViewById<TextView>(R.id.txtReportTitle).text = report.title
        findViewById<TextView>(R.id.txtReportSubtitle).text = report.subtitle

        val container = findViewById<ViewGroup>(R.id.reportSections)
        container.removeAllViews()
        report.sections.forEach { section ->
            val view = layoutInflater.inflate(R.layout.item_report_section, container, false)
            view.findViewById<TextView>(R.id.txtSectionTitle).text = section.title
            view.findViewById<DetailListView>(R.id.listSection).submit(section.rows)
            container.addView(view)
        }
        showChart(entry)

        findViewById<View>(R.id.btnShareReport).setOnClickListener {
            openExternal(Sharing.text(report.title, report.asText(this)))
        }
        findViewById<TextView>(R.id.btnExportReport).apply {
            isVisible = entry is HistoryEntry.Survey
            text = PremiumGate.label(this@HistoryDetailActivity, R.string.action_export_csv)
            setOnClickListener {
                if (entry is HistoryEntry.Survey) PremiumGate.run(this@HistoryDetailActivity) { export(entry) }
            }
        }
    }

    private fun showChart(entry: HistoryEntry) {
        val plot = findViewById<PlotGridView>(R.id.plotReport)
        val title = findViewById<TextView>(R.id.txtReportChart)
        val note = findViewById<TextView>(R.id.txtReportChartNote)
        findViewById<View>(R.id.cardReportChart).isVisible = when (entry) {
            is HistoryEntry.Survey -> {
                title.setText(R.string.survey_chart)
                note.setText(R.string.survey_chart_note)
                plot.showSurvey(entry.samples, SurveyMath.analyze(entry.samples).zones)
                true
            }
            is HistoryEntry.Bufferbloat -> {
                title.setText(R.string.bloat_chart)
                note.setText(R.string.bloat_chart_note)
                plot.showLatency(entry.result.samples)
                entry.result.samples.isNotEmpty()
            }
            else -> false
        }
    }

    private fun export(survey: HistoryEntry.Survey) {
        lifecycleScope.launch {
            try {
                openExternal(Sharing.csv(this@HistoryDetailActivity, "survey-${survey.id}", surveyRows(survey.samples)))
            } catch (_: IOException) {
                showMessage(R.string.error_share)
            }
        }
    }

    private fun surveyRows(samples: List<SurveySample>): List<List<Any?>> =
        listOf(listOf("seconds", "rssi_dbm", "place", "bssid")) +
            samples.map { listOf(it.offsetMs / 1_000, it.rssi, it.place, it.bssid) }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.history_delete_title)
            .setMessage(R.string.history_delete_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> viewModel.delete() }
            .show()
    }

    companion object {
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_ID = "id"

        fun intent(context: Context, kind: HistoryKind, id: Long): Intent =
            Intent(context, HistoryDetailActivity::class.java).putExtra(EXTRA_KIND, kind.name).putExtra(EXTRA_ID, id)
    }
}
