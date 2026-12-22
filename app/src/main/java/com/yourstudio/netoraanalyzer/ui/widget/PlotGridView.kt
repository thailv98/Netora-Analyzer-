package com.yourstudio.netoraanalyzer.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.content.withStyledAttributes
import androidx.core.graphics.ColorUtils
import com.yourstudio.netoraanalyzer.R
import kotlin.math.min

/** Plot area with grid, axis labels and curves. Positions run from 0 to 1, starting bottom-left. */
class PlotGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    class Tick(val label: String, val position: Float)

    class Point(val x: Float, val y: Float)

    class Curve(
        val points: List<Point>,
        @ColorInt val color: Int,
        val filled: Boolean = true,
        /** Drawn above the highest point. */
        val label: String? = null,
        val emphasized: Boolean = false
    )

    private var xTicks: List<Tick>
    private var yTicks: List<Tick>
    private var curves = emptyList<Curve>()

    private val density = resources.displayMetrics.density
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = ContextCompat.getColor(context, R.color.outline)
        pathEffect = DashPathEffect(floatArrayOf(4 * density, 4 * density), 0f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = resources.getDimension(R.dimen.text_plot_label)
    }
    private val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val curveLabelPaint = TextPaint(labelPaint).apply { textAlign = Paint.Align.CENTER }
    private val path = Path()

    init {
        var columns = 6
        var rows = 6
        context.withStyledAttributes(attrs, R.styleable.PlotGridView) {
            columns = getInt(R.styleable.PlotGridView_plotColumns, columns)
            rows = getInt(R.styleable.PlotGridView_plotRows, rows)
        }
        xTicks = List(columns + 1) { Tick("", it / columns.toFloat()) }
        yTicks = List(rows + 1) { Tick("", it / rows.toFloat()) }
    }

    fun setAxes(x: List<Tick>, y: List<Tick>) {
        xTicks = x
        yTicks = y
        invalidate()
    }

    fun setCurves(newCurves: List<Curve>) {
        curves = newCurves
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val textSize = labelPaint.textSize
        val labelWidth = yTicks.maxOfOrNull { labelPaint.measureText(it.label) } ?: 0f
        val hasXLabels = xTicks.any { it.label.isNotEmpty() }
        val left = if (labelWidth == 0f) density else labelWidth + 8 * density
        val right = width - if (hasXLabels) 10 * density else density
        val top = if (labelWidth == 0f) density else textSize / 2
        val bottom = height - if (hasXLabels) textSize + 8 * density else density
        fun x(position: Float) = left + (right - left) * position
        fun y(position: Float) = bottom - (bottom - top) * position

        labelPaint.textAlign = Paint.Align.CENTER
        xTicks.forEach {
            canvas.drawLine(x(it.position), top, x(it.position), bottom, linePaint)
            canvas.drawText(it.label, x(it.position), height - 2 * density, labelPaint)
        }
        labelPaint.textAlign = Paint.Align.RIGHT
        yTicks.forEach {
            canvas.drawLine(left, y(it.position), right, y(it.position), linePaint)
            canvas.drawText(it.label, labelWidth, min(y(it.position) + textSize * 0.35f, height - density), labelPaint)
        }

        canvas.save()
        canvas.clipRect(left, 0f, right, bottom)
        curves.forEach { curve ->
            if (curve.points.isEmpty()) return@forEach
            path.rewind()
            curve.points.forEachIndexed { i, p ->
                if (i == 0) path.moveTo(x(p.x), y(p.y)) else path.lineTo(x(p.x), y(p.y))
            }
            curvePaint.color = curve.color
            curvePaint.strokeWidth = (if (curve.emphasized) 3f else 1.5f) * density
            canvas.drawPath(path, curvePaint)
            if (curve.filled) {
                path.lineTo(x(curve.points.last().x), bottom)
                path.lineTo(x(curve.points.first().x), bottom)
                path.close()
                fillPaint.color = ColorUtils.setAlphaComponent(curve.color, if (curve.emphasized) 70 else 30)
                canvas.drawPath(path, fillPaint)
            }
        }
        canvas.restore()

        curves.forEach { curve ->
            val fullLabel = curve.label ?: return@forEach
            val label = TextUtils.ellipsize(fullLabel, curveLabelPaint, (right - left) * MAX_LABEL_SHARE, TextUtils.TruncateAt.END)
                .toString()
            val peak = curve.points.maxOf { it.y }
            val center = (curve.points.first().x + curve.points.last().x) / 2
            val half = curveLabelPaint.measureText(label) / 2
            curveLabelPaint.color = curve.color
            canvas.drawText(
                label,
                x(center).coerceIn(left + half, maxOf(left + half, right - half)),
                (y(peak) - 4 * density).coerceAtLeast(textSize),
                curveLabelPaint
            )
        }
    }

    private companion object {
        /** Long network names must not hide their neighbors. */
        const val MAX_LABEL_SHARE = 0.4f
    }
}
