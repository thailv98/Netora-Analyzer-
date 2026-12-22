package com.yourstudio.netoraanalyzer.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.withStyledAttributes
import com.yourstudio.netoraanalyzer.R

/** Empty plot area: grid and axis labels only. Data layers arrive with real measurements. */
class PlotGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var columns = 6
    private var rows = 6
    private var xLabels = emptyList<String>()
    private var yLabels = emptyList<String>()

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

    init {
        context.withStyledAttributes(attrs, R.styleable.PlotGridView) {
            columns = getInt(R.styleable.PlotGridView_plotColumns, columns)
            rows = getInt(R.styleable.PlotGridView_plotRows, rows)
        }
    }

    /** One label per vertical and horizontal grid line, both spread evenly. */
    fun setAxes(x: List<String>, y: List<String>) {
        xLabels = x
        yLabels = y
        columns = x.size - 1
        rows = y.size - 1
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val textSize = labelPaint.textSize
        val labelWidth = yLabels.maxOfOrNull { labelPaint.measureText(it) } ?: 0f
        val left = if (yLabels.isEmpty()) density else labelWidth + 8 * density
        val right = width - if (xLabels.isEmpty()) density else 10 * density
        val top = if (yLabels.isEmpty()) density else textSize / 2
        val bottom = height - if (xLabels.isEmpty()) density else textSize + 8 * density

        labelPaint.textAlign = Paint.Align.CENTER
        for (i in 0..columns) {
            val x = left + (right - left) * i / columns
            canvas.drawLine(x, top, x, bottom, linePaint)
            xLabels.getOrNull(i)?.let { canvas.drawText(it, x, height - 2 * density, labelPaint) }
        }
        labelPaint.textAlign = Paint.Align.RIGHT
        for (i in 0..rows) {
            val y = top + (bottom - top) * i / rows
            canvas.drawLine(left, y, right, y, linePaint)
            yLabels.getOrNull(i)?.let {
                canvas.drawText(it, labelWidth, y + textSize * 0.35f, labelPaint)
            }
        }
    }
}
