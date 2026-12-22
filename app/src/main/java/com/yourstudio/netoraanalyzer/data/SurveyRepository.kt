package com.yourstudio.netoraanalyzer.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.yourstudio.netoraanalyzer.model.SurveyMath
import com.yourstudio.netoraanalyzer.model.SurveySample
import com.yourstudio.netoraanalyzer.model.SurveySummary

/** Records surveys reading by reading, so that a crash or a killed app loses nothing. */
interface SurveyRepository {
    suspend fun start(networkName: String?): Long

    suspend fun addSample(surveyId: Long, sample: SurveySample)

    /** Returns false, and keeps nothing, if there are too few readings to be useful. */
    suspend fun finish(surveyId: Long): Boolean

    /** Completes surveys that were cut off when the app was killed. Call before listing or starting any. */
    suspend fun recover()
}

class SqliteSurveyRepository(private val db: AppDatabase) : SurveyRepository {

    private val recovery = Mutex()
    private var isRecovered = false

    override suspend fun start(networkName: String?): Long {
        recover()
        return db.change(announce = false) {
            insertOrThrow("surveys", null, ContentValues().apply {
                put("timestamp", System.currentTimeMillis())
                put("network", networkName)
            })
        }
    }

    override suspend fun addSample(surveyId: Long, sample: SurveySample) {
        db.change(announce = false) {
            insertOrThrow("survey_samples", null, ContentValues().apply {
                put("survey_id", surveyId)
                put("offset_ms", sample.offsetMs)
                put("rssi", sample.rssi)
                put("place", sample.place)
                put("bssid", sample.bssid)
            })
        }
    }

    override suspend fun finish(surveyId: Long): Boolean = db.change { complete(surveyId, isInterrupted = false) }

    override suspend fun recover() = recovery.withLock {
        // Only the first call can find leftovers; later ones would end a running survey.
        if (isRecovered) return
        val unfinished = db.read {
            query("surveys", arrayOf("id"), "finished = 0", null, null, null, null).toList { getLong(0) }
        }
        if (unfinished.isNotEmpty()) {
            db.change { unfinished.forEach { complete(it, isInterrupted = true) } }
        }
        isRecovered = true
    }

    private fun SQLiteDatabase.complete(surveyId: Long, isInterrupted: Boolean): Boolean {
        val id = arrayOf(surveyId.toString())
        val samples = surveySamples(surveyId)
        if (samples.size < SurveyMath.MIN_ZONE_SAMPLES) {
            delete("surveys", "id = ?", id)
            return false
        }
        val analysis = SurveyMath.analyze(samples)
        update("surveys", ContentValues().apply {
            put("finished", 1)
            put("interrupted", if (isInterrupted) 1 else 0)
            put("duration", samples.last().offsetMs + SurveyMath.INTERVAL_MS)
            put("average", analysis.average)
            put("weak_zones", analysis.weakZones)
            put("dead_zones", analysis.deadZones)
        }, "id = ?", id)
        return true
    }
}

internal fun SQLiteDatabase.surveySamples(surveyId: Long): List<SurveySample> =
    query("survey_samples", null, "survey_id = ?", arrayOf(surveyId.toString()), null, null, "offset_ms")
        .toList {
            SurveySample(long("offset_ms"), intOrNull("rssi"), textOrNull("place"), textOrNull("bssid"))
        }

internal fun Cursor.surveySummary() = SurveySummary(
    networkName = textOrNull("network"),
    durationMs = long("duration"),
    average = intOrNull("average"),
    weakZones = int("weak_zones"),
    deadZones = int("dead_zones"),
    isInterrupted = int("interrupted") == 1
)
