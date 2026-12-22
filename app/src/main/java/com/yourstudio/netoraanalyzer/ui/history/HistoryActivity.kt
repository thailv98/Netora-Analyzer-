package com.yourstudio.netoraanalyzer.ui.history

import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.ui.common.MenuRow
import com.yourstudio.netoraanalyzer.ui.common.MenuRowAdapter
import com.yourstudio.netoraanalyzer.ui.common.StatePanel
import com.yourstudio.netoraanalyzer.ui.common.observe
import java.text.DateFormat
import java.util.Date

class HistoryActivity : BaseActivity() {

    private val viewModel: HistoryViewModel by viewModels {
        viewModelFactory { initializer { HistoryViewModel(Repositories.history) } }
    }

    private val adapter = MenuRowAdapter()
    private lateinit var statePanel: StatePanel
    private lateinit var list: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)
        setupToolbar(R.string.title_history)

        statePanel = StatePanel(findViewById(R.id.statePanel))
        list = findViewById<RecyclerView>(R.id.rvHistory).also {
            it.layoutManager = LinearLayoutManager(this)
            it.adapter = adapter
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
        val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        adapter.submit(entries.orEmpty().map {
            MenuRow(
                it.tool.icon,
                it.summary,
                getString(R.string.history_row, getString(it.tool.title), dateFormat.format(Date(it.timestamp)))
            )
        })
    }
}
