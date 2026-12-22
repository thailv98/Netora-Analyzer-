package com.yourstudio.netoraanalyzer.model

import com.yourstudio.netoraanalyzer.model.ToolType.Requirement

enum class ToolUiState {
    LOADING,

    /** This version has no measurement source for the tool. */
    NOT_AVAILABLE,
    PERMISSION_REQUIRED,
    WIFI_DISABLED,

    /** Android withholds scan results while location services are off. */
    LOCATION_DISABLED,
    WIFI_REQUIRED,
    OFFLINE,
    READY;

    companion object {
        fun resolve(
            tool: ToolType,
            status: DeviceStatus,
            hasLocationPermission: Boolean
        ): ToolUiState {
            val needsWifi = tool.requirement == Requirement.WIFI_ENABLED ||
                tool.requirement == Requirement.WIFI_CONNECTED
            return when {
                !tool.isAvailable -> NOT_AVAILABLE
                tool.needsLocation && !hasLocationPermission -> PERMISSION_REQUIRED
                needsWifi && !status.isWifiEnabled -> WIFI_DISABLED
                tool.needsLocation && !status.isLocationEnabled -> LOCATION_DISABLED
                tool.requirement == Requirement.WIFI_CONNECTED && !status.isWifiConnected -> WIFI_REQUIRED
                tool.requirement == Requirement.NETWORK &&
                    status.connection == ConnectionState.OFFLINE -> OFFLINE
                else -> READY
            }
        }
    }
}
