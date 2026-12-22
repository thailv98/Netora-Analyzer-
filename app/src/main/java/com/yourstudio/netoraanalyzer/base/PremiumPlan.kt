package com.yourstudio.netoraanalyzer.base

data class PremiumPlan(
    val id: String,
    val title: String,
    val price: String,
    val highlight: Boolean = false
)

/** One-time products. Prices are reference values, replaced by Google Play's once loaded. */
object PremiumPlans {
    val ALL = listOf(
        PremiumPlan("premium_basic", "Basic", "9.000đ"),
        PremiumPlan("premium_standard", "Standard", "29.000đ", true),
        PremiumPlan("premium_plus", "Plus", "49.000đ"),
        PremiumPlan("premium_pro", "Pro", "99.000đ"),
        PremiumPlan("premium_lifetime", "Lifetime", "199.000đ")
    )
}
