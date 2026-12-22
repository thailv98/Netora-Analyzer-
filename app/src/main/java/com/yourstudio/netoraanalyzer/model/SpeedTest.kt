package com.yourstudio.netoraanalyzer.model

import java.io.IOException

data class SpeedTestResult(
    val downloadMbps: Double,
    val uploadMbps: Double,
    val pingMs: Double,
    val jitterMs: Double,
    /** Percent, or null when the network does not answer ICMP. */
    val packetLoss: Double?,
    val connection: ConnectionState
)

enum class SpeedTestPhase { LATENCY, DOWNLOAD, UPLOAD, DONE }

/** Snapshot of a running test. Values stay null until they have been measured. */
data class SpeedTestProgress(
    val phase: SpeedTestPhase = SpeedTestPhase.LATENCY,
    /** Of the current phase, 0 to 1. */
    val fraction: Float = 0f,
    val currentMbps: Double? = null,
    val pingMs: Double? = null,
    val jitterMs: Double? = null,
    val packetLoss: Double? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null
)

/** The test server refused more traffic from this address for now. */
class ServerBusyException : IOException("Speed test server is rate limiting")
