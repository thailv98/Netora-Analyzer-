package com.yourstudio.netoraanalyzer.ui.tools

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.model.SignalQuality
import com.yourstudio.netoraanalyzer.model.WifiNetwork
import com.yourstudio.netoraanalyzer.ui.common.color

/** A network with the number of others sharing part of its channel. */
data class WifiNetworkRow(val network: WifiNetwork, val overlaps: Int)

class WifiNetworkAdapter : ListAdapter<WifiNetworkRow, WifiNetworkAdapter.VH>(Diff) {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val name: TextView = v.findViewById(R.id.txtNetworkName)
        val connected: View = v.findViewById(R.id.txtNetworkConnected)
        val rssi: TextView = v.findViewById(R.id.txtNetworkRssi)
        val signal: LinearProgressIndicator = v.findViewById(R.id.barNetworkSignal)
        val radio: TextView = v.findViewById(R.id.txtNetworkRadio)
        val address: TextView = v.findViewById(R.id.txtNetworkAddress)
        val overlaps: TextView = v.findViewById(R.id.txtNetworkOverlaps)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(
        LayoutInflater.from(parent.context).inflate(R.layout.item_wifi_network, parent, false)
    )

    override fun onBindViewHolder(h: VH, pos: Int) {
        val (network, overlaps) = getItem(pos)
        val context = h.itemView.context
        val color = ContextCompat.getColor(context, SignalQuality.of(network.rssi).color)
        h.name.text = network.ssid ?: context.getString(R.string.wifi_hidden)
        h.connected.isVisible = network.isConnected
        h.rssi.text = context.getString(R.string.value_dbm, network.rssi)
        h.rssi.setTextColor(color)
        h.signal.progress = network.rssi + 100 // -100 dBm is the floor of a usable reading.
        h.signal.setIndicatorColor(color)
        h.radio.text = context.getString(
            R.string.wifi_radio, network.channel, network.frequency, network.width, network.security.label
        )
        h.address.text = network.bssid
        h.overlaps.text = if (overlaps == 0) {
            context.getString(R.string.wifi_no_overlap)
        } else {
            context.resources.getQuantityString(R.plurals.wifi_overlap, overlaps, overlaps)
        }
    }

    private object Diff : DiffUtil.ItemCallback<WifiNetworkRow>() {
        override fun areItemsTheSame(a: WifiNetworkRow, b: WifiNetworkRow) =
            a.network.bssid == b.network.bssid

        override fun areContentsTheSame(a: WifiNetworkRow, b: WifiNetworkRow) = a == b
    }
}
