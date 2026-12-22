package com.yourstudio.netoraanalyzer.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.yourstudio.netoraanalyzer.R

enum class ToolType(
    @StringRes val title: Int,
    @StringRes val tagline: Int,
    @StringRes val description: Int,
    @DrawableRes val icon: Int,
    val requirement: Requirement,
    val needsLocation: Boolean = false,
    /** False until the tool has a real measurement source. */
    val isAvailable: Boolean = true
) {
    WIFI_ANALYZER(
        R.string.tool_wifi_analyzer, R.string.tool_wifi_analyzer_tagline,
        R.string.tool_wifi_analyzer_desc, R.drawable.ic_wifi,
        Requirement.WIFI_ENABLED, needsLocation = true
    ),
    SPEED_TEST(
        R.string.tool_speed_test, R.string.tool_speed_test_tagline,
        R.string.tool_speed_test_desc, R.drawable.ic_speed,
        Requirement.NETWORK
    ),
    SIGNAL_METER(
        R.string.tool_signal_meter, R.string.tool_signal_meter_tagline,
        R.string.tool_signal_meter_desc, R.drawable.ic_signal,
        Requirement.WIFI_CONNECTED
    ),
    HEATMAP(
        R.string.tool_heatmap, R.string.tool_heatmap_tagline,
        R.string.tool_heatmap_desc, R.drawable.ic_heatmap,
        Requirement.WIFI_CONNECTED, needsLocation = true, isAvailable = false
    ),
    DEAD_ZONE(
        R.string.tool_dead_zone, R.string.tool_dead_zone_tagline,
        R.string.tool_dead_zone_desc, R.drawable.ic_dead_zone,
        Requirement.WIFI_CONNECTED, needsLocation = true, isAvailable = false
    ),
    NETWORK_TOOLS(
        R.string.tool_network_tools, R.string.tool_network_tools_tagline,
        R.string.tool_network_tools_desc, R.drawable.ic_tools,
        Requirement.NONE
    );

    enum class Requirement { NONE, NETWORK, WIFI_ENABLED, WIFI_CONNECTED }
}
