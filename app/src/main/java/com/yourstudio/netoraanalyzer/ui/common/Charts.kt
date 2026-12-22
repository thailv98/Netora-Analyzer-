package com.yourstudio.netoraanalyzer.ui.common

import android.content.Context
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.yourstudio.netoraanalyzer.R
import com.yourstudio.netoraanalyzer.model.LatencySample
import com.yourstudio.netoraanalyzer.model.SpeedTestPhase
import com.yourstudio.netoraanalyzer.model.SurveySample
import com.yourstudio.netoraanalyzer.model.SurveyZone
import com.yourstudio.netoraanalyzer.ui.widget.PlotGridView
import com.yourstudio.netoraanalyzer.ui.widget.PlotGridView.Curve
import com.yourstudio.netoraanalyzer.ui.widget.PlotGridView.Point
import com.yourstudio.netoraanalyzer.ui.widget.PlotGridView.Tick
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow

/** Shared scale of all charts that show signal strength. */
object SignalScale {
    val ticks: List<Tick> = listOf(-90, -70, -50, -30).map { Tick(it.toString(), level(it)) }

    /** Height of a reading in the chart, 0 to 1. */
    fun level(rssi: Int): Float = ((rssi + 100) / 80f).coerceIn(0f, 1f)
}

/** Signal over the length of a survey, with its weak zones highlighted. */
fun PlotGridView.showSurvey(samples: List<SurveySample>, zones: List<SurveyZone>) {
    val end = (samples.lastOrNull()?.offsetMs ?: 0L).coerceAtLeast(MIN_SURVEY_MS)
    fun position(ms: Long) = ms / end.toFloat()
    setAxes(
        listOf(0L, end / 2, end).map { Tick(Format.duration(it), position(it)) },
        SignalScale.ticks
    )
    val line = context.color(R.color.accent)
    val curves = samples.connected().map { Curve(it.toPoints(::position), line, emphasized = true) } +
        zones.flatMap { zone ->
            val color = context.color(if (zone.isDead) R.color.signal_weak else R.color.signal_fair)
            samples.filter { it.offsetMs in zone.startMs..zone.endMs }.connected()
                .map { Curve(it.toPoints(::position), color, emphasized = true) }
        }
    setCurves(curves)
}

/** Round trips in the order they were taken, colored by what the connection was doing. */
fun PlotGridView.showLatency(samples: List<LatencySample>) {
    val top = niceCeiling(samples.maxOfOrNull { it.ms } ?: 100.0)
    setAxes(
        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).map { Tick("", it) },
        listOf(0f, 0.5f, 1f).map { Tick(Format.ms(top * it).removeSuffix(".0"), it) }
    )
    // Each phase gets a third of the width, because their number of samples differs.
    val phases = listOf(SpeedTestPhase.LATENCY, SpeedTestPhase.DOWNLOAD, SpeedTestPhase.UPLOAD)
    setCurves(phases.mapIndexed { i, phase ->
        val inPhase = samples.filter { it.phase == phase }
        Curve(
            inPhase.mapIndexed { j, sample ->
                Point((i + j / (inPhase.size - 1f).coerceAtLeast(1f)) / phases.size, (sample.ms / top).toFloat())
            },
            context.color(
                when (phase) {
                    SpeedTestPhase.LATENCY -> R.color.accent
                    SpeedTestPhase.DOWNLOAD -> R.color.signal_excellent
                    else -> R.color.signal_fair
                }
            ),
            emphasized = true
        )
    })
}

/** 130 becomes 200: the next 1, 2 or 5 followed by zeros. */
internal fun niceCeiling(value: Double): Double {
    val magnitude = 10.0.pow(ceil(log10(value.coerceAtLeast(1.0))) - 1)
    return listOf(1, 2, 5, 10).map { it * magnitude }.first { it >= value.coerceAtLeast(1.0) }
}

private const val MIN_SURVEY_MS = 10_000L

private fun List<SurveySample>.toPoints(position: (Long) -> Float) =
    map { Point(position(it.offsetMs), SignalScale.level(it.rssi!!)) }

/** Splits at disconnections, where there is nothing to draw. */
private fun List<SurveySample>.connected(): List<List<SurveySample>> {
    val parts = mutableListOf<MutableList<SurveySample>>()
    var isOpen = false
    for (sample in this) {
        if (sample.rssi == null) {
            isOpen = false
            continue
        }
        if (!isOpen) parts += mutableListOf<SurveySample>()
        isOpen = true
        parts.last() += sample
    }
    return parts
}

private fun Context.color(@ColorRes id: Int) = ContextCompat.getColor(this, id)
