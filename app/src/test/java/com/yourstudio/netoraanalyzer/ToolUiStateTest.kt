package com.yourstudio.netoraanalyzer

import com.yourstudio.netoraanalyzer.model.ConnectionState
import com.yourstudio.netoraanalyzer.model.DeviceStatus
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.model.ToolUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolUiStateTest {

    private val online = DeviceStatus(
        connection = ConnectionState.WIFI,
        isWifiEnabled = true,
        isWifiConnected = true,
        isLocationEnabled = true
    )
    private val mobileOnly = online.copy(connection = ConnectionState.CELLULAR, isWifiConnected = false)

    private fun resolve(tool: ToolType, status: DeviceStatus = online, hasPermission: Boolean = true) =
        ToolUiState.resolve(tool, status, hasPermission)

    @Test
    fun analyzerNeedsPermissionThenWifiThenLocationServices() {
        val off = online.copy(isWifiEnabled = false, isLocationEnabled = false)
        assertEquals(ToolUiState.PERMISSION_REQUIRED, resolve(ToolType.WIFI_ANALYZER, off, hasPermission = false))
        assertEquals(ToolUiState.WIFI_DISABLED, resolve(ToolType.WIFI_ANALYZER, off))
        assertEquals(ToolUiState.LOCATION_DISABLED, resolve(ToolType.WIFI_ANALYZER, off.copy(isWifiEnabled = true)))
    }

    @Test
    fun analyzerWorksWithoutBeingConnected() {
        assertEquals(ToolUiState.READY, resolve(ToolType.WIFI_ANALYZER, mobileOnly))
    }

    @Test
    fun signalMeterNeedsAnAssociationButNoPermission() {
        assertEquals(ToolUiState.WIFI_REQUIRED, resolve(ToolType.SIGNAL_METER, mobileOnly))
        assertEquals(ToolUiState.READY, resolve(ToolType.SIGNAL_METER, hasPermission = false))
        // WiFi without internet: traffic uses mobile data, but the signal is still measurable.
        assertEquals(
            ToolUiState.READY,
            resolve(ToolType.SIGNAL_METER, online.copy(connection = ConnectionState.CELLULAR))
        )
    }

    @Test
    fun speedTestAcceptsAnyNetwork() {
        assertEquals(ToolUiState.READY, resolve(ToolType.SPEED_TEST, mobileOnly, hasPermission = false))
        assertEquals(
            ToolUiState.OFFLINE,
            resolve(ToolType.SPEED_TEST, online.copy(connection = ConnectionState.OFFLINE))
        )
    }

    @Test
    fun losingTheConnectionDoesNotStopASurvey() {
        assertEquals(ToolUiState.READY, resolve(ToolType.DEAD_ZONE, mobileOnly, hasPermission = false))
        assertEquals(ToolUiState.WIFI_DISABLED, resolve(ToolType.DEAD_ZONE, mobileOnly.copy(isWifiEnabled = false)))
    }

    @Test
    fun savedHeatmapsOpenAnywhere() {
        val nothing = DeviceStatus(ConnectionState.OFFLINE, isWifiEnabled = false, isWifiConnected = false, isLocationEnabled = false)
        assertEquals(ToolUiState.READY, resolve(ToolType.HEATMAP, nothing, hasPermission = false))
    }
}
