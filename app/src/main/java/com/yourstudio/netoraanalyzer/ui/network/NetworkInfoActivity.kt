package com.yourstudio.netoraanalyzer.ui.network

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.base.BaseActivity
import com.yourstudio.netoraanalyzer.data.Repositories
import com.yourstudio.netoraanalyzer.model.NetworkDetails
import com.yourstudio.netoraanalyzer.ui.common.StatePanel
import com.yourstudio.netoraanalyzer.ui.common.label
import com.yourstudio.netoraanalyzer.ui.common.observe
import com.yourstudio.netoraanalyzer.ui.widget.DetailListView

class NetworkInfoActivity : BaseActivity() {

    private val viewModel: NetworkInfoViewModel by viewModels {
        viewModelFactory {
            initializer {
                NetworkInfoViewModel(
                    Repositories.network(applicationContext),
                    Repositories.wifi(applicationContext)
                )
            }
        }
    }

    private lateinit var statePanel: StatePanel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_network_info)
        setupToolbar(R.string.title_network_info)
        statePanel = StatePanel(findViewById(R.id.statePanel))
        observe(viewModel.state, ::render)
    }

    private fun render(state: NetworkInfoUiState?) {
        findViewById<View>(R.id.cardWifi).isVisible = state != null
        findViewById<View>(R.id.groupNetwork).isVisible = state?.details != null
        when {
            state == null -> return statePanel.showLoading()
            state.details == null -> statePanel.show(
                R.drawable.ic_cloud_off,
                getString(R.string.state_offline_title),
                getString(R.string.net_offline_message),
                R.string.action_wifi_settings
            ) { openExternal(Intent(Settings.ACTION_WIFI_SETTINGS)) }
            else -> statePanel.hide()
        }

        val status = state.status
        val wifiRows = mutableListOf<Pair<String, String?>>(
            getString(R.string.net_wifi_status) to getString(
                when {
                    !status.isWifiEnabled -> R.string.net_wifi_off
                    status.isWifiConnected -> R.string.net_wifi_connected
                    else -> R.string.net_wifi_not_connected
                }
            )
        )
        state.link?.let { link ->
            link.ssid?.let { wifiRows += getString(R.string.link_name) to it }
            wifiRows += getString(R.string.link_signal) to getString(R.string.value_dbm, link.rssi)
            link.linkSpeedMbps?.let {
                wifiRows += getString(R.string.link_speed) to getString(R.string.value_mbps, it.toString())
            }
            link.band?.let { wifiRows += getString(R.string.link_band) to getString(it.label) }
        }
        findViewById<DetailListView>(R.id.listWifi).submit(wifiRows)
        state.details?.let(::renderDetails)
    }

    private fun renderDetails(details: NetworkDetails) {
        findViewById<DetailListView>(R.id.listConnection).submit(
            listOf(
                getString(R.string.net_type) to getString(details.connection.label),
                getString(R.string.net_internet) to
                    getString(if (details.isValidated) R.string.net_internet_ok else R.string.net_internet_missing),
                getString(R.string.net_metered) to yesNo(details.isMetered),
                getString(R.string.net_vpn) to yesNo(details.isVpn)
            )
        )
        findViewById<DetailListView>(R.id.listAddresses).submit(
            listOfNotNull(
                row(R.string.net_ipv4, details.ipv4),
                row(R.string.net_ipv6, details.ipv6),
                row(R.string.net_gateway, details.gateways),
                row(R.string.net_dns_servers, details.dnsServers),
                details.privateDns?.let { getString(R.string.net_private_dns) to yesNo(it) },
                getString(R.string.net_interface) to details.interfaceName,
                details.mtu?.let { getString(R.string.net_mtu) to it.toString() }
            )
        )
    }

    private fun row(@StringRes label: Int, values: List<String>): Pair<String, String?> =
        getString(label) to values.joinToString("\n").ifEmpty { null }

    private fun yesNo(value: Boolean) = getString(if (value) R.string.yes else R.string.no)
}
