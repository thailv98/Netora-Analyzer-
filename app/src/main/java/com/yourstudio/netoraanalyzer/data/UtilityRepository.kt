package com.yourstudio.netoraanalyzer.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.annotation.StringRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runInterruptible
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.model.Utility
import com.yourstudio.netoraanalyzer.model.UtilityResult
import com.yourstudio.netoraanalyzer.model.UtilityRow
import java.io.IOException
import java.net.HttpURLConnection
import java.net.IDN
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URL
import java.net.UnknownHostException
import java.util.IllformedLocaleException
import java.util.Locale

/** A run that ended for a reason worth explaining to the user. */
class UtilityException(val reason: Reason) : IOException(reason.name) {
    enum class Reason { INVALID_INPUT, NOT_FOUND, NO_LOCAL_NETWORK, NO_REPLIES }
}

class UtilityProgress(
    val result: UtilityResult,
    /** 0 to 1, or null when the amount of work is unknown. */
    val fraction: Float? = null
)

interface UtilityRepository {
    /**
     * Runs one utility while collected; the last emission is the final result. Fails with an
     * [IOException], including [UtilityException].
     *
     * @param input host name or address; blank where a utility does not need one
     */
    fun run(utility: Utility, input: String): Flow<UtilityProgress>
}

class AndroidUtilityRepository(context: Context) : UtilityRepository {

    private val appContext = context.applicationContext
    private val manager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val dns: DnsClient = AndroidDnsClient(manager)

    override fun run(utility: Utility, input: String): Flow<UtilityProgress> = when (utility) {
        Utility.DNS_LOOKUP -> lookUp(input)
        Utility.IP_INFO -> describeAddress(input)
        Utility.TRACEROUTE -> trace(input)
        Utility.DEVICE_SCAN -> findDevices()
        Utility.WIFI_QR -> throw IllegalArgumentException("Has its own screen")
    }.flowOn(Dispatchers.IO)

    // ---- DNS lookup

    private fun lookUp(input: String) = flow {
        val host = HostInput.parse(input) ?: throw UtilityException(UtilityException.Reason.INVALID_INPUT)
        val address = HostInput.toAddress(host)
        val name = address?.let(DnsMessage::reverseName) ?: host
        val types = if (address != null) listOf(DnsType.PTR) else LOOKUP_TYPES

        val start = System.nanoTime()
        val replies = coroutineScope {
            types.map { type ->
                async {
                    try {
                        Result.success(dns.lookup(name, type))
                    } catch (e: IOException) {
                        Result.failure(e)
                    }
                }
            }.awaitAll()
        }
        val elapsed = (System.nanoTime() - start) / 1_000_000
        val answers = replies.mapNotNull { it.getOrNull() }
        if (answers.isEmpty()) replies.first().getOrThrow()
        // An alias is repeated in the answer of every type.
        val records = answers.flatMap { it.answers }.distinctBy { it.type to it.value }.sortedBy { it.type }
        if (records.isEmpty()) throw UtilityException(UtilityException.Reason.NOT_FOUND)
        val rows = records.map { text(R.string.dns_record, it.type.name, it.ttlSeconds) to it.value } +
            (text(R.string.dns_time) to text(R.string.value_ms, elapsed.toString()))
        emit(UtilityProgress(UtilityResult(Utility.DNS_LOOKUP, host, rows)))
    }

    // ---- IP information

