package com.yourstudio.netoraanalyzer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

/**
 * Finds devices by contacting every address of the local IPv4 network. Hardware addresses are
 * not available: Android 10 closed the system's neighbor table to apps.
 */
class LanScanner(
    private val networkInterface: NetworkInterface?,
    private val newSocket: () -> Socket,
    /** Names an address, or returns null. */
    private val nameOf: suspend (InetAddress) -> String?
) {
    data class Device(val address: InetAddress, val name: String?)

    class Progress(val fraction: Float, val found: Device?)

    fun scan(addresses: List<InetAddress>): Flow<Progress> = channelFlow {
        val slots = Semaphore(PARALLEL)
        val done = AtomicInteger()
        addresses.forEach { address ->
            launch {
                val device = slots.withPermit {
                    if (isPresent(address)) Device(address, nameOf(address)) else null
                }
                send(Progress(done.incrementAndGet() / addresses.size.toFloat(), device))
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun isPresent(address: InetAddress): Boolean {
        val answersPing = runInterruptible(Dispatchers.IO) {
            try {
                address.isReachable(networkInterface, 0, PING_TIMEOUT_MS)
            } catch (_: IOException) {
                false
            }
        }
        return answersPing || PORTS.any { port -> runInterruptible(Dispatchers.IO) { answersTcp(address, port) } }
    }

    /** Refusing a connection takes a device just as much as accepting it does. */
    private fun answersTcp(address: InetAddress, port: Int): Boolean = try {
        newSocket().use { it.connect(InetSocketAddress(address, port), TCP_TIMEOUT_MS) }
        true
    } catch (e: ConnectException) {
        e.message.orEmpty().contains("refused", ignoreCase = true)
    } catch (_: IOException) {
        false
    }

    companion object {
        private const val PARALLEL = 48
        private const val PING_TIMEOUT_MS = 800
        private const val TCP_TIMEOUT_MS = 400

        /** Web, Windows file sharing and iPhone sync: likely open or refused where ping is filtered. */
        private val PORTS = listOf(80, 445, 62078)

        /** Larger networks would take minutes, so only the part around this device is scanned. */
        private const val LARGEST_PREFIX = 23
        private const val FALLBACK_PREFIX = 24

        fun scannedPrefix(prefix: Int) = if (prefix < LARGEST_PREFIX) FALLBACK_PREFIX else prefix

        /** Usable addresses of the network that [own] belongs to, without [own] itself. */
        fun neighbors(own: InetAddress, prefix: Int): List<InetAddress> {
            val value = own.address.fold(0) { sum, byte -> (sum shl 8) or (byte.toInt() and 0xFF) }
            val size = 1 shl (32 - scannedPrefix(prefix))
            val base = value and -size
            val hosts = if (size > 2) base + 1..base + size - 2 else base until base + size
            return hosts.filter { it != value }.map(::toAddress)
        }

        fun toAddress(value: Int): InetAddress =
            InetAddress.getByAddress(ByteArray(4) { (value ushr (24 - 8 * it)).toByte() })
    }
}
