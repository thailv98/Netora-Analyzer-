package com.yourstudio.netoraanalyzer.ui.premium

import android.app.Activity
import android.content.Intent
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BillingManager

/** The one place that decides what needs premium. Everything not listed here is free. */
object PremiumGate {

    /** Heatmap projects that can be created without premium. Existing ones always stay usable. */
    const val FREE_HEATMAPS = 1

    fun canCreateHeatmap(existing: Int, isPremium: Boolean) = isPremium || existing < FREE_HEATMAPS

    /** Runs [action], or opens the premium screen if it is locked. */
    fun run(activity: Activity, action: () -> Unit) {
        if (BillingManager.isPremium(activity)) action()
        else activity.startActivity(Intent(activity, PremiumActivity::class.java))
    }

    /** Marks a locked action, so that the premium screen is no surprise. */
    fun label(activity: Activity, title: Int): String {
        val text = activity.getString(title)
        return if (BillingManager.isPremium(activity)) text else activity.getString(R.string.premium_action, text)
    }
}
