package com.yourstudio.netoraanalyzer.model

/** A measured spot. Positions run from 0 to 1 across the floor plan. */
data class HeatmapPoint(
    val id: Long,
    val x: Float,
    val y: Float,
    /** Null when WiFi was disconnected at this spot. */
    val rssi: Int?,
    val bssid: String?,
    val frequency: Int?,
    val timestamp: Long
)

data class HeatmapSummary(
    val id: Long,
    val name: String,
    val updatedAt: Long,
    val pointCount: Int
)

data class HeatmapProject(
    val id: Long,
    val name: String,
    val planFile: String,
    val planWidth: Int,
    val planHeight: Int,
    val points: List<HeatmapPoint>
)
