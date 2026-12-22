package com.yourstudio.netoraanalyzer.ui.widget

import android.content.Context
import android.util.AttributeSet
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.withStyledAttributes
import com.yourstudio.netoraanalyzer.R

/** Labelled reading. Shows a dash until [setValue] receives a real measurement. */
class MetricTileView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val txtValue: TextView

    init {
        orientation = VERTICAL
        setBackgroundResource(R.drawable.bg_card)
        val pad = resources.getDimensionPixelSize(R.dimen.card_padding)
        setPadding(pad, pad, pad, pad)
        inflate(context, R.layout.view_metric_tile, this)
        txtValue = findViewById(R.id.txtMetricValue)
        context.withStyledAttributes(attrs, R.styleable.MetricTileView) {
            findViewById<TextView>(R.id.txtMetricLabel).text =
                getString(R.styleable.MetricTileView_metricLabel)
            findViewById<TextView>(R.id.txtMetricUnit).text =
                getString(R.styleable.MetricTileView_metricUnit)
        }
        setValue(null)
    }

    fun setValue(value: String?) {
        txtValue.text = value ?: context.getString(R.string.no_value)
        txtValue.contentDescription = value ?: context.getString(R.string.no_reading)
    }
}
