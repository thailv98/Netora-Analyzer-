package com.yourstudio.netoraanalyzer.data

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Inet6Address
import java.net.InetAddress

enum class DnsType(val code: Int) { A(1), NS(2), CNAME(5), PTR(12), MX(15), TXT(16), AAAA(28) }

data class DnsRecord(val name: String, val type: DnsType, val ttlSeconds: Long, val value: String)

/** Reads and writes DNS packets (RFC 1035), for record types Android has no lookup for. */
class DnsMessage(val id: Int, val responseCode: Int, val isTruncated: Boolean, val answers: List<DnsRecord>) {

    companion object {
        const val NO_ERROR = 0
        const val NAME_NOT_FOUND = 3

        private const val INTERNET = 1
        private const val MAX_JUMPS = 32

        /** Fails with an [IllegalArgumentException] if [name] is not a valid host name. */
        fun query(name: String, type: DnsType, id: Int, recursive: Boolean = true): ByteArray {
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).apply {
                writeShort(id)
                writeShort(if (recursive) 0x0100 else 0)
                writeShort(1)
                repeat(3) { writeShort(0) }
                name.trimEnd('.').split('.').forEach { label ->
                    val encoded = label.toByteArray()
                    require(encoded.size in 1..63) { "Invalid label" }
                    writeByte(encoded.size)
                    write(encoded)
                }
                writeByte(0)
                writeShort(type.code)
                writeShort(INTERNET)
            }
            require(bytes.size() <= 12 + 255 + 4) { "Name too long" }
            return bytes.toByteArray()
        }

        /** Fails with an [IOException] on malformed packets; they come from the network. */
        fun parse(packet: ByteArray): DnsMessage = try {
            Reader(packet).message()
        } catch (e: IndexOutOfBoundsException) {
            throw IOException("Malformed DNS packet", e)
        }

        /** Name that holds the host name of an address, such as 1.2.0.192.in-addr.arpa. */
        fun reverseName(address: InetAddress): String =
            if (address is Inet6Address) reversedNibbles(address) + ".ip6.arpa"
            else reversedOctets(address) + ".in-addr.arpa"

        fun reversedOctets(address: InetAddress) =
            address.address.reversed().joinToString(".") { (it.toInt() and 0xFF).toString() }

        fun reversedNibbles(address: InetAddress) = address.address.reversed().joinToString(".") {
            val value = it.toInt() and 0xFF
            "${(value and 0xF).toString(16)}.${(value shr 4).toString(16)}"
        }
    }

    private class Reader(private val data: ByteArray) {
        private var position = 0

        private fun u8() = data[position++].toInt() and 0xFF
        private fun u16() = (u8() shl 8) or u8()
        private fun u32() = (u16().toLong() shl 16) or u16().toLong()

        fun message(): DnsMessage {
            val id = u16()
            val flags = u16()
            val questions = u16()
            val answerCount = u16()
            position += 4 // Authority and additional counts.
            repeat(questions) {
                name()
                position += 4
            }
            val answers = List(answerCount) { record() }.filterNotNull()
            return DnsMessage(id, flags and 0xF, flags and 0x0200 != 0, answers)
        }

        private fun record(): DnsRecord? {
            val name = name()
            val typeCode = u16()
            position += 2 // Class.
            val ttl = u32()
            val length = u16()
            val end = position + length
            if (end > data.size) throw IndexOutOfBoundsException()
            val type = DnsType.entries.firstOrNull { it.code == typeCode }
            val value = when (type) {
                DnsType.A, DnsType.AAAA -> {
                    if (length != if (type == DnsType.A) 4 else 16) throw IOException("Bad address record")
                    InetAddress.getByAddress(data.copyOfRange(position, end)).hostAddress
                }
                DnsType.NS, DnsType.CNAME, DnsType.PTR -> name()
                DnsType.MX -> {
                    val priority = u16()
                    "${name()} (priority $priority)"
                }
                DnsType.TXT -> buildString {
                    while (position < end) {
                        val size = u8()
                        append(String(data, position, size, Charsets.UTF_8))
                        position += size
                    }
                }
                null -> null
            }
            position = end
            return if (type != null && value != null) DnsRecord(name, type, ttl, value) else null
        }

        /** Names may end in a pointer to an earlier position; hostile ones could loop. */
        private fun name(): String {
            val labels = mutableListOf<String>()
            var resumeAt = -1
            var jumps = 0
            while (true) {
                val size = u8()
                when {
                    size == 0 -> break
                    size and 0xC0 == 0xC0 -> {
                        val target = ((size and 0x3F) shl 8) or u8()
                        if (resumeAt < 0) resumeAt = position
                        if (++jumps > MAX_JUMPS) throw IOException("DNS name loops")
                        position = target
                    }
                    else -> {
                        labels += String(data, position, size, Charsets.UTF_8)
                        position += size
                    }
                }
            }
            if (resumeAt >= 0) position = resumeAt
            return labels.joinToString(".")
        }
    }
}
