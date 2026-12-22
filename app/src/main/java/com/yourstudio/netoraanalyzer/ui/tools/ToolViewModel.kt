package com.yourstudio.netoraanalyzer.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import com.yourstudio.netoraanalyzer.data.MeasurementRepository
import com.yourstudio.netoraanalyzer.data.NetworkRepository
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.model.ToolUiState

class ToolViewModel(
    tool: ToolType,
    network: NetworkRepository,
    measurements: MeasurementRepository
) : ViewModel() {

    private val hasLocation = MutableStateFlow<Boolean?>(null)

    val state: StateFlow<ToolUiState> =
        combine(network.connection, hasLocation.filterNotNull()) { connection, location ->
            ToolUiState.resolve(tool, connection, location, measurements.isSupported(tool))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ToolUiState.LOADING)

    fun onLocationPermissionChecked(granted: Boolean) {
        hasLocation.value = granted
    }
}
