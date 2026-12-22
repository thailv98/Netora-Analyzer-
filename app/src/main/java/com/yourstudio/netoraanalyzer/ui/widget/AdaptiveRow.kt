package com.yourstudio.netoraanalyzer.ui.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.yourstudio.netoraanalyzer.R

/** A row of equally wide children that are stacked instead when large text would not fit side by side. */
class AdaptiveRow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val isStacked = resources.configuration.run {
        fontScale >= LARGE_TEXT && screenWidthDp / fontScale < MIN_WIDTH_DP
    }

    init {
        orientation = if (isStacked) VERTICAL else HORIZONTAL
    }

    override fun addView(child: View, index: Int, params: ViewGroup.LayoutParams) {
        if (isStacked && params is LayoutParams) {
            params.width = LayoutParams.MATCH_PARENT
            params.weight = 0f
            params.marginStart = 0
            params.topMargin = if (childCount == 0) 0 else resources.getDimensionPixelSize(R.dimen.item_gap)
        }
        super.addView(child, index, params)
    }

    private companion object {
        const val LARGE_TEXT = 1.3f
        const val MIN_WIDTH_DP = 360f
    }
}
