package com.yourstudio.netoraanalyzer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import com.yourstudio.netoraanalyzer.data.SpeedTestEngine
import com.yourstudio.netoraanalyzer.model.BufferbloatGrade
import com.yourstudio.netoraanalyzer.model.ServerBusyException
import com.yourstudio.netoraanalyzer.model.SpeedTestPhase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Runs the engine against a local server with a known speed. */
class SpeedTestEngineTest {

    private var server: ThrottledServer? = null

    @After
    fun tearDown() {
        server?.close()
    }

    private fun engine(maxBytes: Long = 1_000_000_000, phaseMs: Long = 3_000) = SpeedTestEngine(
        baseUrl = "http://127.0.0.1:${server!!.port}",
        maxDownloadBytes = maxBytes,
        maxUploadBytes = maxBytes,
        phaseMs = phaseMs,
        measurePacketLoss = { 0.0 },
        open = { URL(it).openConnection(Proxy.NO_PROXY) as HttpURLConnection }
    )

    @Test
    fun reportsTheSpeedTheServerAllows() = runBlocking {
        server = ThrottledServer(downloadMbps = 40.0, uploadMbps = 16.0)
        val updates = engine().run().toList()
        val result = updates.last()

        assertEquals(SpeedTestPhase.DONE, result.phase)
        assertEquals(40.0, result.downloadMbps!!, 6.0)
        assertEquals(16.0, result.uploadMbps!!, 3.2)
        assertTrue("ping ${result.pingMs}", result.pingMs!! < 50)
        assertEquals(0.0, result.packetLoss!!, 0.0)
        assertEquals(SpeedTestPhase.entries, updates.map { it.phase }.distinct())
        assertTrue(updates.count { it.phase == SpeedTestPhase.DOWNLOAD } > 10)
    }

    @Test
    fun bufferbloatReportsTheDelayAddedByEachDirection() = runBlocking {
        server = ThrottledServer(downloadMbps = 40.0, uploadMbps = 40.0, downloadLagMs = 90, uploadLagMs = 250)
        val result = engine().runBufferbloat().toList().last()

        assertEquals(SpeedTestPhase.DONE, result.phase)
        assertTrue("idle ${result.idleMs}", result.idleMs!! < 30)
        assertEquals(90.0, result.downloadMs!! - result.idleMs!!, 25.0)
        assertEquals(250.0, result.uploadMs!! - result.idleMs!!, 40.0)
        assertEquals(40.0, result.downloadMbps!!, 6.0)
        SpeedTestPhase.entries.minus(SpeedTestPhase.DONE).forEach { phase ->
            assertTrue("$phase", result.samples.count { it.phase == phase } > 5)
        }
    }

    @Test
    fun bufferbloatFailsWhenTheServerIsLost() = runBlocking {
        server = ThrottledServer(downloadMbps = 40.0, uploadMbps = 40.0)
        try {
            engine(phaseMs = 6_000).runBufferbloat().collect {
                if (it.phase == SpeedTestPhase.DOWNLOAD && it.fraction > 0.15f) server!!.close()
            }
            fail("Expected a failure")
        } catch (_: IOException) {
        }
    }

    @Test
    fun gradesFollowTheAddedDelay() {
        val grades = listOf(0.0, 29.9, 30.0, 59.9, 60.0, 199.9, 200.0, 399.9, 400.0, 5_000.0).map(BufferbloatGrade::of)
        assertEquals("AABBCCDDFF", grades.joinToString("") { it.name })
    }

    @Test
    fun stopsAtTheDataLimit() = runBlocking {
        server = ThrottledServer(downloadMbps = 400.0, uploadMbps = 400.0)
        val start = System.nanoTime()
        engine(maxBytes = 5_000_000, phaseMs = 20_000).run().toList()
        assertTrue((System.nanoTime() - start) / 1e9 < 10)
    }

    @Test
    fun rateLimitingIsReportedAsBusy() = runBlocking {
        server = ThrottledServer(status = 429)
        try {
            engine().run().toList()
            fail("Expected a failure")
        } catch (_: ServerBusyException) {
        }
    }

