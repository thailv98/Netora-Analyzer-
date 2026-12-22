package com.yourstudio.netoraanalyzer.ui.premium

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.base.BillingManager
import com.yourstudio.netoraanalyzer.base.PremiumPlan
import com.yourstudio.netoraanalyzer.base.PremiumPlans
import com.yourstudio.netoraanalyzer.ui.common.StatePanel

class PremiumActivity : BaseActivity(), BillingManager.Listener {

    private lateinit var billing: BillingManager
    private lateinit var adapter: PremiumPlanAdapter
    private lateinit var statePanel: StatePanel
    private lateinit var plansGroup: View
    private lateinit var txtStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_premium)
        setupToolbar(R.string.title_premium)

        statePanel = StatePanel(findViewById(R.id.statePanel))
        plansGroup = findViewById(R.id.groupPlans)
        txtStatus = findViewById(R.id.txtBillingStatus)
        billing = BillingManager(this, this)

        adapter = PremiumPlanAdapter(PremiumPlans.ALL, ::buy)
        findViewById<RecyclerView>(R.id.rvPlans).let {
            it.layoutManager = LinearLayoutManager(this)
            it.adapter = adapter
        }

        renderPremium(BillingManager.isPremium(this))
        showStatus(R.string.premium_connecting)
        billing.start()
    }

    override fun onDestroy() {
        billing.end()
        super.onDestroy()
    }

    private fun buy(plan: PremiumPlan) {
        if (!billing.buy(this, plan.id)) {
            showMessage(R.string.premium_unavailable)
            billing.start()
        }
    }

    override fun onProductsLoaded(prices: Map<String, String>) {
        adapter.updatePrices(prices)
        showStatus(if (prices.isEmpty()) R.string.premium_unavailable else R.string.premium_footer)
    }

    override fun onBillingUnavailable() = showStatus(R.string.premium_unavailable)

    override fun onPurchasesSynced(isPremium: Boolean) = renderPremium(isPremium)

    override fun onPurchased() {
        renderPremium(true)
        showMessage(R.string.premium_unlocked)
    }

    override fun onPurchasePending() = showMessage(R.string.premium_pending)

    private fun showStatus(@StringRes text: Int) = txtStatus.setText(text)

    private fun renderPremium(isPremium: Boolean) {
        plansGroup.isVisible = !isPremium
        if (isPremium) {
            statePanel.show(
                R.drawable.ic_check,
                getString(R.string.premium_active_title),
                getString(R.string.premium_active_message)
            )
        } else {
            statePanel.hide()
        }
    }
}
