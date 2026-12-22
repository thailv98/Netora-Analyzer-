package com.yourstudio.netoraanalyzer.model

enum class ToolUiState {
    LOADING,
    PERMISSION_REQUIRED,
    WIFI_REQUIRED,
    OFFLINE,

    /** Everything is in place, but this version has no measurement source for the tool. */
    NOT_AVAILABLE,

    /** Ready to measure; nothing recorded yet. */
    EMPTY;

    companion object {
        fun resolve(
            tool: ToolType,
            connection: ConnectionState,
            hasLocation: Boolean,
            isSupported: Boolean
        ): ToolUiState = when {
            tool.needsLocation && !hasLocation -> PERMISSION_REQUIRED
            tool.needsWifi && connection != ConnectionState.WIFI -> WIFI_REQUIRED
            connection == ConnectionState.OFFLINE -> OFFLINE
            !isSupported -> NOT_AVAILABLE
            else -> EMPTY
        }
    }
}