    @Test
    fun losingTheServerMidTestFailsInsteadOfReportingASlowResult() = runBlocking {
        server = ThrottledServer(downloadMbps = 40.0, uploadMbps = 40.0)
        try {
            engine(phaseMs = 6_000).run().collect {
                if (it.phase == SpeedTestPhase.DOWNLOAD && it.fraction > 0.15f) server!!.close()
            }
            fail("Expected a failure")
        } catch (_: IOException) {
        }
    }

    @Test
    fun cancellingClosesEveryConnection() = runBlocking {
        server = ThrottledServer(downloadMbps = 40.0, uploadMbps = 40.0)
        val test = launch(Dispatchers.Default) {
            engine(phaseMs = 60_000).run().collect {}
        }
        withTimeout(10_000) { while (server!!.streaming.get() < 4) delay(20) }
        withTimeout(2_000) {
            test.cancel()
            test.join()
            while (server!!.streaming.get() > 0) delay(20)
        }
    }

    /** Minimal HTTP/1.1 server; the speeds are shared across the engine's four connections. */
    private class ThrottledServer(
        private val downloadMbps: Double = 100.0,
        private val uploadMbps: Double = 100.0,
        private val status: Int = 200,
        /** Extra delay of small requests while that direction is busy, like a full router queue. */
        private val downloadLagMs: Long = 0,
        private val uploadLagMs: Long = 0
    ) {
        private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
            .apply { receiveBufferSize = 32 * 1024 }
        private val clients = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
        val port: Int = socket.localPort
        val streaming = AtomicInteger()
        private val uploading = AtomicInteger()

        init {
            thread(isDaemon = true) {
                try {
                    while (true) {
                        val client = socket.accept()
                        clients += client
                        thread(isDaemon = true) {
                            try {
                                client.use(::serve)
                            } catch (_: IOException) {
                            }
                        }
                    }
                } catch (_: IOException) {
                }
            }
        }

        fun close() {
            socket.close()
            clients.forEach { it.close() }
        }

        private fun serve(client: Socket) {
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()
            while (true) {
                val request = input.readLine() ?: return
                var length = 0
                while (true) {
                    val header = input.readLine() ?: return
                    if (header.isEmpty()) break
                    if (header.startsWith("Content-Length:", ignoreCase = true)) length = header.substringAfter(':').trim().toInt()
                }
                if (request.startsWith("POST")) {
                    val buffer = ByteArray(CHUNK)
                    uploading.incrementAndGet()
                    paced(length, uploadMbps) { count ->
                        var read = 0
                        while (read < count) {
                            val n = input.read(buffer, 0, count - read)
                            if (n < 0) throw IOException()
                            read += n
                        }
                    }
                    uploading.decrementAndGet()
                    respond(output, 0)
                } else {
                    val size = request.substringAfter("bytes=").substringBefore(' ').toInt()
                    if (size == 0) {
                        Thread.sleep(if (streaming.get() > 0) downloadLagMs else if (uploading.get() > 0) uploadLagMs else 0)
                    }
                    respond(output, size)
                    if (size > 0 && status == 200) {
                        streaming.incrementAndGet()
                        try {
                            val buffer = ByteArray(CHUNK)
                            paced(size, downloadMbps) { output.write(buffer, 0, it) }
                        } finally {
                            streaming.decrementAndGet()
                        }
                    }
                }
            }
        }

        private fun respond(output: OutputStream, size: Int) {
            output.write("HTTP/1.1 $status X\r\nContent-Length: ${if (status == 200) size else 0}\r\n\r\n".toByteArray())
            output.flush()
        }

        private fun paced(total: Int, mbps: Double, transfer: (Int) -> Unit) {
            val bytesPerNano = mbps / 4 / 8 / 1_000
            val start = System.nanoTime()
            var done = 0
            while (done < total) {
                val count = minOf(CHUNK, total - done)
                transfer(count)
                done += count
                val ahead = (done / bytesPerNano).toLong() - (System.nanoTime() - start)
                if (ahead > 1_000_000) Thread.sleep(ahead / 1_000_000)
            }
        }

        private fun InputStream.readLine(): String? {
            val line = StringBuilder()
            while (true) {
                val c = read()
                if (c < 0) return null
                if (c == '\n'.code) return line.toString().trimEnd('\r')
                line.append(c.toChar())
            }
        }

        private companion object {
            const val CHUNK = 16 * 1024
        }
    }
}
