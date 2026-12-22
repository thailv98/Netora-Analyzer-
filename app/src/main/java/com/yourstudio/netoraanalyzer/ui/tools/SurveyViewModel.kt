package com.yourstudio.netoraanalyzer.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.yourstudio.netoraanalyzer.data.SurveyRepository
import com.yourstudio.netoraanalyzer.data.WifiRepository
import com.yourstudio.netoraanalyzer.model.SurveyAnalysis
import com.yourstudio.netoraanalyzer.model.SurveyMath
import com.yourstudio.netoraanalyzer.model.SurveySample

/** A survey in progress. */
data class SurveyUiState(
    val samples: List<SurveySample>,
    val analysis: SurveyAnalysis,
    val place: String?
)

class SurveyViewModel(
    private val wifi: WifiRepository,
    private val surveys: SurveyRepository
) : ViewModel() {

    sealed interface Event {
        data object NotConnected : Event
        data object TooShort : Event
        data class Saved(val id: Long) : Event
    }

    /** Null while no survey is running. */
    private val _state = MutableStateFlow<SurveyUiState?>(null)
    val state: StateFlow<SurveyUiState?> = _state.asStateFlow()

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events: Flow<Event> = _events.receiveAsFlow()

    /** Off while the screen is hidden or WiFi is switched off; neither says anything about coverage. */
    private val isActive = MutableStateFlow(false)

    private var place: String? = null
    private var job: Job? = null

    fun setActive(active: Boolean) {
        isActive.value = active
    }

    fun start() {
        if (job?.isActive == true) return
        place = null
        job = viewModelScope.launch {
            val link = withContext(Dispatchers.IO) { wifi.currentLink() }
                ?: return@launch _events.send(Event.NotConnected)
            record(surveys.start(link.ssid))
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun record(id: Long) {
        val samples = mutableListOf<SurveySample>()
        fun publish() {
            _state.value = SurveyUiState(samples.toList(), SurveyMath.analyze(samples), place)
        }
        publish()
        try {
            isActive.flatMapLatest { if (it) wifi.link else emptyFlow() }.collect { link ->
                val sample = SurveySample(samples.size * SurveyMath.INTERVAL_MS, link?.rssi, place, link?.bssid)
                surveys.addSample(id, sample)
                samples += sample
                publish()
            }
        } finally {
            // Also reached when the screen is closed for good.
            withContext(NonCancellable) {
                val isSaved = surveys.finish(id)
                _state.value = null
                _events.send(if (isSaved) Event.Saved(id) else Event.TooShort)
            }
        }
    }

    /** Everything measured from now on belongs to [name]. */
    fun markPlace(name: String) {
        place = name
        _state.value = _state.value?.copy(place = name)
    }

    fun stop() {
        job?.cancel()
    }
}
