package com.yourstudio.netoraanalyzer.data

import android.content.Context

/** Single place that decides which repository implementations the app uses. */
object Repositories {
    val measurements: MeasurementRepository = UnavailableMeasurementRepository()
    val history: HistoryRepository = EmptyHistoryRepository()

    fun network(context: Context): NetworkRepository = AndroidNetworkRepository(context)
}