    private fun describeAddress(input: String) = flow {
        val own = input.isBlank()
        val network = requireNetwork()
        var exit: Map<String, String> = emptyMap()
        val address = if (own) {
            exit = readTrace(network)
            exit["ip"]?.let(HostInput::toAddress) ?: throw IOException("No address in response")
        } else {
            resolve(network, input)
        }
        val shown = address.hostAddress!!
        val isPublic = HostInput.isPublic(address)

        val (hostName, provider) = coroutineScope {
            val hostName = async { reverseName(address) }
            val provider = async { if (isPublic) findProvider(address) else null }
            hostName.await() to provider.await()
        }
        val rows = listOfNotNull(
            text(R.string.ip_address) to shown,
            text(R.string.ip_version) to if (address is Inet6Address) "IPv6" else "IPv4",
            text(R.string.ip_scope) to text(if (isPublic) R.string.ip_scope_public else R.string.ip_scope_private),
            text(R.string.ip_host) to hostName,
            if (isPublic) text(R.string.ip_provider) to provider?.name else null,
            provider?.let { text(R.string.ip_as) to "AS${it.number}" },
            provider?.let { text(R.string.ip_block) to it.block },
            provider?.country?.let { text(R.string.ip_registered) to countryName(it) },
            exit["loc"]?.let { text(R.string.ip_location) to countryName(it) }
        )
        emit(UtilityProgress(UtilityResult(Utility.IP_INFO, shown, rows)))
    }

