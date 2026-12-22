package com.yourstudio.netoraanalyzer.ui.widget

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import com.yourstudio.netoraanalyzer.R

/** Label/value rows. Reuses its rows, so it can be updated every second. */
class DetailListView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    init {
        orientation = VERTICAL
    }

    /** A null value is shown as a dash. */
    fun submit(rows: List<Pair<String, String?>>) {
        while (childCount > rows.size) removeViewAt(childCount - 1)
        while (childCount < rows.size) {
            LayoutInflater.from(context).inflate(R.layout.item_detail_row, this, true)
        }
        rows.forEachIndexed { i, (label, value) ->
            val row = getChildAt(i)
            row.findViewById<TextView>(R.id.txtDetailLabel).setTextIfChanged(label)
            row.findViewById<TextView>(R.id.txtDetailValue)
                .setTextIfChanged(value ?: context.getString(R.string.no_value))
        }
    }

    private fun TextView.setTextIfChanged(value: String) {
        if (text.toString() != value) text = value
    }
}
