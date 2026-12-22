package com.yourstudio.netoraanalyzer.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.yourstudio.netoraanalyzer.R

enum class Utility(
    @StringRes val title: Int,
    @StringRes val description: Int,
    @DrawableRes val icon: Int,
    val tool: ToolType = ToolType.NETWORK_TOOLS
) {
    DNS_LOOKUP(R.string.net_dns, R.string.net_dns_details, R.drawable.ic_dns),
    IP_INFO(R.string.net_ip, R.string.net_ip_details, R.drawable.ic_public),
    TRACEROUTE(R.string.net_trace, R.string.net_trace_details, R.drawable.ic_route),
    DEVICE_SCAN(R.string.net_devices, R.string.net_devices_details, R.drawable.ic_devices),
    PING(R.string.net_ping, R.string.net_ping_details, R.drawable.ic_ping),
    PORT_CHECK(R.string.net_ports, R.string.net_ports_details, R.drawable.ic_port),
    WIFI_QR(R.string.tool_wifi_qr, R.string.tool_wifi_qr_desc, R.drawable.ic_qr, ToolType.WIFI_QR)
}

/** A finding with its label; a null value means there was no answer. */
typealias UtilityRow = Pair<String, String?>

data class UtilityResult(
    val utility: Utility,
    /** What was looked up, traced or scanned. */
    val target: String,
    val rows: List<UtilityRow>
)
