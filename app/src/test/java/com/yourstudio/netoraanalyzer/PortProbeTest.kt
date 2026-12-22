package com.yourstudio.netoraanalyzer

import com.yourstudio.netoraanalyzer.data.PortProbe
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

class PortProbeTest {

    @Test
    fun tellsOpenFromClosed() = runBlocking {
        val closed = ServerSocket(0).use { it.localPort }
        ServerSocket(0).use { server ->
            val states = PortProbe { Socket() }
                .check(InetAddress.getLoopbackAddress(), listOf(server.localPort, closed)).toList().toMap()
            assertEquals(
                mapOf(server.localPort to PortProbe.State.OPEN, closed to PortProbe.State.CLOSED), states
            )
        }
    }

    @Test
    fun unreachableHostIsNotCalledClosed() {
        val probe = PortProbe { throw IOException("Network is unreachable") }
        assertEquals(PortProbe.State.SILENT, probe.connect(InetAddress.getLoopbackAddress(), 80, 100))
    }
}
