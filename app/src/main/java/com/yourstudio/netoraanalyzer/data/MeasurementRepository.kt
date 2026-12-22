package com.yourstudio.netoraanalyzer.data

import com.yourstudio.netoraanalyzer.model.ToolType

/**
 * Source of real network measurements. Later phases implement this per tool and
 * extend it with the actual readings; the UI must never fill in values itself.
 */
interface MeasurementRepository {
    fun isSupported(tool: ToolType): Boolean
}

/** No measurement engine ships in this version, so every tool reports itself unavailable. */
class UnavailableMeasurementRepository : MeasurementRepository {
    override fun isSupported(tool: ToolType) = false
}
