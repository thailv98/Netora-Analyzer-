package com.yourstudio.netoraanalyzer.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.yourstudio.netoraanalyzer.R

enum class ToolType(
    @StringRes val title: Int,
    @StringRes val tagline: Int,
    @StringRes val description: Int,
    @DrawableRes val icon: Int,
    val needsLocation: Boolean,
    val needsWifi: Boolean
) {
    WIFI_ANALYZER(
        R.string.tool_wifi_analyzer, R.string.tool_wifi_analyzer_tagline,
        R.string.tool_wifi_analyzer_desc, R.drawable.ic_wifi,
        needsLocation = true, needsWifi = true
    ),
    SPEED_TEST(
        R.string.tool_speed_test, R.string.tool_speed_test_tagline,
        R.string.tool_speed_test_desc, R.drawable.ic_speed,
        needsLocation = false, needsWifi = false
    ),
    SIGNAL_METER(
        R.string.tool_signal_meter, R.string.tool_signal_meter_tagline,
        R.string.tool_signal_meter_desc, R.drawable.ic_signal,
        needsLocation = false, needsWifi = true
    ),
    HEATMAP(
        R.string.tool_heatmap, R.string.tool_heatmap_tagline,
        R.string.tool_heatmap_desc, R.drawable.ic_heatmap,
        needsLocation = true, needsWifi = true
    ),
    DEAD_ZONE(
        R.string.tool_dead_zone, R.string.tool_dead_zone_tagline,
        R.string.tool_dead_zone_desc, R.drawable.ic_dead_zone,
        needsLocation = true, needsWifi = true
    ),
    NETWORK_TOOLS(
        R.string.tool_network_tools, R.string.tool_network_tools_tagline,
        R.string.tool_network_tools_desc, R.drawable.ic_tools,
        needsLocation = false, needsWifi = false
    )
}
