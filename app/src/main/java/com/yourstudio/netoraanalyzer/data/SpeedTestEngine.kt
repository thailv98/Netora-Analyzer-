package com.yourstudio.netoraanalyzer.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.yourstudio.netoraanalyzer.model.BufferbloatProgress
import com.yourstudio.netoraanalyzer.model.LatencySample
import com.yourstudio.netoraanalyzer.model.ServerBusyException
import com.yourstudio.netoraanalyzer.model.SpeedTestPhase
import com.yourstudio.netoraanalyzer.model.SpeedTestProgress
import java.io.IOException
import java.net.HttpURLConnection
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.random.Random

/**
 * Measures latency, download and upload against a server with Cloudflare's speed test API.
 *
 * Each transfer phase ends after [phaseMs] or once its byte limit is used up, whichever is
 * first, so that fast connections do not burn through data.
 */
class SpeedTestEngine(
    private val baseUrl: String,
    private val maxDownloadBytes: Long,
    private val maxUploadBytes: Long,
    private val phaseMs: Long = 8_000,
    private val measurePacketLoss: suspend () -> Double?,
    private val open: (url: String) -> HttpURLConnection
) {
    /** Ends with [SpeedTestPhase.DONE], or fails with an [IOException]. */
    fun run(): Flow<SpeedTestProgress> = channelFlow {
        var progress = SpeedTestProgress()
        send(progress)

        coroutineScope {
            val loss = async { measurePacketLoss() }
            val roundTrips = measureLatency { fraction, soFar ->
                progress = progress.copy(
                    fraction = fraction,
                    pingMs = SpeedMath.median(soFar),
                    jitterMs = SpeedMath.jitter(soFar)
                )
                send(progress)
            }
            progress = progress.copy(
                pingMs = SpeedMath.median(roundTrips),
                jitterMs = SpeedMath.jitter(roundTrips),
                packetLoss = loss.await()
            )
        }

        progress = progress.copy(phase = SpeedTestPhase.DOWNLOAD, fraction = 0f)
        send(progress)
        val download = measureTransfer(maxDownloadBytes, ::download) { fraction, mbps ->
            send(progress.copy(fraction = fraction, currentMbps = mbps))
        }

        progress = progress.copy(phase = SpeedTestPhase.UPLOAD, downloadMbps = download)
        send(progress)
        val upload = measureTransfer(maxUploadBytes, ::upload) { fraction, mbps ->
            send(progress.copy(fraction = fraction, currentMbps = mbps))
        }

        send(progress.copy(phase = SpeedTestPhase.DONE, fraction = 1f, uploadMbps = upload))
    }.flowOn(Dispatchers.IO)

    /**
     * Measures how much the round trip grows while each direction is saturated. Ends with
     * [SpeedTestPhase.DONE], or fails with an [IOException].
     */
    fun runBufferbloat(): Flow<BufferbloatProgress> = channelFlow {
        var progress = BufferbloatProgress()
        send(progress)
        val idle = measureLatency { fraction, soFar ->
            progress = progress.copy(
                fraction = fraction,
                idleMs = SpeedMath.median(soFar),
                samples = soFar.map { LatencySample(SpeedTestPhase.LATENCY, it) }
            )
            send(progress)
        }
        progress = progress.copy(idleMs = SpeedMath.median(idle))

        for (phase in listOf(SpeedTestPhase.DOWNLOAD, SpeedTestPhase.UPLOAD)) {
            val isDownload = phase == SpeedTestPhase.DOWNLOAD
            progress = progress.copy(phase = phase, fraction = 0f)
            send(progress)
            val before = progress.samples
            val probes = ConcurrentLinkedQueue<SpeedMath.Probe>()
            fun merged() = before + probes.map { LatencySample(phase, it.ms) }
            val mbps = measureTransfer(
                if (isDownload) maxDownloadBytes else maxUploadBytes,
                if (isDownload) ::download else ::upload,
                probe = { transfer -> probe(transfer, probes) }
            ) { fraction, _ ->
                val soFar = SpeedMath.loadedLatency(probes.toList())
                send(
                    progress.copy(
                        fraction = fraction,
                        samples = merged(),
                        downloadMs = if (isDownload) soFar else progress.downloadMs,
                        uploadMs = if (isDownload) null else soFar
                    )
                )
            }
            val loaded = SpeedMath.loadedLatency(probes.toList())
                ?: throw IOException("No round trip completed under load")
            progress = progress.copy(samples = merged())
            progress = if (isDownload) {
                progress.copy(downloadMs = loaded, downloadMbps = mbps)
            } else {
                progress.copy(uploadMs = loaded, uploadMbps = mbps)
            }
            // Lets the queue drain, so that one direction does not skew the other.
            if (isDownload) delay(SETTLE_MS)
        }
        send(progress.copy(phase = SpeedTestPhase.DONE, fraction = 1f))
    }.flowOn(Dispatchers.IO)

    // ---- Latency

    /** Keeps timing small requests until the transfer ends. */
    private suspend fun probe(transfer: Transfer, probes: MutableCollection<SpeedMath.Probe>) {
        val context = currentCoroutineContext()
        val start = System.nanoTime()
        while (context.isActive) {
            val startedAt = (System.nanoTime() - start) / 1_000_000
            try {
                var elapsed = 0.0
                transfer.request("$baseUrl/__down?bytes=0") { elapsed = timed(it) }
                probes += SpeedMath.Probe(startedAt, elapsed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // As in retrying(): closed sockets surface in many ways.
                if (!context.isActive) return
                if (e is ServerBusyException) {
                    transfer.failure = e
                    return
                }
            }
            delay(PROBE_INTERVAL_MS)
        }
    }

    private suspend fun measureLatency(
        onProgress: suspend (Float, List<Double>) -> Unit
    ): List<Double> {
        roundTrip() // Pays for DNS, TCP and TLS setup; later requests reuse the connection.
        val times = mutableListOf<Double>()
        var failure: IOException? = null
        for (i in 1..LATENCY_SAMPLES) {
            currentCoroutineContext().ensureActive()
            try {
                times += roundTrip()
                onProgress(i / LATENCY_SAMPLES.toFloat(), times)
            } catch (e: ServerBusyException) {
                throw e
            } catch (e: IOException) {
                failure = e
                if (i - times.size > MAX_LATENCY_FAILURES) throw e
            }
            delay(LATENCY_INTERVAL_MS)
        }
        if (times.isEmpty()) throw failure ?: IOException("No latency samples")
        return times
    }

    private fun roundTrip(): Double = timed(open("$baseUrl/__down?bytes=0").configure())

    private fun timed(connection: HttpURLConnection): Double {
        val start = System.nanoTime()
        connection.requireOk()
        val elapsed = (System.nanoTime() - start) / 1e6
        val processing = SpeedMath.serverTimeMs(connection.headerValues("Server-Timing"))
        connection.inputStream.use { it.readBytes() }
        return if (processing < elapsed) elapsed - processing else elapsed
    }

    // ---- Download and upload

    private class Transfer {
        val bytes = AtomicLong()
        val connections: MutableSet<HttpURLConnection> = ConcurrentHashMap.newKeySet()

        @Volatile
        var failure: Exception? = null
    }

    private suspend fun measureTransfer(
        maxBytes: Long,
        worker: suspend (Transfer) -> Unit,
        probe: (suspend (Transfer) -> Unit)? = null,
        onProgress: suspend (Float, Double) -> Unit
    ): Double = coroutineScope {
        val transfer = Transfer()
        val samples = mutableListOf<SpeedMath.Sample>()
        val start = System.nanoTime()
        val workers = List(STREAMS) { launch(Dispatchers.IO) { retrying(transfer, worker) } }
        val prober = probe?.let { launch(Dispatchers.IO) { it(transfer) } }
        try {
            while (true) {
                delay(SAMPLE_INTERVAL_MS)
                val elapsed = (System.nanoTime() - start) / 1_000_000
                val bytes = transfer.bytes.get()
                samples += SpeedMath.Sample(elapsed, bytes)
                val fraction = max(elapsed / phaseMs.toFloat(), bytes / maxBytes.toFloat())
                onProgress(fraction.coerceAtMost(1f), SpeedMath.liveMbps(samples))
                if (fraction >= 1f) break
                if (workers.all { it.isCompleted }) throw transfer.failure ?: IOException("Transfer ended early")
            }
        } finally {
            // Blocking reads and writes only stop when their socket closes.
            withContext(NonCancellable) {
                workers.forEach { it.cancel() }
                prober?.cancel()
                transfer.connections.forEach { runCatching { it.disconnect() } }
            }
        }
        // A connection that died part-way must not pass as a slow result.
        val end = samples.last()
        val lastArrival = samples.first { it.bytes == end.bytes }
        if (transfer.failure != null && end.timeMs - lastArrival.timeMs > STALL_MS) {
            throw transfer.failure ?: IOException("Connection stalled")
        }
        SpeedMath.sustainedMbps(samples) ?: throw transfer.failure ?: IOException("No data transferred")
    }

    private suspend fun retrying(
        transfer: Transfer,
        worker: suspend (Transfer) -> Unit
    ) {
        val context = currentCoroutineContext()
        var failures = 0
        while (context.isActive && failures < MAX_FAILURES) {
            val before = transfer.bytes.get()
            try {
                worker(transfer)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // Closing a socket mid-request surfaces as more than IOException.
                if (!context.isActive) return
                transfer.failure = e
                if (e is ServerBusyException) return
                failures = if (transfer.bytes.get() > before) 1 else failures + 1
                delay(RETRY_DELAY_MS)
            }
        }
    }

    private suspend fun download(transfer: Transfer) {
        val context = currentCoroutineContext()
        val buffer = ByteArray(BUFFER_SIZE)
        while (context.isActive) {
            transfer.request("$baseUrl/__down?bytes=$DOWNLOAD_REQUEST_BYTES") { connection ->
                connection.setRequestProperty("Accept-Encoding", "identity")
                connection.requireOk()
                connection.inputStream.use { input ->
                    while (context.isActive) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        transfer.bytes.addAndGet(read.toLong())
                    }
                }
            }
        }
    }

    /**
     * Counts a request only once the server has answered it: bytes accepted by the local
     * socket buffer have not necessarily been sent. Requests grow until each takes about
     * [UPLOAD_TARGET_MS], which keeps both the overhead and the reporting gaps small.
     */
    private suspend fun upload(transfer: Transfer) {
        val context = currentCoroutineContext()
        val buffer = Random.nextBytes(BUFFER_SIZE)
        var size = MIN_UPLOAD_BYTES
        while (context.isActive) {
            val start = System.nanoTime()
            transfer.request("$baseUrl/__up") { connection ->
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(size)
                connection.setRequestProperty("Content-Type", "application/octet-stream")
                connection.outputStream.use { output ->
                    var left = size
                    while (left > 0 && context.isActive) {
                        val count = minOf(left, buffer.size)
                        output.write(buffer, 0, count)
                        left -= count
                    }
                    if (left > 0) throw CancellationException()
                }
                connection.requireOk()
                connection.inputStream.use { it.readBytes() }
                transfer.bytes.addAndGet(size.toLong())
            }
            val elapsed = max(1, (System.nanoTime() - start) / 1_000_000)
            size = (size * UPLOAD_TARGET_MS / elapsed)
                .coerceAtMost(size * 4L)
                .coerceIn(MIN_UPLOAD_BYTES.toLong(), MAX_UPLOAD_BYTES.toLong()).toInt()
        }
    }

    /** Tracks the connection so that ending the phase can close it from outside. */
    private suspend fun Transfer.request(url: String, block: (HttpURLConnection) -> Unit) {
        val connection = open(url).configure()
        connections += connection
        try {
            // Checked after registering: a cancel before this point is seen here, a later
            // one finds the connection in the set.
            currentCoroutineContext().ensureActive()
            block(connection)
        } catch (e: Exception) {
            runCatching { connection.disconnect() }
            throw e
        } finally {
            connections -= connection
        }
    }

    private fun HttpURLConnection.configure() = apply {
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        useCaches = false
        instanceFollowRedirects = false
    }

    /** Every value of a header that may be sent more than once, in any letter case. */
    private fun HttpURLConnection.headerValues(name: String): List<String> =
        headerFields.filterKeys { name.equals(it, ignoreCase = true) }.values.flatten()

    private fun HttpURLConnection.requireOk() {
        when (val code = responseCode) {
            200 -> Unit
            429, 503 -> throw ServerBusyException()
            else -> throw IOException("Unexpected response $code")
        }
    }

    private companion object {
        const val STREAMS = 4
        const val TIMEOUT_MS = 5_000
        const val SAMPLE_INTERVAL_MS = 100L
        const val STALL_MS = 2_000L
        const val MAX_FAILURES = 3
        const val RETRY_DELAY_MS = 300L

        const val PROBE_INTERVAL_MS = 100L
        const val SETTLE_MS = 1_000L

        const val LATENCY_SAMPLES = 15
        const val LATENCY_INTERVAL_MS = 150L
        const val MAX_LATENCY_FAILURES = 3

        const val BUFFER_SIZE = 32 * 1024
        const val DOWNLOAD_REQUEST_BYTES = 25_000_000
        const val MIN_UPLOAD_BYTES = 64 * 1024
        const val MAX_UPLOAD_BYTES = 8 * 1024 * 1024
        const val UPLOAD_TARGET_MS = 500L
    }
}
