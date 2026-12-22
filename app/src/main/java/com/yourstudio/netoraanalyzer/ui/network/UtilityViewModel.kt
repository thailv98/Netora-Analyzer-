package com.yourstudio.netoraanalyzer.ui.network

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.data.HistoryRepository
import com.yourstudio.netoraanalyzer.data.NetworkRepository
import com.yourstudio.netoraanalyzer.data.UtilityException
import com.yourstudio.netoraanalyzer.data.UtilityProgress
import com.yourstudio.netoraanalyzer.data.UtilityRepository
import com.yourstudio.netoraanalyzer.model.ConnectionState
import com.yourstudio.netoraanalyzer.model.Utility
import com.yourstudio.netoraanalyzer.model.UtilityResult
import java.io.IOException

sealed interface UtilityUiState {
    data object Idle : UtilityUiState
    data class Running(val progress: UtilityProgress?) : UtilityUiState
    data class Finished(val result: UtilityResult) : UtilityUiState
    data class Failed(@StringRes val message: Int) : UtilityUiState
}

class UtilityViewModel(
    private val utility: Utility,
    private val utilities: UtilityRepository,
    private val network: NetworkRepository,
    private val history: HistoryRepository
) : ViewModel() {

    private val _state = MutableStateFlow<UtilityUiState>(UtilityUiState.Idle)
    val state: StateFlow<UtilityUiState> = _state.asStateFlow()

    private var job: Job? = null

    fun start(input: String) {
        if (_state.value is UtilityUiState.Running) return
        _state.value = UtilityUiState.Running(null)
        job = viewModelScope.launch {
            _state.value = try {
                var last: UtilityResult? = null
                utilities.run(utility, input).collect {
                    last = it.result
                    _state.value = UtilityUiState.Running(it)
                }
                val result = last ?: throw IOException("No result")
                history.addUtility(result)
                UtilityUiState.Finished(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UtilityException) {
                UtilityUiState.Failed(
                    when (e.reason) {
                        UtilityException.Reason.INVALID_INPUT -> R.string.utility_invalid
                        UtilityException.Reason.NOT_FOUND -> R.string.utility_not_found
                        UtilityException.Reason.NO_LOCAL_NETWORK -> R.string.utility_no_lan
                        UtilityException.Reason.NOT_LOCAL -> R.string.utility_not_local
                        UtilityException.Reason.NO_REPLIES ->
                            if (utility == Utility.TRACEROUTE) R.string.utility_no_replies else R.string.utility_silent
                    }
                )
            } catch (_: IOException) {
                val isOffline = network.connection.first() == ConnectionState.OFFLINE
                UtilityUiState.Failed(if (isOffline) R.string.utility_offline else R.string.utility_failed)
            }
        }
    }

    fun cancel() = end(UtilityUiState.Idle)

    fun interrupt() = end(UtilityUiState.Failed(R.string.utility_interrupted))

    private fun end(state: UtilityUiState) {
        if (_state.value !is UtilityUiState.Running) return
        job?.cancel()
        _state.value = state
    }
}
