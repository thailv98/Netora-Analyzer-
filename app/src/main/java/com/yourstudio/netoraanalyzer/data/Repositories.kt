package com.yourstudio.netoraanalyzer.data

import android.content.Context

/** Single place that decides which repository implementations the app uses. */
object Repositories {

    @Volatile
    private var storage: Storage? = null

    /** One instance each: they share the database that announces changes. */
    private class Storage(context: Context) {
        private val db = AppDatabase(context)
        val history = SqliteHistoryRepository(db)
        val heatmaps = SqliteHeatmapRepository(db, FloorPlanStore(context))
        val surveys = SqliteSurveyRepository(db)
    }

    private fun storage(context: Context) = storage ?: synchronized(this) {
        storage ?: Storage(context.applicationContext).also { storage = it }
    }

    fun network(context: Context): NetworkRepository = AndroidNetworkRepository(context)

    fun wifi(context: Context): WifiRepository = AndroidWifiRepository(context)

    fun speedTest(context: Context): SpeedTestRepository = CloudflareSpeedTestRepository(context)

    fun utilities(context: Context): UtilityRepository = AndroidUtilityRepository(context)

    fun history(context: Context): HistoryRepository = storage(context).history

    fun heatmaps(context: Context): HeatmapRepository = storage(context).heatmaps

    fun surveys(context: Context): SurveyRepository = storage(context).surveys
}
