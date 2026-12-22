package com.yourstudio.netoraanalyzer.model

import kotlin.math.max

/** Phase is LATENCY for the idle baseline, then the direction that was under load. */
data class LatencySample(val phase: SpeedTestPhase, val ms: Double)

data class BufferbloatProgress(
    val phase: SpeedTestPhase = SpeedTestPhase.LATENCY,
    /** Of the current phase, 0 to 1. */
    val fraction: Float = 0f,
    val idleMs: Double? = null,
    val downloadMs: Double? = null,
    val uploadMs: Double? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val samples: List<LatencySample> = emptyList()
)

data class BufferbloatResult(
    /** Median round trips, idle and while each direction was saturated. */
    val idleMs: Double,
    val downloadMs: Double,
    val uploadMs: Double,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val samples: List<LatencySample>,
    val connection: ConnectionState
) {
    val downloadIncrease: Double get() = max(0.0, downloadMs - idleMs)
    val uploadIncrease: Double get() = max(0.0, uploadMs - idleMs)

    /** The worse direction decides: either one can ruin a call. */
    val grade: BufferbloatGrade get() = BufferbloatGrade.of(max(downloadIncrease, uploadIncrease))
}

/** Graded by how many milliseconds of delay the load adds. */
enum class BufferbloatGrade(
    /** Exclusive upper limit; null for the last grade. */
    val limitMs: Int?
) {
    A(30), B(60), C(200), D(400), F(null);

    companion object {
        fun of(increaseMs: Double): BufferbloatGrade =
            entries.first { it.limitMs == null || increaseMs < it.limitMs }
    }
}
