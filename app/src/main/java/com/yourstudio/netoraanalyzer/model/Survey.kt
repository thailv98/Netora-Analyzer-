package com.yourstudio.netoraanalyzer.model

import kotlin.math.roundToInt

/** One reading per second while the user walks around. */
data class SurveySample(
    /** Time spent measuring since the start; pauses are left out. */
    val offsetMs: Long,
    /** Null while WiFi was disconnected. */
    val rssi: Int?,
    /** Name of the last place the user marked. */
    val place: String? = null,
    val bssid: String? = null
)

/** A stretch of the walk where the signal stayed weak. */
data class SurveyZone(
    val startMs: Long,
    val endMs: Long,
    /** Disconnected or unusable, as opposed to only weak. */
    val isDead: Boolean,
    val place: String?,
    /** Null when there was no reading at all. */
    val lowest: Int?
)

data class PlaceSignal(val place: String, val average: Int?, val lowest: Int?, val lostConnection: Boolean)

data class SurveyAnalysis(
    val average: Int?,
    val lowest: Int?,
    val highest: Int?,
    val zones: List<SurveyZone>,
    val places: List<PlaceSignal>
) {
    val deadZones: Int get() = zones.count { it.isDead }
    val weakZones: Int get() = zones.count { !it.isDead }
}

data class SurveySummary(
    val networkName: String?,
    val durationMs: Long,
    val average: Int?,
    val weakZones: Int,
    val deadZones: Int,
    /** The app was closed before the survey was stopped. */
    val isInterrupted: Boolean
)

object SurveyMath {
    const val INTERVAL_MS = 1_000L

    /** Below this, connections usually become slow or unreliable. */
    const val WEAK_DBM = -70

    /** Below this, connections are usually unusable. */
    const val DEAD_DBM = -80

    /** Shorter dips are normal fluctuation. */
    const val MIN_ZONE_SAMPLES = 3

    fun analyze(samples: List<SurveySample>): SurveyAnalysis {
        val readings = samples.mapNotNull { it.rssi }
        return SurveyAnalysis(
            average = readings.averageOrNull(),
            lowest = readings.minOrNull(),
            highest = readings.maxOrNull(),
            zones = findZones(samples),
            places = samples.filter { it.place != null }.groupBy { it.place!! }.map { (place, group) ->
                val values = group.mapNotNull { it.rssi }
                PlaceSignal(place, values.averageOrNull(), values.minOrNull(), group.any { it.rssi == null })
            }
        )
    }

    private fun findZones(samples: List<SurveySample>): List<SurveyZone> {
        // A median over three readings keeps one outlier from starting or splitting a zone.
        val smooth = samples.indices.map { i ->
            (i - 1..i + 1).map { samples[it.coerceIn(samples.indices)].rssi ?: Int.MIN_VALUE }.sorted()[1]
        }
        val zones = mutableListOf<SurveyZone>()
        var start = 0
        while (start < samples.size) {
            if (smooth[start] >= WEAK_DBM) {
                start++
                continue
            }
            var end = start
            while (end < samples.size && smooth[end] < WEAK_DBM) end++
            if (end - start >= MIN_ZONE_SAMPLES) zones += splitByPlace(samples, smooth, start, end)
            start = end
        }
        return zones
    }

    private fun splitByPlace(samples: List<SurveySample>, smooth: List<Int>, start: Int, end: Int): List<SurveyZone> {
        val zones = mutableListOf<SurveyZone>()
        var from = start
        while (from < end) {
            var to = from
            while (to < end && samples[to].place == samples[from].place) to++
            val dead = (from until to).count { smooth[it] < DEAD_DBM }
            zones += SurveyZone(
                startMs = samples[from].offsetMs,
                endMs = samples[to - 1].offsetMs + INTERVAL_MS,
                isDead = dead >= MIN_ZONE_SAMPLES || dead == to - from,
                place = samples[from].place,
                lowest = samples.subList(from, to).mapNotNull { it.rssi }.minOrNull()
            )
            from = to
        }
        return zones
    }

    private fun List<Int>.averageOrNull(): Int? = if (isEmpty()) null else average().roundToInt()
}
