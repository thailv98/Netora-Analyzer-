package com.yourstudio.netoraanalyzer.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/** Keeps downscaled copies of imported floor plans, so projects survive the original's removal. */
class FloorPlanStore(context: Context) {

    class Plan(val fileName: String, val width: Int, val height: Int)

    private val resolver = context.applicationContext.contentResolver
    private val directory = File(context.applicationContext.filesDir, "floorplans")

    /** Fails with an [IOException] if [source] is not a readable image. */
    fun import(source: Uri): Plan {
        val bitmap = Images.decode(MAX_SIDE) { resolver.openInputStream(source) }
        // Transparent drawings would vanish on the dark screen.
        val flat = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(bitmap, 0f, 0f, null)
        }
        bitmap.recycle()
        directory.mkdirs()
        val file = File(directory, "${UUID.randomUUID()}.jpg")
        try {
            file.outputStream().use {
                if (!flat.compress(Bitmap.CompressFormat.JPEG, 88, it)) throw IOException("Could not save the plan")
            }
        } catch (e: IOException) {
            file.delete()
            throw e
        }
        return Plan(file.name, flat.width, flat.height).also { flat.recycle() }
    }

    /** Null if the file is gone, for example after restoring a partial backup. */
    fun load(fileName: String): Bitmap? = BitmapFactory.decodeFile(File(directory, fileName).path)

    fun delete(fileName: String) {
        File(directory, fileName).delete()
    }

    private companion object {
        const val MAX_SIDE = 2400
    }
}

object Images {

    /** Decodes upright and no larger than [maxSide], without ever holding the full-size image. */
    fun decode(maxSide: Int, open: () -> InputStream?): Bitmap {
        fun stream(): InputStream = try {
            open()
        } catch (e: SecurityException) {
            throw IOException(e)
        } ?: throw IOException("No image data")

        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        stream().use { BitmapFactory.decodeStream(it, null, options) }
        val longest = maxOf(options.outWidth, options.outHeight)
        if (longest <= 0) throw IOException("Not an image")
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (longest / options.inSampleSize > maxSide) options.inSampleSize *= 2
        val bitmap = stream().use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Unsupported image")

        val degrees = try {
            stream().use { rotationOf(ExifInterface(it)) }
        } catch (_: IOException) {
            0f // Formats without metadata.
        }
        if (degrees == 0f) return bitmap
        return Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true
        )
    }

    private fun rotationOf(exif: ExifInterface): Float =
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
}
