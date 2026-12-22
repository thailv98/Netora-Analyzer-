package com.yourstudio.netoraanalyzer.data

import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.Network
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.random.Random

/** Asks the active network's DNS servers for any record type. */
interface DnsClient {
    /** Fails with an [IOException] when no server answers. */
    suspend fun lookup(name: String, type: DnsType): DnsMessage
}

class AndroidDnsClient(private val manager: ConnectivityManager) : DnsClient {

    override suspend fun lookup(name: String, type: DnsType): DnsMessage {
        val network = manager.activeNetwork ?: throw IOException("No active network")
        // The system resolver also honors Private DNS, but can only be asked from Android 10 on.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return askSystem(network, name, type)
        val servers = manager.getLinkProperties(network)?.dnsServers.orEmpty()
        return DirectDns(network::bindSocket, network::bindSocket).lookup(servers, name, type)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun askSystem(network: Network, name: String, type: DnsType): DnsMessage =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            DnsResolver.getInstance().rawQuery(
                network,
                DnsMessage.query(name, type, Random.nextInt(0x10000)),
                DnsResolver.FLAG_EMPTY,
                Executor { it.run() },
                signal,
                object : DnsResolver.Callback<ByteArray> {
                    override fun onAnswer(answer: ByteArray, rcode: Int) {
                        val message = runCatching { DnsMessage.parse(answer) }
                        if (!continuation.isActive) return
                        message.fold(continuation::resume, continuation::resumeWithException)
                    }

                    override fun onError(error: DnsResolver.DnsException) {
                        if (continuation.isActive) continuation.resumeWithException(IOException(error))
                    }
                }
            )
        }
}

/** Plain DNS over UDP, with TCP for answers that do not fit. */
class DirectDns(
    private val bindUdp: (DatagramSocket) -> Unit = {},
    private val bindTcp: (Socket) -> Unit = {},
    private val port: Int = 53
) {
    suspend fun lookup(servers: List<InetAddress>, name: String, type: DnsType): DnsMessage {
        var failure = IOException("No DNS server")
        repeat(2) {
            for (server in servers) {
                try {
                    val answer = ask(server, name, type)
                    return if (answer.isTruncated) askTcp(server, name, type) else answer
                } catch (e: IOException) {
                    failure = e
                }
            }
        }
        throw failure
    }

    suspend fun ask(
        server: InetAddress, name: String, type: DnsType, recursive: Boolean = true, timeoutMs: Int = 2_000
    ): DnsMessage = runInterruptible(Dispatchers.IO) {
        val id = Random.nextInt(0x10000)
        val query = DnsMessage.query(name, type, id, recursive)
        DatagramSocket().use { socket ->
            bindUdp(socket)
            // Connected, so that packets from anyone else are dropped.
            socket.connect(InetSocketAddress(server, port))
            socket.soTimeout = timeoutMs
            socket.send(DatagramPacket(query, query.size))
            val packet = DatagramPacket(ByteArray(4096), 4096)
            var answer: DnsMessage
            do {
                socket.receive(packet)
                answer = DnsMessage.parse(packet.data.copyOf(packet.length))
            } while (answer.id != id)
            answer
        }
    }

    private suspend fun askTcp(server: InetAddress, name: String, type: DnsType): DnsMessage =
        runInterruptible(Dispatchers.IO) {
            val query = DnsMessage.query(name, type, Random.nextInt(0x10000))
            Socket().use { socket ->
                bindTcp(socket)
                socket.soTimeout = 4_000
                socket.connect(InetSocketAddress(server, port), 4_000)
                DataOutputStream(socket.getOutputStream()).apply {
                    // One write, so that length and query share a segment.
                    write(byteArrayOf((query.size shr 8).toByte(), query.size.toByte()) + query)
                    flush()
                }
                val input = DataInputStream(socket.getInputStream())
                DnsMessage.parse(ByteArray(input.readUnsignedShort()).also(input::readFully))
            }
        }
}