    /** Cloudflare's plain-text echo of how it sees this connection, such as "ip=192.0.2.1". */
    private suspend fun readTrace(network: Network): Map<String, String> = runInterruptible {
        val connection = network.openConnection(URL(TRACE_URL)) as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.useCaches = false
        try {
            if (connection.responseCode != 200) throw IOException("Unexpected response ${connection.responseCode}")
            connection.inputStream.bufferedReader().readLines()
                .associate { it.substringBefore('=') to it.substringAfter('=') }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun reverseName(address: InetAddress): String? = try {
        dns.lookup(DnsMessage.reverseName(address), DnsType.PTR).answers
            .firstOrNull { it.type == DnsType.PTR }?.value
    } catch (_: IOException) {
        null
    }

    private suspend fun findProvider(address: InetAddress): IpProvider? = try {
        val origin = dns.lookup(IpProvider.originQuery(address), DnsType.TXT).answers
            .firstOrNull { it.type == DnsType.TXT }?.value
        origin?.let(IpProvider::parseOrigin)?.let { found ->
            val name = dns.lookup(IpProvider.nameQuery(found.number), DnsType.TXT).answers
                .firstOrNull { it.type == DnsType.TXT }?.value
            found.copy(name = name?.let(IpProvider::parseName))
        }
    } catch (_: IOException) {
        null
    }

    private fun countryName(code: String): String = try {
        Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.getDefault()).ifEmpty { code }
    } catch (_: IllformedLocaleException) {
        code
    }

    // ---- Traceroute

    private fun trace(input: String) = flow {
        val network = requireNetwork()
        val target = resolve(network, input)
        val label = HostInput.parse(input)!!
        val rows = mutableListOf<UtilityRow>()
        var hasReply = false
        fun progress(fraction: Float? = null) =
            UtilityProgress(UtilityResult(Utility.TRACEROUTE, label, rows.toList()), fraction)
        emit(progress())
        Traceroute(PingCommand(), PingCommand("/system/bin/ping6")).trace(target).collect { hop ->
            val address = hop.address
            hasReply = hasReply || address != null
            rows += text(if (hop.isDestination) R.string.trace_destination else R.string.trace_hop, hop.number) to
                address?.let {
                    val time = hop.ms?.let { ms -> text(R.string.value_ms, String.format(Locale.getDefault(), "%.1f", ms)) }
                    "$it\n${time ?: text(R.string.trace_no_time)}"
                }
            emit(progress())
        }
        if (!hasReply) throw UtilityException(UtilityException.Reason.NO_REPLIES)
        // Unanswered hops at the end only say that the trail went cold.
        while (rows.last().second == null) rows.removeAt(rows.lastIndex)
        emit(progress(1f))
    }

    // ---- Device scan

    private fun findDevices() = flow {
        val network = localNetwork() ?: throw UtilityException(UtilityException.Reason.NO_LOCAL_NETWORK)
        val link = manager.getLinkProperties(network)
        val own = link?.linkAddresses.orEmpty().firstOrNull { it.address is Inet4Address }
            ?: throw UtilityException(UtilityException.Reason.NO_LOCAL_NETWORK)
        val gateways = link?.routes.orEmpty().filter { it.isDefaultRoute }.mapNotNull { it.gateway }
        val dnsServers = link?.dnsServers.orEmpty().filterIsInstance<Inet4Address>()
        val prefix = LanScanner.scannedPrefix(own.prefixLength)
        val neighbors = LanScanner.neighbors(own.address, own.prefixLength)
        val target = "${neighbors.firstOrNull()?.hostAddress ?: own.address.hostAddress} – " +
            "${neighbors.lastOrNull()?.hostAddress ?: own.address.hostAddress} (/$prefix)"

        val names = LocalNames(DirectDns({ network.bindSocket(it) }), DirectDns({ network.bindSocket(it) }, port = 5353), dnsServers)
        val scanner = LanScanner(
            networkInterface = link?.interfaceName?.let(NetworkInterface::getByName),
            newSocket = { network.socketFactory.createSocket() },
            nameOf = names::find
        )
        val devices = mutableListOf(LanScanner.Device(own.address, text(R.string.lan_this_device, Build.MODEL)))
        fun progress(fraction: Float) = UtilityProgress(
            UtilityResult(
                Utility.DEVICE_SCAN, target,
                devices.sortedBy { HostInput.sortKey(it.address) }.map {
                    val name = it.name ?: text(R.string.lan_no_name)
                    it.address.hostAddress!! to if (it.address in gateways) text(R.string.lan_router, name) else name
                }
            ),
            fraction
        )
        emit(progress(0f))
        scanner.scan(neighbors).collect { update ->
            update.found?.let(devices::add)
            emit(progress(update.fraction))
        }
        emit(progress(1f))
    }

    /** WiFi or Ethernet, even while another network or a VPN carries the traffic. */
    @Suppress("DEPRECATION") // allNetworks: a callback would be needed only to follow changes.
    private fun localNetwork(): Network? = manager.allNetworks.firstOrNull {
        val capabilities = manager.getNetworkCapabilities(it) ?: return@firstOrNull false
        !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
    }

    // ---- Shared

    private fun requireNetwork(): Network = manager.activeNetwork ?: throw IOException("No active network")

    private suspend fun resolve(network: Network, input: String): InetAddress {
        val host = HostInput.parse(input) ?: throw UtilityException(UtilityException.Reason.INVALID_INPUT)
        HostInput.toAddress(host)?.let { return it }
        val addresses = runInterruptible {
            try {
                network.getAllByName(host)
            } catch (_: UnknownHostException) {
                throw UtilityException(UtilityException.Reason.NOT_FOUND)
            }
        }
        return addresses.firstOrNull { it is Inet4Address } ?: addresses.first()
    }

    private fun text(@StringRes id: Int, vararg arguments: Any) = appContext.getString(id, *arguments)

    private companion object {
        const val TRACE_URL = "https://speed.cloudflare.com/cdn-cgi/trace"
        const val TIMEOUT_MS = 6_000
        val LOOKUP_TYPES = listOf(DnsType.A, DnsType.AAAA, DnsType.CNAME, DnsType.MX, DnsType.NS, DnsType.TXT)
    }
}

/** Names of devices on the local network: asked from the device itself, then from the router. */
class LocalNames(
    private val dns: DirectDns,
    private val multicastDns: DirectDns,
    private val servers: List<InetAddress>
) {
    suspend fun find(address: InetAddress): String? {
        val name = DnsMessage.reverseName(address)
        return ask(multicastDns, address, name, recursive = false)
            ?: servers.firstNotNullOfOrNull { ask(dns, it, name, recursive = true) }
    }

    private suspend fun ask(client: DirectDns, server: InetAddress, name: String, recursive: Boolean): String? = try {
        client.ask(server, name, DnsType.PTR, recursive, timeoutMs = 700).answers
            .firstOrNull { it.type == DnsType.PTR }?.value
            ?.removeSuffix(".local")?.ifBlank { null }
    } catch (_: IOException) {
        null
    }
}

/** Owner of a public address, as published over DNS by Team Cymru. */
data class IpProvider(val number: String, val block: String, val country: String?, val name: String? = null) {
    companion object {
        fun originQuery(address: InetAddress) =
            if (address is Inet6Address) "${DnsMessage.reversedNibbles(address)}.origin6.asn.cymru.com"
            else "${DnsMessage.reversedOctets(address)}.origin.asn.cymru.com"

        fun nameQuery(number: String) = "AS$number.asn.cymru.com"

        /** "13335 | 1.1.1.0/24 | AU | apnic | 2011-08-11"; several owners are separated by spaces. */
        fun parseOrigin(record: String): IpProvider? {
            val fields = record.split('|').map { it.trim() }
            val number = fields[0].substringBefore(' ')
            if (fields.size < 2 || number.toLongOrNull() == null) return null
            return IpProvider(number, fields[1], fields.getOrNull(2)?.ifEmpty { null })
        }

        /** "13335 | US | arin | 2010-07-14 | CLOUDFLARENET, US" */
        fun parseName(record: String): String? =
            record.split('|').getOrNull(4)?.trim()?.substringBeforeLast(',')?.ifEmpty { null }
    }
}

/** Turns what people paste into a host name or address. */
object HostInput {
    private val LABEL = Regex("[A-Za-z0-9_]([A-Za-z0-9_-]{0,61}[A-Za-z0-9_])?")
    private val IPV4 = Regex("""(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})""")

