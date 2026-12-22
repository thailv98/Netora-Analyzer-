package com.yourstudio.netoraanalyzer.ui.common

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** Builds intents for the system share sheet, which also offers saving to files. */
object Sharing {

    fun text(subject: String, text: String): Intent = chooser(
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, text)
    )

    /** Fails with an [IOException], for example when storage is full. */
    suspend fun csv(context: Context, name: String, rows: List<List<Any?>>): Intent =
        file(context, "$name.csv", "text/csv") { it.write(Csv.encode(rows).toByteArray()) }

    /** Fails with an [IOException], for example when storage is full. */
    suspend fun image(context: Context, name: String, bitmap: Bitmap): Intent =
        file(context, "$name.png", "image/png") { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private suspend fun file(
        context: Context, name: String, type: String, write: (OutputStream) -> Unit
    ): Intent = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "shared").apply { mkdirs() }
        // Another app may still be reading the last one, so only older files are cleaned up.
        folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
        val file = File(folder, name.replace(Regex("[^\\p{L}\\p{N}._-]+"), "_"))
        file.outputStream().use(write)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        chooser(
            Intent(Intent.ACTION_SEND)
                .setType(type)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .apply { clipData = ClipData.newRawUri(name, uri) }
        )
    }

    private fun chooser(intent: Intent): Intent = Intent.createChooser(intent, null)
        .addFlags(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)

    private const val KEEP_MS = 60 * 60 * 1_000L
}

object Csv {
    fun encode(rows: List<List<Any?>>): String =
        rows.joinToString("") { row -> row.joinToString(",") { field(it) } + "\r\n" }

    private fun field(value: Any?): String {
        if (value == null) return ""
        if (value !is String) return value.toString()
        // Spreadsheets would run a name such as "=1+1" as a formula.
        val safe = if (value.isNotEmpty() && value[0] in "=+-@") "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
}
