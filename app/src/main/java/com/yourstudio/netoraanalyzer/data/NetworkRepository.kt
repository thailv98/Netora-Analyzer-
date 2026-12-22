package com.yourstudio.netoraanalyzer.data

import android.content.Context
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import com.yourstudio.netoraanalyzer.model.ConnectionState
import com.yourstudio.netoraanalyzer.model.DeviceStatus
import com.yourstudio.netoraanalyzer.model.NetworkDetails
import java.net.Inet4Address

interface NetworkRepository {
    /** The active network and every change to it; null while offline. */
    val details: Flow<NetworkDetails?>

    /** The active connection, followed by every change to it. */
    val connection: Flow<ConnectionState>

    val status: Flow<DeviceStatus>
}

class AndroidNetworkRepository(context: Context) : NetworkRepository {

    private val appContext = context.applicationContext
    private val manager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager =
        appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    override val details: Flow<NetworkDetails?> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var capabilities: NetworkCapabilities? = null
            private var link: LinkProperties? = null

            override fun onAvailable(network: Network) {
                capabilities = null
                link = null
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                capabilities = caps
                publish()
            }

            override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
                link = properties
                publish()
            }

            override fun onLost(network: Network) {
                trySend(null)
            }

            private fun publish() {
                capabilities?.let { trySend(describe(it, link)) }
            }
        }
        // The callback stays silent while offline, so report the starting state explicitly.
        val active = manager.activeNetwork
        trySend(
            manager.getNetworkCapabilities(active)?.let { describe(it, manager.getLinkProperties(active)) }
        )
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.conflate().distinctUntilChanged().flowOn(Dispatchers.IO)

    override val connection: Flow<ConnectionState> =
        details.map { it?.connection ?: ConnectionState.OFFLINE }.distinctUntilChanged()

    private val isWifiConnected: Flow<Boolean> = callbackFlow {
        val networks = mutableSetOf<Network>()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                networks += network
                trySend(true)
            }

            override fun onLost(network: Network) {
                networks -= network
                trySend(networks.isNotEmpty())
            }
        }
        trySend(manager.getNetworkCapabilities(manager.activeNetwork).isPlainWifi())
        manager.registerNetworkCallback(
            NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
            callback
        )
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }

    private val isWifiEnabled: Flow<Boolean> =
        appContext.broadcasts(WifiManager.WIFI_STATE_CHANGED_ACTION)
            .map { }.onStart { emit(Unit) }
            .map { wifiManager.isWifiEnabled }

    private val isLocationEnabled: Flow<Boolean> =
        appContext.broadcasts(LocationManager.MODE_CHANGED_ACTION, LocationManager.PROVIDERS_CHANGED_ACTION)
            .map { }.onStart { emit(Unit) }
            .map { LocationManagerCompat.isLocationEnabled(locationManager) }

    override val status: Flow<DeviceStatus> =
        combine(connection, isWifiEnabled, isWifiConnected, isLocationEnabled, ::DeviceStatus)
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    private fun NetworkCapabilities?.isPlainWifi() = this != null &&
        hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
        !hasTransport(NetworkCapabilities.TRANSPORT_VPN)

    private fun describe(caps: NetworkCapabilities, link: LinkProperties?): NetworkDetails {
        val addresses = link?.linkAddresses.orEmpty().map { it.address }
        return NetworkDetails(
            connection = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> ConnectionState.WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> ConnectionState.CELLULAR
                else -> ConnectionState.OTHER
            },
            isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
            isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            interfaceName = link?.interfaceName,
            ipv4 = addresses.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress },
            ipv6 = addresses.filterNot { it is Inet4Address }.mapNotNull { it.hostAddress?.withoutZone() },
            gateways = link?.routes.orEmpty()
                .filter { it.isDefaultRoute }
                .mapNotNull { it.gateway }
                .filterNot { it.isAnyLocalAddress }
                .mapNotNull { it.hostAddress?.withoutZone() }
                .distinct(),
            dnsServers = link?.dnsServers.orEmpty().mapNotNull { it.hostAddress?.withoutZone() },
            privateDns = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) link?.isPrivateDnsActive else null,
            mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) link?.mtu?.takeIf { it > 0 } else null
        )
    }

    /** "fe80::1%wlan0" to "fe80::1". */
    private fun String.withoutZone() = substringBefore('%')
}
