package com.yourstudio.netoraanalyzer.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Finds the routers on the way to a host by sending pings that expire after 1, 2, 3… hops.
 * Each router that answers is then pinged directly, because the first reply carries no timing.
 */
class Traceroute(private val ping: PingCommand, private val ping6: PingCommand) {

    data class Hop(
        val number: Int,
        /** Null when the router did not identify itself. */
        val address: String?,
        val ms: Double?,
        val isDestination: Boolean
    )

    /** Emits hops in order and completes at the destination or once the trail goes cold. */
    fun trace(target: InetAddress): Flow<Hop> = flow {
        val host = target.hostAddress!!.substringBefore('%')
        val command = if (target is Inet6Address) ping6 else ping
        var silent = 0
        for (first in 1..MAX_HOPS step BATCH) {
            val hops = coroutineScope {
                (first until first + BATCH).map { ttl -> async { probe(command, host, ttl) } }.awaitAll()
            }
            for (hop in hops) {
                emit(hop)
                if (hop.isDestination) return@flow
                silent = if (hop.address == null) silent + 1 else 0
                if (silent == MAX_SILENT) return@flow
            }
        }
    }

    private suspend fun probe(command: PingCommand, host: String, ttl: Int): Hop {
        repeat(ATTEMPTS) {
            val output = command.run(REPLY_TIMEOUT_MS, "-n", "-c", "1", "-W", "2", "-t", "$ttl", host).orEmpty()
            val time = replyTimes(output).firstOrNull()
            if (time != null) return Hop(ttl, host, time, isDestination = true)
            val router = expiredAt(output) ?: return@repeat
            val direct = command.run(TIMING_TIMEOUT_MS, "-n", "-c", "3", "-i", "0.2", "-W", "1", router).orEmpty()
            return Hop(ttl, router, replyTimes(direct).ifEmpty { null }?.let(SpeedMath::median), isDestination = false)
        }
        return Hop(ttl, null, null, isDestination = false)
    }

    companion object {
        const val MAX_HOPS = 30
        private const val BATCH = 5
        private const val ATTEMPTS = 2
        private const val MAX_SILENT = 8
        private const val REPLY_TIMEOUT_MS = 4_000L
        private const val TIMING_TIMEOUT_MS = 4_000L

        private val EXPIRED = Regex("""From (\S+?):? .*(?:Time to live exceeded|Time exceeded)""")
        private val REPLY = Regex("""bytes from .*time[=<]([0-9.]+)""")

        /** Address of the router that dropped an expired ping. */
        fun expiredAt(output: String): String? =
            EXPIRED.find(output)?.groupValues?.get(1)?.substringBefore('%')

        fun replyTimes(output: String): List<Double> =
            REPLY.findAll(output).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
    }
}
