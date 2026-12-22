package com.yourstudio.netoraanalyzer.ui.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.model.HeatmapMath
import com.yourstudio.netoraanalyzer.model.HeatmapPoint
import com.yourstudio.netoraanalyzer.model.HeatmapProject
import kotlin.math.max

/** Draws floor plan, signal colors and points, on screen and into exported images. */
class HeatmapPainter(private val context: Context) {

    /** Weakest to strongest. Floor plans and exports look the same in light and dark mode. */
    private val stops = listOf(
        HeatmapMath.ColorStop(-85, color(R.color.heat_weak)),
        HeatmapMath.ColorStop(-70, color(R.color.heat_fair)),
        HeatmapMath.ColorStop(-60, color(R.color.heat_good)),
        HeatmapMath.ColorStop(-50, color(R.color.heat_excellent))
    )

    private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val heatPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 165 }
    private val planPaint = Paint().apply { color = Color.WHITE }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = color(R.color.brand_navy)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        color = color(R.color.brand_navy)
    }

    /** Null without points. Slow enough to belong on a background thread. */
    fun renderHeat(project: HeatmapProject): Bitmap? {
        if (project.points.isEmpty()) return null
        val grid = HeatmapMath.render(project.points, project.planWidth, project.planHeight, stops)
        return Bitmap.createBitmap(grid.pixels, grid.width, grid.height, Bitmap.Config.ARGB_8888)
    }

    /** A missing [plan] leaves a blank sheet, so that measurements stay usable. */
    fun drawMap(canvas: Canvas, area: RectF, plan: Bitmap?, heat: Bitmap?) {
        if (plan == null) canvas.drawRect(area, planPaint) else canvas.drawBitmap(plan, null, area, imagePaint)
        heat?.let { canvas.drawBitmap(it, null, area, heatPaint) }
    }

    fun drawPoint(canvas: Canvas, x: Float, y: Float, radius: Float, point: HeatmapPoint) {
        // The same scale as the map around it.
        fillPaint.color = HeatmapMath.colorOf((point.rssi ?: HeatmapMath.DISCONNECTED_DBM).toFloat(), stops)
        ringPaint.strokeWidth = radius * 0.14f
        canvas.drawCircle(x, y, radius, fillPaint)
        canvas.drawCircle(x, y, radius, ringPaint)
        labelPaint.textSize = radius * 0.85f
        canvas.drawText(point.rssi?.toString() ?: "×", x, y + radius * 0.3f, labelPaint)
    }

    /** The whole project as one picture with its name and color scale. */
    fun export(project: HeatmapProject, plan: Bitmap?, heat: Bitmap?): Bitmap {
        val scale = EXPORT_SIDE / max(project.planWidth, project.planHeight).toFloat()
        val width = project.planWidth * scale
        val height = project.planHeight * scale
        val unit = EXPORT_SIDE / 100f
        val footer = unit * 11
        val fullWidth = max(width, EXPORT_SIDE * 0.5f)
        val image = Bitmap.createBitmap(fullWidth.toInt(), (height + footer).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.drawColor(color(R.color.brand_navy))
        val area = RectF((fullWidth - width) / 2, 0f, (fullWidth + width) / 2, height)
        drawMap(canvas, area, plan, heat)
        project.points.forEach {
            drawPoint(canvas, area.left + it.x * width, it.y * height, unit * 2, it)
        }

        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color(R.color.on_primary)
            textSize = unit * 3
        }
        val brand = context.getString(R.string.app_name)
        val margin = unit * 2
        val brandWidth = text.measureText(brand)
        val room = fullWidth - brandWidth - margin * 4
        val shown = text.breakText(project.name, true, room, null)
        canvas.drawText(project.name.take(shown), margin, height + unit * 4, text)
        text.color = color(R.color.on_hero)
        canvas.drawText(brand, fullWidth - margin - brandWidth, height + unit * 4, text)

        text.textSize = unit * 2
        val weak = "−85 dBm"
        val strong = "−50 dBm"
        val labelWidth = text.measureText(strong) + unit
        val scaleArea = RectF(margin + labelWidth, height + unit * 7, fullWidth - margin - labelWidth, height + unit * 8.6f)
        canvas.drawText(weak, margin, scaleArea.bottom, text)
        canvas.drawText(strong, scaleArea.right + unit, scaleArea.bottom, text)
        fillPaint.shader = LinearGradient(
            scaleArea.left, 0f, scaleArea.right, 0f,
            stops.map { it.color }.toIntArray(),
            stops.map { (it.dbm - stops.first().dbm) / (stops.last().dbm - stops.first().dbm).toFloat() }.toFloatArray(),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(scaleArea, unit, unit, fillPaint)
        fillPaint.shader = null
        return image
    }

    private fun color(id: Int) = ContextCompat.getColor(context, id)

    private companion object {
        const val EXPORT_SIDE = 2000f
    }
}
