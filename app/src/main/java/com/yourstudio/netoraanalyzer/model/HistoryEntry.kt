package com.yourstudio.netoraanalyzer.model

data class HistoryEntry(
    val id: Long,
    val tool: ToolType,
    val timestamp: Long,
    val speed: SpeedTestResult
)
