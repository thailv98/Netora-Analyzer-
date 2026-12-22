package com.yourstudio.netoraanalyzer.model

/** Identifies a saved result across the different stores. */
enum class HistoryKind { SPEED, BUFFERBLOAT, SURVEY, HEATMAP, UTILITY }

sealed interface HistoryEntry {
    val id: Long
    val timestamp: Long
    val kind: HistoryKind
    val tool: ToolType

    data class Speed(
        override val id: Long, override val timestamp: Long, val result: SpeedTestResult
    ) : HistoryEntry {
        override val kind get() = HistoryKind.SPEED
        override val tool get() = ToolType.SPEED_TEST
    }

    data class Bufferbloat(
        override val id: Long, override val timestamp: Long, val result: BufferbloatResult
    ) : HistoryEntry {
        override val kind get() = HistoryKind.BUFFERBLOAT
        override val tool get() = ToolType.BUFFERBLOAT
    }

    data class Survey(
        override val id: Long, override val timestamp: Long, val summary: SurveySummary,
        /** Only loaded for a single entry, not in lists. */
        val samples: List<SurveySample> = emptyList()
    ) : HistoryEntry {
        override val kind get() = HistoryKind.SURVEY
        override val tool get() = ToolType.DEAD_ZONE
    }

    data class Heatmap(val summary: HeatmapSummary) : HistoryEntry {
        override val id get() = summary.id
        override val timestamp get() = summary.updatedAt
        override val kind get() = HistoryKind.HEATMAP
        override val tool get() = ToolType.HEATMAP
    }

    data class UtilityRun(
        override val id: Long, override val timestamp: Long, val result: UtilityResult
    ) : HistoryEntry {
        override val kind get() = HistoryKind.UTILITY
        override val tool get() = result.utility.tool
    }
}
