package com.yourstudio.netoraanalyzer.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import com.yourstudio.netoraanalyzer.data.NetworkRepository
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.model.ToolUiState

class ToolViewModel(
    tool: ToolType,
    network: NetworkRepository
) : ViewModel() {

    private val hasLocation = MutableStateFlow<Boolean?>(null)

    val state: StateFlow<ToolUiState> =
        combine(network.status, hasLocation.filterNotNull()) { status, location ->
            ToolUiState.resolve(tool, status, location)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ToolUiState.LOADING)

    fun onLocationPermissionChecked(granted: Boolean) {
        hasLocation.value = granted
    }
}
