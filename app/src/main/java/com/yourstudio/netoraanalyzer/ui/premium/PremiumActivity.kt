package com.yourstudio.netoraanalyzer.ui.premium

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.base.BillingError
import com.yourstudio.netoraanalyzer.base.BillingManager
import com.yourstudio.netoraanalyzer.base.PremiumPlan
import com.yourstudio.netoraanalyzer.ui.common.StatePanel
import com.yourstudio.netoraanalyzer.ui.common.label

class PremiumActivity : BaseActivity(), BillingManager.Listener {

    private lateinit var billing: BillingManager
    private lateinit var statePanel: StatePanel
    private val adapter = PremiumPlanAdapter(::buy)

    /** The user asked to restore and is waiting for an answer. */
    private var isRestoring = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_premium)
        setupToolbar(R.string.title_premium)
        statePanel = StatePanel(findViewById(R.id.statePanel))
        findViewById<RecyclerView>(R.id.rvPlans).let {
            it.layoutManager = LinearLayoutManager(this)
            it.adapter = adapter
        }
        findViewById<View>(R.id.btnRestore).setOnClickListener { restore() }
        billing = BillingManager(this, this)
        renderPremium(BillingManager.isPremium(this))
        loadPlans()
    }

    // A pending payment may have completed while another app was in front.
    override fun onStart() {
        super.onStart()
        billing.syncPurchases()
    }

    override fun onDestroy() {
        billing.end()
        super.onDestroy()
    }

    private fun loadPlans() {
        if (BillingManager.isPremium(this)) return
        statePanel.showLoading()
        billing.loadProducts()
    }

    private fun buy(plan: PremiumPlan) {
        if (!billing.buy(this, plan.id)) {
            showMessage(R.string.billing_failed)
            billing.loadProducts()
        }
    }

    private fun restore() {
        isRestoring = true
        showMessage(R.string.restore_checking)
        billing.syncPurchases()
    }

    override fun onProductsLoaded(prices: Map<String, String>) {
        if (BillingManager.isPremium(this)) return
        adapter.submit(prices)
        if (prices.isEmpty()) showError(BillingError.UNAVAILABLE) else statePanel.hide()
        findViewById<View>(R.id.groupPlans).isVisible = prices.isNotEmpty()
    }

    override fun onBillingError(error: BillingError) {
        if (isRestoring) {
            isRestoring = false
            showMessage(error.label)
        }
        // Prices that are already on screen can stay.
        if (!BillingManager.isPremium(this) && adapter.itemCount == 0) showError(error)
    }

    override fun onPurchasesSynced(isPremium: Boolean, isPending: Boolean) {
        renderPremium(isPremium)
        findViewById<TextView>(R.id.txtPending).isVisible = isPending && !isPremium
        if (!isPremium && adapter.itemCount == 0) loadPlans()
        if (isRestoring) {
            isRestoring = false
            showMessage(if (isPremium) R.string.restore_done else R.string.restore_none)
        }
    }

    override fun onPurchased() {
        renderPremium(true)
        showMessage(R.string.premium_unlocked)
    }

    override fun onPurchasePending() {
        findViewById<TextView>(R.id.txtPending).isVisible = true
        showMessage(R.string.premium_pending)
    }

    override fun onPurchaseFailed(error: BillingError) = showMessage(error.label)

    private fun showError(error: BillingError) = statePanel.show(
        R.drawable.ic_cloud_off,
        getString(R.string.billing_error_title),
        getString(error.label),
        R.string.action_retry,
        ::loadPlans
    )

    private fun renderPremium(isPremium: Boolean) {
        findViewById<View>(R.id.groupPlans).isVisible = !isPremium && adapter.itemCount > 0
        findViewById<View>(R.id.btnRestore).isVisible = !isPremium
        findViewById<TextView>(R.id.txtPremiumMessage).setText(
            if (isPremium) R.string.premium_active_message else R.string.premium_message
        )
        findViewById<TextView>(R.id.txtPremiumHeading).setText(
            if (isPremium) R.string.premium_active_title else R.string.premium_heading
        )
        if (isPremium) {
            findViewById<View>(R.id.txtPending).isVisible = false
            statePanel.hide()
        }
    }
}
