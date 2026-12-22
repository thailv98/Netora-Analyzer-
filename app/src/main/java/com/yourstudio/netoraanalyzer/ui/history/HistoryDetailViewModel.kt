package com.yourstudio.netoraanalyzer.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.yourstudio.netoraanalyzer.data.HistoryRepository
import com.yourstudio.netoraanalyzer.model.HistoryEntry
import com.yourstudio.netoraanalyzer.model.HistoryKind

sealed interface HistoryDetailState {
    data object Loading : HistoryDetailState
    data object Gone : HistoryDetailState
    data class Loaded(val entry: HistoryEntry) : HistoryDetailState
}

class HistoryDetailViewModel(
    private val repository: HistoryRepository,
    private val kind: HistoryKind,
    private val id: Long
) : ViewModel() {

    private val _state = MutableStateFlow<HistoryDetailState>(HistoryDetailState.Loading)
    val state: StateFlow<HistoryDetailState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = repository.entry(kind, id)?.let { HistoryDetailState.Loaded(it) } ?: HistoryDetailState.Gone
        }
    }

    fun delete() {
        viewModelScope.launch {
            repository.delete(kind, id)
            _state.value = HistoryDetailState.Gone
        }
    }
}
