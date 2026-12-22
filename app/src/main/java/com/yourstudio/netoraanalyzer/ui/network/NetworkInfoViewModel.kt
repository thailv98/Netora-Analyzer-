package com.yourstudio.netoraanalyzer.ui.network

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import com.yourstudio.netoraanalyzer.data.NetworkRepository
import com.yourstudio.netoraanalyzer.data.WifiRepository
import com.yourstudio.netoraanalyzer.model.DeviceStatus
import com.yourstudio.netoraanalyzer.model.NetworkDetails
import com.yourstudio.netoraanalyzer.model.WifiLink

data class NetworkInfoUiState(
    val status: DeviceStatus,
    /** Null while offline. */
    val details: NetworkDetails?,
    val link: WifiLink?
)

class NetworkInfoViewModel(network: NetworkRepository, wifi: WifiRepository) : ViewModel() {

    /** Null until the first reading arrives. */
    val state: StateFlow<NetworkInfoUiState?> =
        combine(network.status, network.details) { status, details ->
            NetworkInfoUiState(status, details, if (status.isWifiConnected) wifi.currentLink() else null)
        }.flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
