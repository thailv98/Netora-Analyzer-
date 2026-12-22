package com.yourstudio.netoraanalyzer.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import com.yourstudio.netoraanalyzer.data.NetworkRepository
import com.yourstudio.netoraanalyzer.model.ConnectionState

class DashboardViewModel(network: NetworkRepository) : ViewModel() {

    /** Null until the first reading arrives. */
    val connection: StateFlow<ConnectionState?> =
        network.connection.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
