package com.yourstudio.netoraanalyzer.base

import androidx.annotation.StringRes
import com.yourstudio.netoraanalyzer.R

/** @property id product id of the one-time product in Google Play, which also sets the price */
data class PremiumPlan(
    val id: String,
    @StringRes val title: Int,
    val highlight: Boolean = false
)

/** Pay-what-you-want: every plan unlocks the same features. */
object PremiumPlans {
    val ALL = listOf(
        PremiumPlan("premium_basic", R.string.plan_small),
        PremiumPlan("premium_standard", R.string.plan_medium, highlight = true),
        PremiumPlan("premium_plus", R.string.plan_large),
        PremiumPlan("premium_pro", R.string.plan_extra_large),
        PremiumPlan("premium_lifetime", R.string.plan_max)
    )
}
