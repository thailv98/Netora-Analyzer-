package com.yourstudio.netoraanalyzer

import android.content.Context
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yourstudio.netoraanalyzer.data.AppDatabase
import com.yourstudio.netoraanalyzer.data.FloorPlanStore
import com.yourstudio.netoraanalyzer.data.SqliteHeatmapRepository
import com.yourstudio.netoraanalyzer.data.SqliteHistoryRepository
import com.yourstudio.netoraanalyzer.data.SqliteSurveyRepository
import com.yourstudio.netoraanalyzer.model.HistoryEntry
import com.yourstudio.netoraanalyzer.model.SurveySample
import com.yourstudio.netoraanalyzer.model.Utility
import com.yourstudio.netoraanalyzer.model.UtilityResult
import com.yourstudio.netoraanalyzer.ui.tools.QrCodes
import com.yourstudio.netoraanalyzer.ui.widget.HeatmapPainter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class StorageTest {

    /** Keeps the test away from the app's own data. */
    private class Sandbox(base: Context) : ContextWrapper(base) {
        override fun getApplicationContext() = this
        override fun getFilesDir() = File(super.getFilesDir(), "test").apply { mkdirs() }
        override fun getDatabasePath(name: String): File = super.getDatabasePath("test_$name")
        override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?) =
            super.openOrCreateDatabase("test_$name", mode, factory)
        override fun openOrCreateDatabase(
            name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?, handler: DatabaseErrorHandler?
        ) = super.openOrCreateDatabase("test_$name", mode, factory, handler)
    }

    private val context = Sandbox(InstrumentationRegistry.getInstrumentation().targetContext)

    @After
    fun cleanUp() {
        context.baseContext.deleteDatabase("test_history.db")
        context.filesDir.deleteRecursively()
    }

    @Test
    fun updateKeepsOldSpeedTests() = runBlocking {
        context.getDatabasePath("history.db").parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("history.db"), null).use {
            it.execSQL(
                "CREATE TABLE speed_tests (id INTEGER PRIMARY KEY AUTOINCREMENT, timestamp INTEGER NOT NULL, " +
                    "download REAL NOT NULL, upload REAL NOT NULL, ping REAL NOT NULL, jitter REAL NOT NULL, " +
                    "packet_loss REAL, connection TEXT NOT NULL)"
            )
            it.execSQL("INSERT INTO speed_tests VALUES (7, 1, 94.2, 21.5, 18.4, 2.3, NULL, 'WIFI')")
            it.version = 1
        }
        val history = SqliteHistoryRepository(AppDatabase(context))
        val result = UtilityResult(Utility.PING, "example.com", listOf("Replies" to "10 of 10", "Lost" to null))
        history.addUtility(result)
        val entries = history.entries.first()
        assertEquals(94.2, entries.filterIsInstance<HistoryEntry.Speed>().single().result.downloadMbps, 0.0)
        assertEquals(result, entries.filterIsInstance<HistoryEntry.UtilityRun>().single().result)
    }

    @Test
    fun heatmapIsKeptAcrossRestarts() = runBlocking {
        val plan = File(context.filesDir, "plan.png")
        plan.outputStream().use {
            Bitmap.createBitmap(3_000, 2_000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        fun open() = SqliteHeatmapRepository(AppDatabase(context), FloorPlanStore(context))
        val id = open().create("Home", Uri.fromFile(plan))
        open().addPoint(id, 0.5f, 0.5f, -55, "aa", 5180)
        open().addPoint(id, 0.9f, 0.9f, null, null, null)

        val project = open().project(id).first()!!
        assertEquals(listOf(-55, null), project.points.map { it.rssi })
        val image = open().loadPlan(project.planFile)
        assertNotNull(image)
        val painter = HeatmapPainter(context)
        assertTrue(painter.export(project, image, painter.renderHeat(project)).width > 0)
        open().delete(id)
        assertNull(open().project(id).first())
        assertNull(open().loadPlan(project.planFile))
    }

    @Test
    fun interruptedSurveyIsRecovered() = runBlocking {
        fun open() = SqliteSurveyRepository(AppDatabase(context))
        val id = open().start("Home")
        repeat(10) { open().addSample(id, SurveySample(it * 1_000L, -85, "Cellar", null)) }
        open().recover()
        val survey = SqliteHistoryRepository(AppDatabase(context)).entries.first().single() as HistoryEntry.Survey
        assertTrue(survey.summary.isInterrupted)
        assertEquals(1, survey.summary.deadZones)
    }

    @Test
    fun qrCodesCanBeReadBack() {
        assertEquals("WIFI:T:WPA;S:Café;P:password;;", QrCodes.decode(QrCodes.encode("WIFI:T:WPA;S:Café;P:password;;", 720)!!))
    }
}
