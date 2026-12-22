package com.yourstudio.netoraanalyzer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** Apps may not send raw ICMP, but Android ships a ping command that can. */
class PingCommand(private val binary: String = "/system/bin/ping") {

    /** Output of the finished command, or null if it is missing or takes too long. */
    suspend fun run(timeoutMs: Long, vararg arguments: String): String? = withContext(Dispatchers.IO) {
        val process = try {
            ProcessBuilder(binary, *arguments).redirectErrorStream(true).start()
        } catch (_: IOException) {
            return@withContext null
        }
        try {
            withTimeoutOrNull(timeoutMs) {
                runInterruptible { process.waitFor() }
                process.inputStream.bufferedReader().readText()
            }
        } catch (_: IOException) {
            null
        } finally {
            process.destroy()
        }
    }
}
