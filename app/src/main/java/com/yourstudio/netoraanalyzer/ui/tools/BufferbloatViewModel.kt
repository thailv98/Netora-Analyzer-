package com.yourstudio.netoraanalyzer.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.yourstudio.netoraanalyzer.data.HistoryRepository
import com.yourstudio.netoraanalyzer.data.NetworkRepository
import com.yourstudio.netoraanalyzer.data.SpeedTestRepository
import com.yourstudio.netoraanalyzer.model.BufferbloatProgress
import com.yourstudio.netoraanalyzer.model.BufferbloatResult
import com.yourstudio.netoraanalyzer.model.ServerBusyException
import com.yourstudio.netoraanalyzer.model.SpeedTestPhase
import java.io.IOException

sealed interface BufferbloatUiState {
    data object Idle : BufferbloatUiState
    data class Running(val progress: BufferbloatProgress) : BufferbloatUiState
    data class Finished(val result: BufferbloatResult) : BufferbloatUiState
    data class Failed(val reason: SpeedTestUiState.Reason) : BufferbloatUiState
}

class BufferbloatViewModel(
    private val speedTest: SpeedTestRepository,
    private val network: NetworkRepository,
    private val history: HistoryRepository
) : ViewModel() {

    private val _state = MutableStateFlow<BufferbloatUiState>(BufferbloatUiState.Idle)
    val state: StateFlow<BufferbloatUiState> = _state.asStateFlow()

    private var test: Job? = null

    fun isMetered() = speedTest.isMetered()

    fun start() {
        if (_state.value is BufferbloatUiState.Running) return
        _state.value = BufferbloatUiState.Running(BufferbloatProgress())
        test = viewModelScope.launch {
            try {
                val connection = network.connection.first()
                speedTest.runBufferbloat().collect { progress ->
                    if (progress.phase == SpeedTestPhase.DONE) {
                        val result = BufferbloatResult(
                            idleMs = progress.idleMs!!,
                            downloadMs = progress.downloadMs!!,
                            uploadMs = progress.uploadMs!!,
                            downloadMbps = progress.downloadMbps!!,
                            uploadMbps = progress.uploadMbps!!,
                            samples = progress.samples,
                            connection = connection
                        )
                        _state.value = BufferbloatUiState.Finished(result)
                        history.addBufferbloat(result)
                    } else {
                        _state.value = BufferbloatUiState.Running(progress)
                    }
                }
            } catch (_: ServerBusyException) {
                _state.value = BufferbloatUiState.Failed(SpeedTestUiState.Reason.SERVER_BUSY)
            } catch (_: IOException) {
                _state.value = BufferbloatUiState.Failed(SpeedTestUiState.Reason.NETWORK)
            }
        }
    }

    fun cancel() = end(BufferbloatUiState.Idle)

    /** The user left; finishing in the background would cost data nobody is watching. */
    fun interrupt() = end(BufferbloatUiState.Failed(SpeedTestUiState.Reason.INTERRUPTED))

    private fun end(state: BufferbloatUiState) {
        if (_state.value !is BufferbloatUiState.Running) return
        test?.cancel()
        _state.value = state
    }
}
