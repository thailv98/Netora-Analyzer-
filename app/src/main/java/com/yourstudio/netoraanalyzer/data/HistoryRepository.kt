package com.yourstudio.netoraanalyzer.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.flow.Flow
import com.yourstudio.netoraanalyzer.model.BufferbloatResult
import com.yourstudio.netoraanalyzer.model.ConnectionState
import com.yourstudio.netoraanalyzer.model.HistoryEntry
import com.yourstudio.netoraanalyzer.model.HistoryKind
import com.yourstudio.netoraanalyzer.model.LatencySample
import com.yourstudio.netoraanalyzer.model.SpeedTestPhase
import com.yourstudio.netoraanalyzer.model.SpeedTestResult
import com.yourstudio.netoraanalyzer.model.Utility
import com.yourstudio.netoraanalyzer.model.UtilityResult
import org.json.JSONArray

interface HistoryRepository {
    /** Everything the user saved, newest first. Heatmaps count by their last change. */
    val entries: Flow<List<HistoryEntry>>

    /** One entry with all its data, or null once it was deleted. */
    suspend fun entry(kind: HistoryKind, id: Long): HistoryEntry?

    suspend fun addSpeedTest(result: SpeedTestResult)

    suspend fun addBufferbloat(result: BufferbloatResult)

    suspend fun addUtility(result: UtilityResult)

    /** Heatmaps are managed by [HeatmapRepository], which also owns their floor plans. */
    suspend fun delete(kind: HistoryKind, id: Long)

    /** Deletes all results except heatmaps. */
    suspend fun clear()
}

class SqliteHistoryRepository(private val db: AppDatabase) : HistoryRepository {

    override val entries: Flow<List<HistoryEntry>> = db.observe {
        val results = TABLES.keys.flatMap { kind -> load(kind) }
        (results + heatmapSummaries().map { HistoryEntry.Heatmap(it) })
            .sortedWith(compareByDescending<HistoryEntry> { it.timestamp }.thenByDescending { it.id })
    }

    override suspend fun entry(kind: HistoryKind, id: Long): HistoryEntry? = db.read {
        when (val entry = if (kind in TABLES) load(kind, id).firstOrNull() else null) {
            is HistoryEntry.Survey -> entry.copy(samples = surveySamples(id))
            else -> entry
        }
    }

    override suspend fun addSpeedTest(result: SpeedTestResult) = insert(HistoryKind.SPEED) {
        put("download", result.downloadMbps)
        put("upload", result.uploadMbps)
        put("ping", result.pingMs)
        put("jitter", result.jitterMs)
        put("packet_loss", result.packetLoss)
        put("connection", result.connection.name)
    }

    override suspend fun addBufferbloat(result: BufferbloatResult) = insert(HistoryKind.BUFFERBLOAT) {
        put("idle", result.idleMs)
        put("download_latency", result.downloadMs)
        put("upload_latency", result.uploadMs)
        put("download", result.downloadMbps)
        put("upload", result.uploadMbps)
        put("samples", result.samples.joinToString(";") { "${it.phase.name}:${it.ms}" })
        put("connection", result.connection.name)
    }

    override suspend fun addUtility(result: UtilityResult) = insert(HistoryKind.UTILITY) {
        put("utility", result.utility.name)
        put("target", result.target)
        put("rows", JSONArray(result.rows.map { (label, value) -> JSONArray(listOf(label, value)) }).toString())
    }

    override suspend fun delete(kind: HistoryKind, id: Long) {
        val table = TABLES[kind] ?: return
        db.change { delete(table, "id = ?", arrayOf(id.toString())) }
    }

    override suspend fun clear() = db.change {
        TABLES.forEach { (kind, table) -> delete(table, visibleOnly(kind), null) }
    }

    private suspend fun insert(kind: HistoryKind, fill: ContentValues.() -> Unit) {
        val values = ContentValues().apply {
            put("timestamp", System.currentTimeMillis())
            fill()
        }
        db.change { insertOrThrow(TABLES.getValue(kind), null, values) }
    }

    private fun SQLiteDatabase.load(kind: HistoryKind, id: Long? = null): List<HistoryEntry> {
        val conditions = listOfNotNull(visibleOnly(kind), id?.let { "id = $it" })
        return query(TABLES.getValue(kind), null, conditions.joinToString(" AND "), null, null, null, null)
            .toList { toEntry(kind) }.filterNotNull()
    }

    /** A survey that is still being recorded does not belong in the history yet. */
    private fun visibleOnly(kind: HistoryKind) = if (kind == HistoryKind.SURVEY) "finished = 1" else null

    private fun Cursor.toEntry(kind: HistoryKind): HistoryEntry? {
        val id = long("id")
        val timestamp = long("timestamp")
        return when (kind) {
            HistoryKind.SPEED -> HistoryEntry.Speed(
                id, timestamp,
                SpeedTestResult(
                    downloadMbps = real("download"),
                    uploadMbps = real("upload"),
                    pingMs = real("ping"),
                    jitterMs = real("jitter"),
                    packetLoss = realOrNull("packet_loss"),
                    connection = connection()
                )
            )
            HistoryKind.BUFFERBLOAT -> HistoryEntry.Bufferbloat(
                id, timestamp,
                BufferbloatResult(
                    idleMs = real("idle"),
                    downloadMs = real("download_latency"),
                    uploadMs = real("upload_latency"),
                    downloadMbps = real("download"),
                    uploadMbps = real("upload"),
                    samples = text("samples").split(';').mapNotNull(::latencySample),
                    connection = connection()
                )
            )
            HistoryKind.SURVEY -> HistoryEntry.Survey(id, timestamp, surveySummary())
            HistoryKind.UTILITY -> {
                val utility = Utility.entries.firstOrNull { it.name == text("utility") } ?: return null
                val rows = JSONArray(text("rows"))
                HistoryEntry.UtilityRun(
                    id, timestamp,
                    UtilityResult(utility, text("target"), List(rows.length()) { i ->
                        val row = rows.getJSONArray(i)
                        row.getString(0) to if (row.isNull(1)) null else row.getString(1)
                    })
                )
            }
            HistoryKind.HEATMAP -> null
        }
    }

    private fun Cursor.connection(): ConnectionState {
        val name = text("connection")
        return ConnectionState.entries.firstOrNull { it.name == name } ?: ConnectionState.OTHER
    }

    private fun latencySample(text: String): LatencySample? {
        val phase = SpeedTestPhase.entries.firstOrNull { it.name == text.substringBefore(':') } ?: return null
        return text.substringAfter(':').toDoubleOrNull()?.let { LatencySample(phase, it) }
    }

    private companion object {
        val TABLES = mapOf(
            HistoryKind.SPEED to "speed_tests",
            HistoryKind.BUFFERBLOAT to "bufferbloat_tests",
            HistoryKind.SURVEY to "surveys",
            HistoryKind.UTILITY to "utility_results"
        )
    }
}
