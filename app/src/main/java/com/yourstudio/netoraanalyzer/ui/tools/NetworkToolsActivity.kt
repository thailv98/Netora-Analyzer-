package com.yourstudio.netoraanalyzer.ui.tools

import android.content.Intent
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.model.Utility
import com.yourstudio.netoraanalyzer.ui.common.MenuRow
import com.yourstudio.netoraanalyzer.ui.common.MenuRowAdapter
import com.yourstudio.netoraanalyzer.ui.network.NetworkInfoActivity
import com.yourstudio.netoraanalyzer.ui.network.UtilityActivity

class NetworkToolsActivity :
    BaseToolActivity(ToolType.NETWORK_TOOLS, R.layout.content_network_tools) {

    private class Upcoming(
        @DrawableRes val icon: Int,
        @StringRes val title: Int,
        @StringRes val summary: Int,
        @StringRes val details: Int
    )

    private val upcoming = listOf(
        Upcoming(R.drawable.ic_ping, R.string.net_ping, R.string.net_ping_summary, R.string.net_ping_details),
        Upcoming(R.drawable.ic_port, R.string.net_ports, R.string.net_ports_summary, R.string.net_ports_details)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rv = findViewById<RecyclerView>(R.id.rvUtilities)
        rv.layoutManager = LinearLayoutManager(this)
        val networkInfo = MenuRow(
            R.drawable.ic_wifi,
            getString(R.string.title_network_info),
            getString(R.string.network_info_summary)
        ) { startActivity(Intent(this, NetworkInfoActivity::class.java)) }
        val ready = listOf(
            Utility.IP_INFO to R.string.net_ip_summary,
            Utility.DNS_LOOKUP to R.string.net_dns_summary,
            Utility.TRACEROUTE to R.string.net_trace_summary,
            Utility.DEVICE_SCAN to R.string.net_devices_summary
        ).map { (utility, summary) ->
            MenuRow(utility.icon, getString(utility.title), getString(summary)) {
                startActivity(UtilityActivity.intent(this, utility))
            }
        }
        rv.adapter = MenuRowAdapter(listOf(networkInfo) + ready + upcoming.map { tool ->
            MenuRow(
                tool.icon,
                getString(tool.title),
                getString(tool.summary),
                badge = getString(R.string.badge_soon),
                onClick = { showDetails(tool) }
            )
        })
    }

    private fun showDetails(tool: Upcoming) {
        MaterialAlertDialogBuilder(this)
            .setIcon(tool.icon)
            .setTitle(tool.title)
            .setMessage(getString(tool.details) + "\n\n" + getString(R.string.net_not_available))
            .setPositiveButton(R.string.action_close, null)
            .show()
    }
}
