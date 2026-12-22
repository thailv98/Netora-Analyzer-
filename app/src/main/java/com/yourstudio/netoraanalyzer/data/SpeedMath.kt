package com.yourstudio.netoraanalyzer.data

import kotlin.math.abs

/** Pure calculations behind the speed test. */
object SpeedMath {

    /** Bytes transferred since the start of a phase, at a moment within it. */
    data class Sample(val timeMs: Long, val bytes: Long)

    /** A round trip that began [startMs] into a phase. */
    data class Probe(val startMs: Long, val ms: Double)

    /** Queues need a moment to fill up after a transfer starts. */
    private const val QUEUE_FILL_MS = 1_000L
    private const val MIN_PROBES = 3

    private const val WARM_UP_MS = 1_500L
    private const val WARM_UP_SHARE = 0.3
    private const val LIVE_WINDOW_MS = 1_500L

    /** Speed over the most recent moments, for the live gauge. */
    fun liveMbps(samples: List<Sample>): Double {
        val last = samples.lastOrNull() ?: return 0.0
        val first = samples.lastOrNull { last.timeMs - it.timeMs >= LIVE_WINDOW_MS } ?: Sample(0, 0)
        return mbps(first, last)
    }

    /**
     * Sustained speed without the TCP ramp-up. Both ends of the window sit on a moment when
     * data arrived, so idle time and partly confirmed uploads do not skew it.
     */
    fun sustainedMbps(samples: List<Sample>): Double? {
        val arrivals = samples.filterIndexed { i, s -> s.bytes > (samples.getOrNull(i - 1)?.bytes ?: 0) }
        val last = arrivals.lastOrNull() ?: return null
        val warmUp = minOf(WARM_UP_MS, (last.timeMs * WARM_UP_SHARE).toLong())
        val first = arrivals.first { it.timeMs >= warmUp }
        val sustained = if (first.timeMs < last.timeMs) mbps(first, last) else mbps(Sample(0, 0), last)
        return sustained.takeIf { it > 0 }
    }

    private fun mbps(from: Sample, to: Sample): Double {
        val ms = to.timeMs - from.timeMs
        return if (ms <= 0) 0.0 else (to.bytes - from.bytes) * 8.0 / ms / 1_000
    }

    /** Median round trip once the load has built up, or over everything if the phase was too short. */
    fun loadedLatency(probes: List<Probe>): Double? {
        val settled = probes.filter { it.startMs >= QUEUE_FILL_MS }.takeIf { it.size >= MIN_PROBES } ?: probes
        return if (settled.size < MIN_PROBES) null else median(settled.map { it.ms })
    }

    fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    /** Mean difference between consecutive round trips. */
    fun jitter(values: List<Double>): Double =
        values.zipWithNext { a, b -> abs(a - b) }.ifEmpty { listOf(0.0) }.average()

    class PingStats(
        val lossPercent: Double,
        val average: Double?,
        val lowest: Double?,
        val highest: Double?,
        /** Null with fewer than two replies. */
        val jitter: Double?
    )

    /** @param times round trips in order, null for each lost one */
    fun pingStats(times: List<Double?>): PingStats {
        val replies = times.filterNotNull()
        return PingStats(
            lossPercent = if (times.isEmpty()) 0.0 else (times.size - replies.size) * 100.0 / times.size,
            average = if (replies.isEmpty()) null else replies.average(),
            lowest = replies.minOrNull(),
            highest = replies.maxOrNull(),
            jitter = if (replies.size < 2) null else jitter(replies)
        )
    }

    /**
     * Time the server itself spent on a request, which is not part of the round trip. It names
     * two consecutive stages: "cfSpeedEdge;dur=4, cfSpeedWorker;dur=21". 0 if absent.
     */
    fun serverTimeMs(serverTiming: List<String>): Double =
        Regex("cfSpeed(?:Edge|Worker);dur=([0-9.]+)").findAll(serverTiming.joinToString())
            .sumOf { it.groupValues[1].toDoubleOrNull() ?: 0.0 }

    /** Loss percentage from ping's summary; null when there is none or nothing came back. */
    fun packetLoss(pingOutput: String): Double? =
        Regex("([0-9.]+)% packet loss").find(pingOutput)?.groupValues?.get(1)?.toDoubleOrNull()
            // Total loss while web traffic works means ICMP is blocked, not that packets vanish.
            ?.takeIf { it < 100 }
}
