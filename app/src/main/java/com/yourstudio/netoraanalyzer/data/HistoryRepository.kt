package com.yourstudio.netoraanalyzer.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import com.yourstudio.netoraanalyzer.model.HistoryEntry

interface HistoryRepository {
    /** Saved results, newest first. */
    val entries: Flow<List<HistoryEntry>>
}

/** Nothing can be measured yet, so there is nothing to store. */
class EmptyHistoryRepository : HistoryRepository {
    override val entries: Flow<List<HistoryEntry>> = flowOf(emptyList())
}
