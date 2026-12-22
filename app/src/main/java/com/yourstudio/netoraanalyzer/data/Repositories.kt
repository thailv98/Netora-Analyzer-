package com.yourstudio.netoraanalyzer.data

import android.content.Context

/** Single place that decides which repository implementations the app uses. */
object Repositories {

    @Volatile
    private var history: HistoryRepository? = null

    fun network(context: Context): NetworkRepository = AndroidNetworkRepository(context)

    fun wifi(context: Context): WifiRepository = AndroidWifiRepository(context)

    fun speedTest(context: Context): SpeedTestRepository = CloudflareSpeedTestRepository(context)

    fun history(context: Context): HistoryRepository = history ?: synchronized(this) {
        history ?: SqliteHistoryRepository(context).also { history = it }
    }
}
