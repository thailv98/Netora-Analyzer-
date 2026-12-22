package com.yourstudio.netoraanalyzer.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import com.yourstudio.netoraanalyzer.model.HeatmapPoint
import com.yourstudio.netoraanalyzer.model.HeatmapProject
import com.yourstudio.netoraanalyzer.model.HeatmapSummary
import java.io.IOException

interface HeatmapRepository {
    /** Most recently changed first. */
    val projects: Flow<List<HeatmapSummary>>

    /** The project and every change to it; null once it is deleted. */
    fun project(id: Long): Flow<HeatmapProject?>

    /** Copies the image and returns the new project's id. Fails with an [IOException] if it can't be read. */
    suspend fun create(name: String, plan: Uri): Long

    suspend fun rename(id: Long, name: String)

    suspend fun delete(id: Long)

    suspend fun addPoint(projectId: Long, x: Float, y: Float, rssi: Int?, bssid: String?, frequency: Int?)

    suspend fun deletePoint(projectId: Long, pointId: Long)

    suspend fun loadPlan(fileName: String): Bitmap?
}

class SqliteHeatmapRepository(
    private val db: AppDatabase,
    private val plans: FloorPlanStore
) : HeatmapRepository {

    override val projects: Flow<List<HeatmapSummary>> = db.observe { heatmapSummaries() }

    override fun project(id: Long): Flow<HeatmapProject?> = db.observe {
        query("heatmaps", null, "id = ?", arrayOf(id.toString()), null, null, null).toList {
            HeatmapProject(
                id = id,
                name = text("name"),
                planFile = text("plan_file"),
                planWidth = int("plan_width"),
                planHeight = int("plan_height"),
                points = pointsOf(id)
            )
        }.firstOrNull()
    }

    override suspend fun create(name: String, plan: Uri): Long = withContext(Dispatchers.IO) {
        val stored = plans.import(plan)
        try {
            db.change {
                insertOrThrow("heatmaps", null, ContentValues().apply {
                    put("updated_at", System.currentTimeMillis())
                    put("name", name)
                    put("plan_file", stored.fileName)
                    put("plan_width", stored.width)
                    put("plan_height", stored.height)
                })
            }
        } catch (e: Exception) {
            plans.delete(stored.fileName)
            throw e
        }
    }

    override suspend fun rename(id: Long, name: String) =
        db.change { touch(id, ContentValues().apply { put("name", name) }) }

    override suspend fun delete(id: Long) {
        val plan = db.change {
            val key = arrayOf(id.toString())
            val file = query("heatmaps", arrayOf("plan_file"), "id = ?", key, null, null, null)
                .toList { getString(0) }.firstOrNull()
            delete("heatmaps", "id = ?", key)
            file
        }
        withContext(Dispatchers.IO) { plan?.let(plans::delete) }
    }

    override suspend fun addPoint(
        projectId: Long, x: Float, y: Float, rssi: Int?, bssid: String?, frequency: Int?
    ) = db.change {
        insertOrThrow("heatmap_points", null, ContentValues().apply {
            put("heatmap_id", projectId)
            put("timestamp", System.currentTimeMillis())
            put("x", x)
            put("y", y)
            put("rssi", rssi)
            put("bssid", bssid)
            put("frequency", frequency)
        })
        touch(projectId)
    }

    override suspend fun deletePoint(projectId: Long, pointId: Long) = db.change {
        delete("heatmap_points", "id = ?", arrayOf(pointId.toString()))
        touch(projectId)
    }

    override suspend fun loadPlan(fileName: String): Bitmap? =
        withContext(Dispatchers.IO) { plans.load(fileName) }

    /** Moves the project to the top of the list. */
    private fun SQLiteDatabase.touch(id: Long, values: ContentValues = ContentValues()) {
        values.put("updated_at", System.currentTimeMillis())
        update("heatmaps", values, "id = ?", arrayOf(id.toString()))
    }

    private fun SQLiteDatabase.pointsOf(projectId: Long): List<HeatmapPoint> =
        query("heatmap_points", null, "heatmap_id = ?", arrayOf(projectId.toString()), null, null, "id").toList {
            HeatmapPoint(
                id = long("id"),
                x = real("x").toFloat(),
                y = real("y").toFloat(),
                rssi = intOrNull("rssi"),
                bssid = textOrNull("bssid"),
                frequency = intOrNull("frequency"),
                timestamp = long("timestamp")
            )
        }
}

internal fun SQLiteDatabase.heatmapSummaries(): List<HeatmapSummary> = rawQuery(
    """
    SELECT id, name, updated_at,
        (SELECT COUNT(*) FROM heatmap_points WHERE heatmap_id = heatmaps.id) AS points
    FROM heatmaps ORDER BY updated_at DESC, id DESC
    """.trimIndent(), null
).toList { HeatmapSummary(long("id"), text("name"), long("updated_at"), int("points")) }
