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
import com.yourstudio.netoraanalyzer.model.ServerBusyException
import com.yourstudio.netoraanalyzer.model.SpeedTestPhase
import com.yourstudio.netoraanalyzer.model.SpeedTestProgress
import com.yourstudio.netoraanalyzer.model.SpeedTestResult
import java.io.IOException

sealed interface SpeedTestUiState {
    data object Idle : SpeedTestUiState
    data class Running(val progress: SpeedTestProgress) : SpeedTestUiState
    data class Finished(val result: SpeedTestResult) : SpeedTestUiState
    data class Failed(val reason: Reason) : SpeedTestUiState

    enum class Reason { NETWORK, SERVER_BUSY, INTERRUPTED }
}

class SpeedTestViewModel(
    private val speedTest: SpeedTestRepository,
    private val network: NetworkRepository,
    private val history: HistoryRepository
) : ViewModel() {

    private val _state = MutableStateFlow<SpeedTestUiState>(SpeedTestUiState.Idle)
    val state: StateFlow<SpeedTestUiState> = _state.asStateFlow()

    private var test: Job? = null

    fun isMetered() = speedTest.isMetered()

    fun start() {
        if (_state.value is SpeedTestUiState.Running) return
        _state.value = SpeedTestUiState.Running(SpeedTestProgress())
        test = viewModelScope.launch {
            try {
                val connection = network.connection.first()
                speedTest.run().collect { progress ->
                    if (progress.phase == SpeedTestPhase.DONE) {
                        val result = SpeedTestResult(
                            downloadMbps = progress.downloadMbps!!,
                            uploadMbps = progress.uploadMbps!!,
                            pingMs = progress.pingMs!!,
                            jitterMs = progress.jitterMs!!,
                            packetLoss = progress.packetLoss,
                            connection = connection
                        )
                        _state.value = SpeedTestUiState.Finished(result)
                        history.addSpeedTest(result)
                    } else {
                        _state.value = SpeedTestUiState.Running(progress)
                    }
                }
            } catch (_: ServerBusyException) {
                _state.value = SpeedTestUiState.Failed(SpeedTestUiState.Reason.SERVER_BUSY)
            } catch (_: IOException) {
                _state.value = SpeedTestUiState.Failed(SpeedTestUiState.Reason.NETWORK)
            }
        }
    }

    fun cancel() = end(SpeedTestUiState.Idle)

    /** The user left; finishing in the background would cost data nobody is watching. */
    fun interrupt() = end(SpeedTestUiState.Failed(SpeedTestUiState.Reason.INTERRUPTED))

    private fun end(state: SpeedTestUiState) {
        if (_state.value !is SpeedTestUiState.Running) return
        test?.cancel()
        _state.value = state
    }
}
