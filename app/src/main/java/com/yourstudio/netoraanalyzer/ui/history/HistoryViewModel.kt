package com.yourstudio.netoraanalyzer.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.yourstudio.netoraanalyzer.data.HistoryRepository
import com.yourstudio.netoraanalyzer.model.HistoryEntry
import com.yourstudio.netoraanalyzer.model.ToolType

data class HistoryUiState(
    val filter: ToolType? = null,
    /** Null while loading. */
    val entries: List<HistoryEntry>? = null
)

class HistoryViewModel(private val repository: HistoryRepository) : ViewModel() {

    private val filter = MutableStateFlow<ToolType?>(null)

    val state: StateFlow<HistoryUiState> =
        combine(repository.entries, filter) { entries, tool ->
            HistoryUiState(tool, entries.filter { tool == null || it.tool == tool })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    /** Null shows every tool. */
    fun setFilter(tool: ToolType?) {
        filter.value = tool
    }

    fun delete(entry: HistoryEntry) {
        viewModelScope.launch { repository.delete(entry.id) }
    }

    fun clear() {
        viewModelScope.launch { repository.clear() }
    }
}
