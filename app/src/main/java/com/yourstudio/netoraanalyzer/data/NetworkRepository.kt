package com.yourstudio.netoraanalyzer.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import com.yourstudio.netoraanalyzer.model.ConnectionState

interface NetworkRepository {
    /** The active connection, followed by every change to it. */
    val connection: Flow<ConnectionState>
}

class AndroidNetworkRepository(context: Context) : NetworkRepository {

    private val manager = context.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    override val connection: Flow<ConnectionState> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                trySend(caps.toConnectionState())
            }

            override fun onLost(network: Network) {
                trySend(ConnectionState.OFFLINE)
            }
        }
        // The callback stays silent while offline, so report the starting state explicitly.
        trySend(
            manager.getNetworkCapabilities(manager.activeNetwork)?.toConnectionState()
                ?: ConnectionState.OFFLINE
        )
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.conflate().distinctUntilChanged().flowOn(Dispatchers.IO)

    private fun NetworkCapabilities.toConnectionState() = when {
        hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> ConnectionState.WIFI
        hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> ConnectionState.CELLULAR
        else -> ConnectionState.OTHER
    }
}
