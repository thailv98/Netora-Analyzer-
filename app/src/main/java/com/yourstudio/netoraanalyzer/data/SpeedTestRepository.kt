package com.yourstudio.netoraanalyzer.data

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import com.yourstudio.netoraanalyzer.model.BufferbloatProgress
import com.yourstudio.netoraanalyzer.model.SpeedTestProgress
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

interface SpeedTestRepository {
    /** Whether the active network bills or limits its data. */
    fun isMetered(): Boolean

    /** Runs one test while collected; fails with an [IOException]. */
    fun run(): Flow<SpeedTestProgress>

    /** Like [run], but times round trips while the connection is saturated. */
    fun runBufferbloat(): Flow<BufferbloatProgress>
}

/** Tests against Cloudflare's public speed test servers, which answer from a nearby location. */
class CloudflareSpeedTestRepository(context: Context) : SpeedTestRepository {

    private val manager = context.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    override fun isMetered() = manager.isActiveNetworkMetered

    override fun run(): Flow<SpeedTestProgress> = withEngine { it.run() }

    override fun runBufferbloat(): Flow<BufferbloatProgress> = withEngine { it.runBufferbloat() }

    private fun <T> withEngine(start: (SpeedTestEngine) -> Flow<T>): Flow<T> = flow {
        // Pinned to one network: losing WiFi must end the test, not move it to mobile data.
        val network = manager.activeNetwork ?: throw IOException("No active network")
        val metered = isMetered()
        val engine = SpeedTestEngine(
            baseUrl = "https://$HOST",
            maxDownloadBytes = if (metered) METERED_DOWNLOAD else UNMETERED_DOWNLOAD,
            maxUploadBytes = if (metered) METERED_UPLOAD else UNMETERED_UPLOAD,
            measurePacketLoss = ::measurePacketLoss,
            open = { network.openConnection(URL(it)) as HttpURLConnection }
        )
        emitAll(start(engine))
    }

    private suspend fun measurePacketLoss(): Double? =
        PingCommand().run(PING_TIMEOUT_MS, "-q", "-n", "-c", "20", "-i", "0.2", "-W", "1", HOST)
            ?.let(SpeedMath::packetLoss)

    private companion object {
        const val HOST = "speed.cloudflare.com"
        const val PING_TIMEOUT_MS = 8_000L

        const val MB = 1_000_000L
        const val UNMETERED_DOWNLOAD = 200 * MB
        const val UNMETERED_UPLOAD = 100 * MB
        const val METERED_DOWNLOAD = 70 * MB
        const val METERED_UPLOAD = 30 * MB
    }
}
