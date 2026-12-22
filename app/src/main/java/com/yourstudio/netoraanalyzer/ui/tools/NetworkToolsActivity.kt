package com.yourstudio.netoraanalyzer.ui.tools

import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.model.ToolType
import com.yourstudio.netoraanalyzer.ui.common.MenuRow
import com.yourstudio.netoraanalyzer.ui.common.MenuRowAdapter

class NetworkToolsActivity :
    BaseToolActivity(ToolType.NETWORK_TOOLS, R.layout.content_network_tools) {

    private class Utility(
        @DrawableRes val icon: Int,
        @StringRes val title: Int,
        @StringRes val summary: Int,
        @StringRes val details: Int
    )

    private val utilities = listOf(
        Utility(R.drawable.ic_ping, R.string.net_ping, R.string.net_ping_summary, R.string.net_ping_details),
        Utility(R.drawable.ic_dns, R.string.net_dns, R.string.net_dns_summary, R.string.net_dns_details),
        Utility(R.drawable.ic_route, R.string.net_trace, R.string.net_trace_summary, R.string.net_trace_details),
        Utility(R.drawable.ic_devices, R.string.net_devices, R.string.net_devices_summary, R.string.net_devices_details),
        Utility(R.drawable.ic_port, R.string.net_ports, R.string.net_ports_summary, R.string.net_ports_details),
        Utility(R.drawable.ic_public, R.string.net_ip, R.string.net_ip_summary, R.string.net_ip_details)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rv = findViewById<RecyclerView>(R.id.rvUtilities)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = MenuRowAdapter(utilities.map { utility ->
            MenuRow(
                utility.icon,
                getString(utility.title),
                getString(utility.summary),
                badge = getString(R.string.badge_soon),
                onClick = { showDetails(utility) }
            )
        })
    }

    private fun showDetails(utility: Utility) {
        MaterialAlertDialogBuilder(this)
            .setIcon(utility.icon)
            .setTitle(utility.title)
            .setMessage(getString(utility.details) + "\n\n" + getString(R.string.net_not_available))
            .setPositiveButton(R.string.action_close, null)
            .show()
    }
}
