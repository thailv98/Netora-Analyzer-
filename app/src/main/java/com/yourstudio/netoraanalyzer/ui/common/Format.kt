package com.yourstudio.netoraanalyzer.ui.common

import java.util.Locale

/** Number formats shared by the live readings and the history. */
object Format {
    fun mbps(value: Double): String = when {
        value < 10 -> decimals(value, 2)
        value < 100 -> decimals(value, 1)
        else -> decimals(value, 0)
    }

    fun ms(value: Double): String = decimals(value, if (value < 10) 1 else 0)

    fun percent(value: Double): String = decimals(value, if (value % 1.0 == 0.0) 0 else 1)

    private fun decimals(value: Double, digits: Int) =
        String.format(Locale.getDefault(), "%.${digits}f", value)
}
