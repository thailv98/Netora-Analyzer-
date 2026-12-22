package com.yourstudio.netoraanalyzer.ui.tools

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import com.yourstudio.netoraanalyzer.data.HeatmapRepository
import com.yourstudio.netoraanalyzer.data.NetworkRepository
import com.yourstudio.netoraanalyzer.data.WifiRepository
import com.yourstudio.netoraanalyzer.model.HeatmapMath
import com.yourstudio.netoraanalyzer.model.HeatmapPoint
import com.yourstudio.netoraanalyzer.model.HeatmapProject
import com.yourstudio.netoraanalyzer.model.WifiLink

sealed interface HeatmapEditorState {
    data object Loading : HeatmapEditorState
    data object Deleted : HeatmapEditorState

    /** @property plan null if the stored image is missing */
    data class Loaded(val project: HeatmapProject, val plan: Bitmap?, val heat: Bitmap?) : HeatmapEditorState
}

data class SpotMeasurement(val x: Float, val y: Float, val readings: Int)

class HeatmapEditorViewModel(
    private val projectId: Long,
    private val heatmaps: HeatmapRepository,
    private val wifi: WifiRepository,
    private val network: NetworkRepository,
    private val renderHeat: (HeatmapProject) -> Bitmap?
) : ViewModel() {

    enum class Problem { NOT_CONNECTED, WIFI_OFF, INTERRUPTED }

    private var plan: Bitmap? = null
    private var isPlanLoaded = false

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<HeatmapEditorState> = heatmaps.project(projectId).mapLatest { project ->
        if (project == null) return@mapLatest HeatmapEditorState.Deleted
        if (!isPlanLoaded) {
            plan = heatmaps.loadPlan(project.planFile)
            isPlanLoaded = true
        }
        HeatmapEditorState.Loaded(project, plan, renderHeat(project))
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HeatmapEditorState.Loading)

    /** Live reading while the screen is visible. */
    val link: Flow<WifiLink?> = wifi.link

    private val _measurement = MutableStateFlow<SpotMeasurement?>(null)
    val measurement: StateFlow<SpotMeasurement?> = _measurement.asStateFlow()

    private val _problems = Channel<Problem>(Channel.BUFFERED)
    val problems: Flow<Problem> = _problems.receiveAsFlow()

    private var job: Job? = null

    /**
     * Android refreshes the signal strength only every few seconds, so the first readings may
     * still describe the previous spot. Only the last ones count.
     */
    fun measure(x: Float, y: Float) {
        val project = (state.value as? HeatmapEditorState.Loaded)?.project ?: return
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            try {
                _measurement.value = SpotMeasurement(x, y, 0)
                if (!network.status.first().isWifiEnabled) return@launch _problems.send(Problem.WIFI_OFF)
                val links = mutableListOf<WifiLink?>()
                wifi.link.take(READINGS).collect {
                    links += it
                    _measurement.value = SpotMeasurement(x, y, links.size)
                }
                val rssi = HeatmapMath.combine(links.takeLast(COUNTED).map { it?.rssi })
                if (rssi == null) {
                    // A gap in coverage is a result, but only on a network that worked elsewhere.
                    if (!network.status.first().isWifiEnabled) return@launch _problems.send(Problem.WIFI_OFF)
                    if (project.points.none { it.rssi != null }) return@launch _problems.send(Problem.NOT_CONNECTED)
                }
                val last = if (rssi == null) null else links.last { it != null }
                heatmaps.addPoint(projectId, x, y, rssi, last?.bssid, last?.frequency)
            } finally {
                _measurement.value = null
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    /** Readings taken while the user looks elsewhere would not belong to the marked spot. */
    fun interrupt() {
        if (job?.isActive != true) return
        cancel()
        _problems.trySend(Problem.INTERRUPTED)
    }

    fun rename(name: String) {
        viewModelScope.launch { heatmaps.rename(projectId, name) }
    }

    fun deletePoint(point: HeatmapPoint) {
        viewModelScope.launch { heatmaps.deletePoint(projectId, point.id) }
    }

    fun delete() {
        cancel()
        viewModelScope.launch { heatmaps.delete(projectId) }
    }

    companion object {
        /** One per second. */
        const val READINGS = 6
        private const val COUNTED = 3
    }
}
