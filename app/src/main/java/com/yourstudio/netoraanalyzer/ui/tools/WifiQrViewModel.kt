package com.yourstudio.netoraanalyzer.ui.tools

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.yourstudio.netoraanalyzer.data.HistoryRepository
import com.yourstudio.netoraanalyzer.data.Images
import com.yourstudio.netoraanalyzer.model.UtilityResult
import com.yourstudio.netoraanalyzer.model.WifiCredentials
import java.io.IOException

class WifiQrViewModel(
    private val history: HistoryRepository,
    private val describe: (WifiCredentials, isScanned: Boolean) -> UtilityResult
) : ViewModel() {

    enum class Problem { NO_CODE, NOT_WIFI }

    private val _scanned = MutableStateFlow<WifiCredentials?>(null)
    val scanned: StateFlow<WifiCredentials?> = _scanned.asStateFlow()

    private val _problems = Channel<Problem>(Channel.BUFFERED)
    val problems: Flow<Problem> = _problems.receiveAsFlow()

    fun onText(text: String) {
        val credentials = WifiCredentials.parse(text)
        _scanned.value = credentials
        if (credentials == null) _problems.trySend(Problem.NOT_WIFI) else save(credentials, isScanned = true)
    }

    fun onImage(resolver: ContentResolver, image: Uri) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.Default) {
                try {
                    val bitmap = Images.decode(MAX_SIDE) { resolver.openInputStream(image) }
                    QrCodes.decode(bitmap)
                } catch (_: IOException) {
                    null
                }
            }
            if (text == null) _problems.send(Problem.NO_CODE) else onText(text)
        }
    }

    fun onShared(credentials: WifiCredentials) = save(credentials, isScanned = false)

    /** The history keeps the network, never its password. */
    private fun save(credentials: WifiCredentials, isScanned: Boolean) {
        viewModelScope.launch { history.addUtility(describe(credentials, isScanned)) }
    }

    private companion object {
        const val MAX_SIDE = 1600
    }
}
