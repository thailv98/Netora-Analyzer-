package com.yourstudio.netoraanalyzer.data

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

/** Must be a single instance per process: changes are announced in memory. */
class AppDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "history.db", null, 2) {

    private val revision = MutableStateFlow(0)

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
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
        onUpgrade(db, 1, 2)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) VERSION_2.forEach(db::execSQL)
    }

    /** Runs [read] now and again after every announced change. */
    fun <T> observe(read: SQLiteDatabase.() -> T): Flow<T> =
        revision.map { readableDatabase.read() }.flowOn(Dispatchers.IO)

    suspend fun <T> read(read: SQLiteDatabase.() -> T): T =
        withContext(Dispatchers.IO) { readableDatabase.read() }

    /** Applies [block] as one transaction. Pass [announce] = false when no list depends on it yet. */
    suspend fun <T> change(announce: Boolean = true, block: SQLiteDatabase.() -> T): T =
        withContext(Dispatchers.IO) {
            val db = writableDatabase
            db.beginTransaction()
            val result = try {
                db.block().also { db.setTransactionSuccessful() }
            } finally {
                db.endTransaction()
            }
            if (announce) revision.update { it + 1 }
            result
        }

    private companion object {
        val VERSION_2 = listOf(
            """
            CREATE TABLE bufferbloat_tests (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp INTEGER NOT NULL,
                idle REAL NOT NULL,
                download_latency REAL NOT NULL,
                upload_latency REAL NOT NULL,
                download REAL NOT NULL,
                upload REAL NOT NULL,
                samples TEXT NOT NULL,
                connection TEXT NOT NULL
            )
            """,
            """
            CREATE TABLE utility_results (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp INTEGER NOT NULL,
                utility TEXT NOT NULL,
                target TEXT NOT NULL,
                rows TEXT NOT NULL
            )
            """,
            """
            CREATE TABLE surveys (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp INTEGER NOT NULL,
                network TEXT,
                finished INTEGER NOT NULL DEFAULT 0,
                interrupted INTEGER NOT NULL DEFAULT 0,
                duration INTEGER NOT NULL DEFAULT 0,
                average INTEGER,
                weak_zones INTEGER NOT NULL DEFAULT 0,
                dead_zones INTEGER NOT NULL DEFAULT 0
            )
            """,
            """
            CREATE TABLE survey_samples (
                survey_id INTEGER NOT NULL REFERENCES surveys(id) ON DELETE CASCADE,
                offset_ms INTEGER NOT NULL,
                rssi INTEGER,
                place TEXT,
                bssid TEXT,
                PRIMARY KEY (survey_id, offset_ms)
            )
            """,
            """
            CREATE TABLE heatmaps (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                updated_at INTEGER NOT NULL,
                name TEXT NOT NULL,
                plan_file TEXT NOT NULL,
                plan_width INTEGER NOT NULL,
                plan_height INTEGER NOT NULL
            )
            """,
            """
            CREATE TABLE heatmap_points (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                heatmap_id INTEGER NOT NULL REFERENCES heatmaps(id) ON DELETE CASCADE,
                timestamp INTEGER NOT NULL,
                x REAL NOT NULL,
                y REAL NOT NULL,
                rssi INTEGER,
                bssid TEXT,
                frequency INTEGER
            )
            """,
            "CREATE INDEX heatmap_points_by_heatmap ON heatmap_points(heatmap_id)"
        ).map { it.trimIndent() }
    }
}

// ---- Cursor access by column name

internal fun <T> Cursor.toList(read: Cursor.() -> T): List<T> =
    use { buildList { while (moveToNext()) add(read()) } }

internal fun Cursor.long(column: String): Long = getLong(getColumnIndexOrThrow(column))
internal fun Cursor.int(column: String): Int = getInt(getColumnIndexOrThrow(column))
internal fun Cursor.real(column: String): Double = getDouble(getColumnIndexOrThrow(column))
internal fun Cursor.text(column: String): String = getString(getColumnIndexOrThrow(column))
internal fun Cursor.textOrNull(column: String): String? = getString(getColumnIndexOrThrow(column))

internal fun Cursor.intOrNull(column: String): Int? =
    getColumnIndexOrThrow(column).let { if (isNull(it)) null else getInt(it) }

internal fun Cursor.realOrNull(column: String): Double? =
    getColumnIndexOrThrow(column).let { if (isNull(it)) null else getDouble(it) }
