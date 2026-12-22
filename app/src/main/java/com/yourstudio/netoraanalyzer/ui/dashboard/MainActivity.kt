package com.yourstudio.netoraanalyzer.ui.dashboard

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.base.BillingManager
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.ConnectionState
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.ui.common.MenuRow
import com.yourstudio.netoraanalyzer.ui.common.MenuRowAdapter
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.history.HistoryActivity
import com.yourstudio.netoraanalyzer.ui.network.NetworkInfoActivity
import com.yourstudio.netoraanalyzer.ui.premium.PremiumActivity
import com.yourstudio.netoraanalyzer.ui.settings.AboutActivity
import com.yourstudio.netoraanalyzer.ui.settings.SettingsActivity
import com.yourstudio.netoraanalyzer.ui.tools.BufferbloatActivity
import com.yourstudio.netoraanalyzer.ui.tools.DeadZoneActivity
import com.yourstudio.netoraanalyzer.ui.tools.HeatmapActivity
import com.yourstudio.netoraanalyzer.ui.tools.NetworkToolsActivity
import com.yourstudio.netoraanalyzer.ui.tools.SignalMeterActivity
import com.yourstudio.netoraanalyzer.ui.tools.SpeedTestActivity
import com.yourstudio.netoraanalyzer.ui.tools.WifiAnalyzerActivity
import com.yourstudio.netoraanalyzer.ui.tools.WifiQrActivity

class MainActivity : BaseActivity() {

    private val viewModel: DashboardViewModel by viewModels {
        viewModelFactory {
            initializer { DashboardViewModel(Repositories.network(applicationContext)) }
        }
    }

    private lateinit var billing: BillingManager
    private val moreAdapter = MenuRowAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_Netora) // Replaces the splash theme.
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        setupBilling()
        setupTopActions()
        setupTools()
        observe(viewModel.connection, ::renderConnection)
    }

    override fun onResume() {
        super.onResume()
        renderMore()
        billing.syncPurchases()
    }

    override fun onDestroy() {
        billing.end()
        super.onDestroy()
    }

    /** Keeps the saved premium status in step with the Play account. */
    private fun setupBilling() {
        billing = BillingManager(this, object : BillingManager.Listener {
            override fun onPurchasesSynced(isPremium: Boolean, isPending: Boolean) = renderMore()
        })
    }

    private fun setupTopActions() {
        findViewById<View>(R.id.btnPremium).setOnClickListener { open(PremiumActivity::class.java) }
        findViewById<View>(R.id.btnSettings).setOnClickListener { open(SettingsActivity::class.java) }
        findViewById<View>(R.id.btnNetworkInfo).setOnClickListener { open(NetworkInfoActivity::class.java) }
        findViewById<View>(R.id.btnWifiSettings).setOnClickListener {
            openExternal(Intent(Settings.ACTION_WIFI_SETTINGS))
        }
    }

    private fun setupTools() {
        findViewById<RecyclerView>(R.id.rvTools).apply {
            layoutManager = GridLayoutManager(
                this@MainActivity, resources.getInteger(R.integer.dashboard_columns)
            )
            adapter = ToolCardAdapter { open(screenFor(it)) }
        }
        findViewById<RecyclerView>(R.id.rvMore).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = moreAdapter
        }
    }

    private fun renderMore() {
        val premiumSummary =
            if (BillingManager.isPremium(this)) R.string.more_premium_active else R.string.more_premium
        moreAdapter.submit(
            listOf(
                row(R.drawable.ic_history, R.string.title_history, R.string.more_history, HistoryActivity::class.java),
                row(R.drawable.ic_crown, R.string.title_premium, premiumSummary, PremiumActivity::class.java),
                row(R.drawable.ic_settings, R.string.title_settings, R.string.more_settings, SettingsActivity::class.java),
                row(R.drawable.ic_info, R.string.title_about, R.string.more_about, AboutActivity::class.java)
            )
        )
    }

    private fun row(icon: Int, title: Int, subtitle: Int, screen: Class<out Activity>) =
        MenuRow(icon, getString(title), getString(subtitle)) { open(screen) }

    private fun renderConnection(state: ConnectionState?) {
        val (icon, title, message) = when (state) {
            null -> Triple(R.drawable.ic_pending, R.string.conn_checking, R.string.conn_checking_message)
            ConnectionState.WIFI -> Triple(R.drawable.ic_wifi, R.string.conn_wifi, R.string.conn_wifi_message)
            ConnectionState.CELLULAR -> Triple(R.drawable.ic_cell, R.string.conn_cellular, R.string.conn_cellular_message)
            ConnectionState.OTHER -> Triple(R.drawable.ic_port, R.string.conn_other, R.string.conn_other_message)
            ConnectionState.OFFLINE -> Triple(R.drawable.ic_wifi_off, R.string.conn_offline, R.string.conn_offline_message)
        }
        findViewById<ImageView>(R.id.imgConnection).setImageResource(icon)
        findViewById<TextView>(R.id.txtConnection).setText(title)
        findViewById<TextView>(R.id.txtConnectionMessage).setText(message)
    }

    private fun screenFor(tool: ToolType): Class<out Activity> = when (tool) {
        ToolType.WIFI_ANALYZER -> WifiAnalyzerActivity::class.java
        ToolType.SPEED_TEST -> SpeedTestActivity::class.java
        ToolType.SIGNAL_METER -> SignalMeterActivity::class.java
        ToolType.HEATMAP -> HeatmapActivity::class.java
        ToolType.DEAD_ZONE -> DeadZoneActivity::class.java
        ToolType.BUFFERBLOAT -> BufferbloatActivity::class.java
        ToolType.WIFI_QR -> WifiQrActivity::class.java
        ToolType.NETWORK_TOOLS -> NetworkToolsActivity::class.java
    }

    private fun open(screen: Class<out Activity>) = startActivity(Intent(this, screen))
}