    /** "https://Example.com/path" to "example.com", or null if nothing usable is left. */
    fun parse(input: String): String? {
        var host = input.trim().substringAfter("://").substringBefore('/').substringBefore('?').substringAfter('@')
        if (host.startsWith('[')) host = host.substring(1).substringBefore(']')
        else if (host.count { it == ':' } == 1) host = host.substringBefore(':')
        host = host.trimEnd('.')
        if (toAddress(host) != null) return host
        // Digits and dots only: a mistyped address, not a name.
        if (host.all { it.isDigit() || it == '.' }) return null
        val ascii = try {
            IDN.toASCII(host).lowercase(Locale.ROOT)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return ascii.takeIf { it.length in 1..253 && it.split('.').all(LABEL::matches) }
    }

    /** Never touches the network, unlike InetAddress.getByName with a host name. */
    fun toAddress(text: String): InetAddress? {
        val octets = IPV4.matchEntire(text)?.groupValues?.drop(1)?.map { it.toInt() }
        if (octets != null) {
            return if (octets.all { it <= 255 }) InetAddress.getByAddress(ByteArray(4) { octets[it].toByte() }) else null
        }
        if (text.count { it == ':' } < 2 || !text.all { it in "0123456789abcdefABCDEF:." }) return null
        return try {
            InetAddress.getByName(text)
        } catch (_: UnknownHostException) {
            null
        }
    }

    fun isPublic(address: InetAddress): Boolean {
        val bytes = address.address.map { it.toInt() and 0xFF }
        val isReserved = if (address is Inet6Address) {
            bytes[0] and 0xFE == 0xFC // Unique local.
        } else {
            (bytes[0] == 100 && bytes[1] in 64..127) || bytes[0] == 0 || bytes[0] >= 240 // Carrier NAT and reserved.
        }
        return !isReserved && !address.isSiteLocalAddress && !address.isLinkLocalAddress &&
            !address.isLoopbackAddress && !address.isAnyLocalAddress && !address.isMulticastAddress
    }

    fun sortKey(address: InetAddress): Long =
        address.address.fold(0L) { sum, byte -> (sum shl 8) or (byte.toLong() and 0xFF) }
}
