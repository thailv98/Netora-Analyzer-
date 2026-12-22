package com.yourstudio.netoraanalyzer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** Finds out whether TCP ports accept connections. Nothing is sent over them. */
class PortProbe(private val newSocket: () -> Socket) {

    enum class State { OPEN, CLOSED, SILENT }

    fun check(address: InetAddress, ports: List<Int>): Flow<Pair<Int, State>> = channelFlow {
        ports.forEach { port -> launch { send(port to runInterruptible { connect(address, port, TIMEOUT_MS) }) } }
    }.flowOn(Dispatchers.IO)

    fun connect(address: InetAddress, port: Int, timeoutMs: Int): State = try {
        newSocket().use { it.connect(InetSocketAddress(address, port), timeoutMs) }
        State.OPEN
    } catch (e: ConnectException) {
        if (e.message.orEmpty().contains("refused", ignoreCase = true)) State.CLOSED else State.SILENT
    } catch (_: IOException) {
        State.SILENT
    }

    private companion object {
        const val TIMEOUT_MS = 2_000
    }
}
