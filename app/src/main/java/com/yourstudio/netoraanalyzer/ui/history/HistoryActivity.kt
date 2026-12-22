package com.yourstudio.netoraanalyzer.ui.history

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
import com.yourstudio.netoraanalyzer.ui.common.Format
import com.yourstudio.netoraanalyzer.ui.common.MenuRow
import com.yourstudio.netoraanalyzer.ui.common.MenuRowAdapter
import com.yourstudio.netoraanalyzer.ui.common.StatePanel
import com.yourstudio.netoraanalyzer.ui.common.label
import com.yourstudio.netoraanalyzer.ui.common.observe
import java.text.DateFormat
import java.util.Date

class HistoryActivity : BaseActivity() {

    private val viewModel: HistoryViewModel by viewModels {
        viewModelFactory { initializer { HistoryViewModel(Repositories.history(applicationContext)) } }
    }

    private val adapter = MenuRowAdapter()
    private lateinit var statePanel: StatePanel
    private lateinit var list: View
    private lateinit var btnClear: ImageButton
    private val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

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
        (listOf(null) + ToolType.entries).forEach { tool ->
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
        // Clearing removes everything, so it is only offered while everything is in view.
        btnClear.isVisible = state.filter == null && !entries.isNullOrEmpty()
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
        adapter.submit(entries.orEmpty().map {
            MenuRow(
                it.tool.icon,
                getString(
                    R.string.history_speed,
                    Format.mbps(it.speed.downloadMbps),
                    Format.mbps(it.speed.uploadMbps)
                ),
                getString(R.string.history_row, getString(it.speed.connection.label), dateFormat.format(Date(it.timestamp)))
            ) { showDetails(it) }
        })
    }

    private fun showDetails(entry: HistoryEntry) {
        val speed = entry.speed
        val lines = listOf(
            R.string.metric_download to getString(R.string.value_mbps, Format.mbps(speed.downloadMbps)),
            R.string.metric_upload to getString(R.string.value_mbps, Format.mbps(speed.uploadMbps)),
            R.string.metric_ping to getString(R.string.value_ms, Format.ms(speed.pingMs)),
            R.string.metric_jitter to getString(R.string.value_ms, Format.ms(speed.jitterMs)),
            R.string.metric_packet_loss to (speed.packetLoss
                ?.let { getString(R.string.value_percent, Format.percent(it)) }
                ?: getString(R.string.value_not_supported)),
            R.string.net_type to getString(speed.connection.label),
            R.string.history_date to dateFormat.format(Date(entry.timestamp))
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(entry.tool.title)
            .setMessage(lines.joinToString("\n") { (label, value) ->
                getString(R.string.detail_line, getString(label), value)
            })
            .setNegativeButton(R.string.action_delete) { _, _ -> viewModel.delete(entry) }
            .setPositiveButton(R.string.action_close, null)
            .show()
    }

    private fun confirmClear() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.history_clear)
            .setMessage(R.string.history_clear_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> viewModel.clear() }
            .show()
    }
}
