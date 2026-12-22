package com.yourstudio.netoraanalyzer.ui.history

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.HistoryEntry
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.ui.common.MenuRow
import com.yourstudio.netoraanalyzer.ui.common.MenuRowAdapter
import com.yourstudio.netoraanalyzer.ui.common.StatePanel
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.tools.HeatmapEditorActivity

class HistoryActivity : BaseActivity() {

    private val viewModel: HistoryViewModel by viewModels {
        viewModelFactory {
            initializer {
                HistoryViewModel(
                    Repositories.history(applicationContext),
                    Repositories.surveys(applicationContext),
                    ToolType.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_FILTER) }
                )
            }
        }
    }

    private val adapter = MenuRowAdapter()
    private lateinit var statePanel: StatePanel
    private lateinit var list: View
    private lateinit var btnClear: ImageButton
    private val reports by lazy { ReportFactory(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)
        setupToolbar(R.string.title_history)

        statePanel = StatePanel(findViewById(R.id.statePanel))
        list = findViewById<RecyclerView>(R.id.rvHistory).also {
            it.layoutManager = LinearLayoutManager(this)
            it.adapter = adapter
        }
        btnClear = findViewById<ImageButton>(R.id.btnToolbarAction).apply {
            setImageResource(R.drawable.ic_delete)
            contentDescription = getString(R.string.history_clear)
            setOnClickListener { confirmClear() }
        }
        setupFilters()
        observe(viewModel.state, ::render)
    }

    private fun setupFilters() {
        val group = findViewById<ChipGroup>(R.id.chipsFilter)
        val selected = viewModel.state.value.filter
        (listOf(null) + ToolType.entries.filter { it.savesResults }).forEach { tool ->
            val chip = layoutInflater.inflate(R.layout.item_filter_chip, group, false) as Chip
            chip.id = View.generateViewId()
            chip.isSaveEnabled = false // The view model owns the selection.
            chip.setText(tool?.title ?: R.string.filter_all)
            chip.setOnClickListener { viewModel.setFilter(tool) }
            group.addView(chip)
            if (tool == selected) group.check(chip.id)
        }
    }

    private fun render(state: HistoryUiState) {
        val entries = state.entries
        list.isVisible = !entries.isNullOrEmpty()
        // Clearing removes every kind of result, so it is only offered while everything is in view.
        btnClear.isVisible = state.filter == null && entries.orEmpty().any { it !is HistoryEntry.Heatmap }
        when {
            entries == null -> statePanel.showLoading()
            entries.isEmpty() -> statePanel.show(
                R.drawable.ic_history,
                getString(R.string.history_empty_title),
                state.filter?.let { getString(R.string.history_empty_filtered, getString(it.title)) }
                    ?: getString(R.string.history_empty_message)
            )
            else -> statePanel.hide()
        }
        adapter.submit(entries.orEmpty().map { entry ->
            val (title, subtitle) = reports.summary(entry)
            MenuRow(entry.tool.icon, title, subtitle) { open(entry) }
        })
    }

    private fun open(entry: HistoryEntry) = startActivity(
        if (entry is HistoryEntry.Heatmap) HeatmapEditorActivity.intent(this, entry.id)
        else HistoryDetailActivity.intent(this, entry.kind, entry.id)
    )

    private fun confirmClear() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.history_clear)
            .setMessage(R.string.history_clear_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> viewModel.clear() }
            .show()
    }

    companion object {
        private const val EXTRA_FILTER = "filter"

        fun intent(context: Context, filter: ToolType): Intent =
            Intent(context, HistoryActivity::class.java).putExtra(EXTRA_FILTER, filter.name)
    }
}
