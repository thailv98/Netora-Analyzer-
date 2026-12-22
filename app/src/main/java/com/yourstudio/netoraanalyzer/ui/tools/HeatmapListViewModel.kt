package com.yourstudio.netoraanalyzer.ui.tools

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.yourstudio.netoraanalyzer.data.HeatmapRepository
import com.yourstudio.netoraanalyzer.model.HeatmapSummary
import java.io.IOException

class HeatmapListViewModel(private val heatmaps: HeatmapRepository) : ViewModel() {

    /** Null while loading. */
    val projects: StateFlow<List<HeatmapSummary>?> =
        heatmaps.projects.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _created = Channel<Long?>(Channel.BUFFERED)

    /** Id of each new project, or null when its image could not be read. */
    val created: Flow<Long?> = _created.receiveAsFlow()

    fun create(name: String, plan: Uri) {
        if (_isImporting.value) return
        _isImporting.value = true
        viewModelScope.launch {
            try {
                _created.send(heatmaps.create(name, plan))
            } catch (_: IOException) {
                _created.send(null)
            } finally {
                _isImporting.value = false
            }
        }
    }
}
