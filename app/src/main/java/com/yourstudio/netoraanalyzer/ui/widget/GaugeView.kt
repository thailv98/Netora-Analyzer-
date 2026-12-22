package com.yourstudio.netoraanalyzer.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.withStyledAttributes
import com.yourstudio.netoraanalyzer.R
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt

/** 270° gauge. Draws an empty track and a dash until [value] holds a real measurement. */
class GaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var value: Float? = null
        set(value) {
            field = value
            updateDescription()
            invalidate()
        }

    /** Overrides the rounded value in the middle, for readings that need decimals. */
    var valueText: String? = null
        set(value) {
            field = value
            updateDescription()
            invalidate()
        }

    private var unit = ""
    private var isLogarithmic = false
    private var minValue = 0f
    private var maxValue = 100f

    private val density = resources.displayMetrics.density
    private val arc = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 14 * density
        color = ContextCompat.getColor(context, R.color.surface_high)
    }
    private val valuePaint = Paint(trackPaint)
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.5f * density
        color = ContextCompat.getColor(context, R.color.outline)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        color = ContextCompat.getColor(context, R.color.text_primary)
    }
    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = ContextCompat.getColor(context, R.color.text_secondary)
    }

    init {
        context.withStyledAttributes(attrs, R.styleable.GaugeView) {
            unit = getString(R.styleable.GaugeView_gaugeUnit).orEmpty()
            minValue = getFloat(R.styleable.GaugeView_gaugeMin, minValue)
            maxValue = getFloat(R.styleable.GaugeView_gaugeMax, maxValue)
            isLogarithmic = getBoolean(R.styleable.GaugeView_gaugeLogarithmic, false)
        }
        updateDescription()
    }

    private fun updateDescription() {
        contentDescription = displayText()?.let { "$it $unit" }
            ?: context.getString(R.string.no_reading)
    }

    private fun displayText(): String? = value?.let { valueText ?: it.roundToInt().toString() }

    /** Share of the arc to fill; the logarithmic scale keeps slow speeds readable. */
    private fun fractionOf(reading: Float): Float {
        val offset = (reading - minValue).coerceAtLeast(0f)
        val range = maxValue - minValue
        val fraction = if (isLogarithmic) ln(1 + offset) / ln(1 + range) else offset / range
        return fraction.coerceIn(0f, 1f)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val radius = min(w, h) / 2f - trackPaint.strokeWidth
        arc.set(w / 2f - radius, h / 2f - radius, w / 2f + radius, h / 2f + radius)
        textPaint.textSize = radius * 0.5f
        unitPaint.textSize = radius * 0.17f
        // Blend back to the start color across the open part so the first round cap stays blue.
        val start = ContextCompat.getColor(context, R.color.primary)
        val end = ContextCompat.getColor(context, R.color.accent)
        valuePaint.shader = SweepGradient(
            arc.centerX(), arc.centerY(),
            intArrayOf(start, end, end, start, start),
            floatArrayOf(0f, SWEEP / 360f, 0.85f, 0.9f, 1f)
        )
    }

    override fun onDraw(canvas: Canvas) {
        val cx = arc.centerX()
        val cy = arc.centerY()
        val radius = arc.width() / 2f

        // The sweep starts at the bottom-left, so rotate instead of offsetting every angle.
        canvas.save()
        canvas.rotate(START_ANGLE, cx, cy)
        canvas.drawArc(arc, 0f, SWEEP, false, trackPaint)
        value?.let {
            canvas.drawArc(arc, 0f, SWEEP * fractionOf(it), false, valuePaint)
        }
        val inner = radius - trackPaint.strokeWidth
        for (i in 0..TICKS) {
            canvas.drawLine(cx + inner - 7 * density, cy, cx + inner, cy, tickPaint)
            canvas.rotate(SWEEP / TICKS, cx, cy)
        }
        canvas.restore()

        val text = displayText() ?: context.getString(R.string.no_value)
        canvas.drawText(text, cx, cy + textPaint.textSize * 0.3f, textPaint)
        canvas.drawText(unit, cx, cy + textPaint.textSize * 0.3f + unitPaint.textSize * 1.8f, unitPaint)
    }

    private companion object {
        const val START_ANGLE = 135f
        const val SWEEP = 270f
        const val TICKS = 27
    }
}
