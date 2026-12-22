package com.yourstudio.netoraanalyzer.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import com.yourstudio.netoraanalyzer.data.WifiRepository
import com.yourstudio.netoraanalyzer.model.WifiLink

data class SignalUiState(
    /** Null while there is no association to measure. */
    val link: WifiLink? = null,
    /** Most recent readings, oldest first. */
    val recent: List<Int> = emptyList(),
    val min: Int = 0,
    val max: Int = 0,
    private val sum: Long = 0,
    private val count: Int = 0
) {
    val average: Int get() = if (count == 0) 0 else Math.round(sum.toDouble() / count).toInt()

    /** Adds a reading; losing the connection starts a new session. */
    operator fun plus(link: WifiLink?): SignalUiState {
        if (link == null) return SignalUiState()
        return SignalUiState(
            link = link,
            recent = (recent + link.rssi).takeLast(WINDOW),
            min = if (count == 0) link.rssi else minOf(min, link.rssi),
            max = if (count == 0) link.rssi else maxOf(max, link.rssi),
            sum = sum + link.rssi,
            count = count + 1
        )
    }

    companion object {
        /** One reading per second. */
        const val WINDOW = 60
    }
}

class SignalMeterViewModel(wifi: WifiRepository) : ViewModel() {

    /** Polls only while the screen is visible. */
    val state: StateFlow<SignalUiState> = wifi.link
        .runningFold(SignalUiState(), SignalUiState::plus)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), SignalUiState())
}
