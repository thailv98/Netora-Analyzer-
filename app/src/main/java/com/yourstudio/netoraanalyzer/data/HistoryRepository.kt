package com.yourstudio.netoraanalyzer.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import com.yourstudio.netoraanalyzer.model.ConnectionState
import com.yourstudio.netoraanalyzer.model.HistoryEntry
import com.yourstudio.netoraanalyzer.model.SpeedTestResult
import com.yourstudio.netoraanalyzer.model.ToolType

interface HistoryRepository {
    /** Saved results, newest first. */
    val entries: Flow<List<HistoryEntry>>

    suspend fun addSpeedTest(result: SpeedTestResult)

    suspend fun delete(id: Long)

    suspend fun clear()
}

/** Must be a single instance per process: changes are announced in memory. */
class SqliteHistoryRepository(context: Context) : HistoryRepository {

    private val db = object : SQLiteOpenHelper(context.applicationContext, "history.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) = db.execSQL(
            """
            CREATE TABLE speed_tests (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp INTEGER NOT NULL,
                download REAL NOT NULL,
                upload REAL NOT NULL,
                ping REAL NOT NULL,
                jitter REAL NOT NULL,
                packet_loss REAL,
                connection TEXT NOT NULL
            )
            """.trimIndent()
        )

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private val revision = MutableStateFlow(0)

    override val entries: Flow<List<HistoryEntry>> = revision.map {
        db.readableDatabase.query("speed_tests", null, null, null, null, null, "timestamp DESC, id DESC")
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toEntry()) } }
    }.flowOn(Dispatchers.IO)

    override suspend fun addSpeedTest(result: SpeedTestResult) = change {
        insertOrThrow("speed_tests", null, ContentValues().apply {
            put("timestamp", System.currentTimeMillis())
            put("download", result.downloadMbps)
            put("upload", result.uploadMbps)
            put("ping", result.pingMs)
            put("jitter", result.jitterMs)
            put("packet_loss", result.packetLoss)
            put("connection", result.connection.name)
        })
    }

    override suspend fun delete(id: Long) = change {
        delete("speed_tests", "id = ?", arrayOf(id.toString()))
    }

    override suspend fun clear() = change { delete("speed_tests", null, null) }

    private suspend fun change(block: SQLiteDatabase.() -> Unit) = withContext(Dispatchers.IO) {
        db.writableDatabase.block()
        revision.update { it + 1 }
    }

    private fun Cursor.toEntry(): HistoryEntry {
        fun real(column: String) = getDouble(getColumnIndexOrThrow(column))
        val loss = getColumnIndexOrThrow("packet_loss")
        val connection = getString(getColumnIndexOrThrow("connection"))
        return HistoryEntry(
            id = getLong(getColumnIndexOrThrow("id")),
            tool = ToolType.SPEED_TEST,
            timestamp = getLong(getColumnIndexOrThrow("timestamp")),
            speed = SpeedTestResult(
                downloadMbps = real("download"),
                uploadMbps = real("upload"),
                pingMs = real("ping"),
                jitterMs = real("jitter"),
                packetLoss = if (isNull(loss)) null else getDouble(loss),
                connection = ConnectionState.entries.firstOrNull { it.name == connection } ?: ConnectionState.OTHER
            )
        )
    }
}
