package com.yourstudio.netoraanalyzer

import com.yourstudio.netoraanalyzer.data.UnavailableMeasurementRepository
import com.yourstudio.netoraanalyzer.model.ConnectionState
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.model.ToolUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ToolUiStateTest {

    private fun resolve(
        tool: ToolType,
        connection: ConnectionState = ConnectionState.WIFI,
        hasLocation: Boolean = true,
        isSupported: Boolean = true
    ) = ToolUiState.resolve(tool, connection, hasLocation, isSupported)

    @Test
    fun permissionIsAskedBeforeAnythingElse() {
        assertEquals(
            ToolUiState.PERMISSION_REQUIRED,
            resolve(ToolType.HEATMAP, ConnectionState.OFFLINE, hasLocation = false, isSupported = false)
        )
    }

    @Test
    fun toolsThatDoNotReadScansNeverAskForLocation() {
        listOf(ToolType.SPEED_TEST, ToolType.SIGNAL_METER, ToolType.NETWORK_TOOLS).forEach {
            assertEquals(ToolUiState.EMPTY, resolve(it, hasLocation = false))
        }
    }

    @Test
    fun wirelessToolsRequireWifi() {
        assertEquals(
            ToolUiState.WIFI_REQUIRED,
            resolve(ToolType.SIGNAL_METER, ConnectionState.CELLULAR)
        )
    }

    @Test
    fun otherToolsAcceptAnyConnectionButNotOffline() {
        assertEquals(ToolUiState.EMPTY, resolve(ToolType.SPEED_TEST, ConnectionState.CELLULAR))
        assertEquals(ToolUiState.OFFLINE, resolve(ToolType.SPEED_TEST, ConnectionState.OFFLINE))
    }

    @Test
    fun noToolClaimsToMeasureInThisVersion() {
        val measurements = UnavailableMeasurementRepository()
        ToolType.entries.forEach {
            assertFalse(measurements.isSupported(it))
            assertEquals(
                ToolUiState.NOT_AVAILABLE,
                resolve(it, isSupported = measurements.isSupported(it))
            )
        }
    }
}
