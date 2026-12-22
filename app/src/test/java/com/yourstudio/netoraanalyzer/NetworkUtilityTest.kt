package com.yourstudio.netoraanalyzer

import com.yourstudio.netoraanalyzer.data.DnsMessage
import com.yourstudio.netoraanalyzer.data.DnsType
import com.yourstudio.netoraanalyzer.data.HostInput
import com.yourstudio.netoraanalyzer.data.IpProvider
import com.yourstudio.netoraanalyzer.data.LanScanner
import com.yourstudio.netoraanalyzer.data.Traceroute
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.InetAddress

class NetworkUtilityTest {

    private fun String.hex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun address(text: String): InetAddress = HostInput.toAddress(text)!!

    /** Both packets were made with Python's dnslib. */
    private val packet = ("123485800001000700000000076578616d706c6503636f6d00000f0001c00c000f00010000012c00" +
                "09000a046d61696cc00c03777777c00c000500010000003c00070465646765c00cc0420001000100" +
                "0000140004c0000207c042001c000100000014001020010db8000000000000000000000007c00c00" +
                "10000100000e10000d07763d7370663120042d616c6cc00c00060001000000050021036e7331c00c" +
                "04726f6f74c00c0000000100000002000000030000000400000005c00c00020001000000050002c0" +
                "9a").hex()
    private val query = "123401000001000000000000076578616d706c6503636f6d00000f0001".hex()

    @Test
    fun writesQueries() {
        assertArrayEquals(query, DnsMessage.query("example.com", DnsType.MX, 0x1234))
    }

    @Test
    fun readsEveryRecordTypeAndSkipsUnknownOnes() {
        val message = DnsMessage.parse(packet)
        assertEquals(0x1234, message.id)
        assertEquals(DnsMessage.NO_ERROR, message.responseCode)
        assertFalse(message.isTruncated)
        assertEquals(
            listOf(
                DnsType.MX to "mail.example.com (priority 10)",
                DnsType.CNAME to "edge.example.com",
                DnsType.A to "192.0.2.7",
                DnsType.AAAA to "2001:db8:0:0:0:0:0:7",
                DnsType.TXT to "v=spf1 -all",
                DnsType.NS to "ns1.example.com"
            ),
            message.answers.map { it.type to it.value }
        )
        assertEquals("www.example.com", message.answers[1].name)
        assertEquals(300L, message.answers[0].ttlSeconds)
    }

    @Test
    fun malformedPacketsFailCleanly() {
        for (length in 0 until packet.size) {
            try {
                DnsMessage.parse(packet.copyOf(length))
                fail("Accepted $length bytes")
            } catch (_: IOException) {
            }
        }
        // A name that points at itself.
        val loop = query.copyOf().also {
            it[12] = 0xC0.toByte()
            it[13] = 12
        }
        try {
            DnsMessage.parse(loop)
            fail("Accepted a loop")
        } catch (_: IOException) {
        }
    }

    @Test
    fun reverseNames() {
        assertEquals("1.2.0.192.in-addr.arpa", DnsMessage.reverseName(address("192.0.2.1")))
        assertEquals(
            "1.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.8.b.d.0.1.0.0.2.ip6.arpa",
            DnsMessage.reverseName(address("2001:db8::1"))
        )
    }

    @Test
    fun cleansUpHostInput() {
        assertEquals("example.com", HostInput.parse(" https://Example.com:8443/path?q=1 "))
        assertEquals("xn--mnchen-3ya.de", HostInput.parse("münchen.de"))
        assertEquals("_dmarc.example.com", HostInput.parse("_dmarc.example.com."))
        assertEquals("2001:db8::1", HostInput.parse("[2001:db8::1]:443"))
        assertEquals("192.0.2.1", HostInput.parse("192.0.2.1"))
        listOf("", "  ", "999.1.1.1", "1.2.3", "bad host", "-n", "a..b", "exa\$(id).com").forEach {
            assertNull(it, HostInput.parse(it))
        }
    }

    @Test
    fun tellsPublicFromPrivateAddresses() {
        listOf("1.1.1.1", "2606:4700::1111", "172.32.0.1").forEach { assertTrue(it, HostInput.isPublic(address(it))) }
        listOf("10.0.0.1", "172.16.0.1", "192.168.1.1", "100.64.0.1", "169.254.1.1", "127.0.0.1", "0.0.0.0", "fe80::1", "fd00::1", "::1")
            .forEach { assertFalse(it, HostInput.isPublic(address(it))) }
    }

    @Test
    fun readsProviderRecords() {
        assertEquals("4.3.2.1.origin.asn.cymru.com", IpProvider.originQuery(address("1.2.3.4")))
        val provider = IpProvider.parseOrigin("13335 | 1.1.1.0/24 | AU | apnic | 2011-08-11")!!
        assertEquals(IpProvider("13335", "1.1.1.0/24", "AU"), provider)
        assertEquals("CLOUDFLARENET", IpProvider.parseName("13335 | US | arin | 2010-07-14 | CLOUDFLARENET, US"))
        assertNull(IpProvider.parseOrigin("unexpected"))
    }

    @Test
    fun listsTheAddressesAroundThisDevice() {
        val home = LanScanner.neighbors(address("192.168.1.24"), 24)
        assertEquals(253, home.size)
        assertEquals("192.168.1.1", home.first().hostAddress)
        assertEquals("192.168.1.254", home.last().hostAddress)
        assertFalse(address("192.168.1.24") in home)
        // Too large to scan whole.
        assertEquals("10.20.30.1", LanScanner.neighbors(address("10.20.30.40"), 8).first().hostAddress)
        assertEquals(1, LanScanner.neighbors(address("10.0.0.0"), 31).size)
        assertEquals(0, LanScanner.neighbors(address("10.0.0.0"), 32).size)
    }

    @Test
    fun readsPingReplies() {
        val old = "PING 1.1.1.1 (1.1.1.1) 56(84) bytes of data.\nFrom 10.0.0.1: icmp_seq=1 Time to live exceeded"
        assertEquals("10.0.0.1", Traceroute.expiredAt(old))
        assertEquals("10.0.0.1", Traceroute.expiredAt("From 10.0.0.1 icmp_seq=1 Time to live exceeded"))
        assertEquals("fe80::1", Traceroute.expiredAt("From fe80::1%wlan0: icmp_seq=1 Time exceeded: Hop limit"))
        assertEquals("2001:db8::1", Traceroute.expiredAt("From 2001:db8::1 icmp_seq=1 Time exceeded: Hop limit"))
        assertNull(Traceroute.expiredAt("From 10.0.0.1 icmp_seq=1 Destination Host Unreachable"))
        assertEquals(listOf(12.3), Traceroute.replyTimes("64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=12.3 ms"))
        assertTrue(Traceroute.replyTimes(old).isEmpty())
    }
}
