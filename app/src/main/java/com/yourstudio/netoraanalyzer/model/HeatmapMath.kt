package com.yourstudio.netoraanalyzer.model

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** Estimates the signal between measured spots and turns it into colors. */
object HeatmapMath {

    /** Stands in for spots without a connection, where there is no reading to interpolate. */
    const val DISCONNECTED_DBM = -95f

    /** Longest side of the rendered grid; it is scaled up smoothly when drawn. */
    const val GRID_SIZE = 96

    // Distances as a share of the plan's longer side.
    private const val FULL_COLOR_DISTANCE = 0.12f
    private const val MAX_DISTANCE = 0.22f

    class ColorStop(val dbm: Int, val color: Int)

    class Grid(val width: Int, val height: Int, val pixels: IntArray)

    /**
     * Inverse-distance weighting of the measured points. Areas far from any measurement stay
     * transparent, because nothing is known about them.
     *
     * @param stops from weakest to strongest
     */
    fun render(points: List<HeatmapPoint>, planWidth: Int, planHeight: Int, stops: List<ColorStop>): Grid {
        val longest = max(planWidth, planHeight).toFloat()
        val spanX = planWidth / longest
        val spanY = planHeight / longest
        val width = max(1, (GRID_SIZE * spanX).roundToInt())
        val height = max(1, (GRID_SIZE * spanY).roundToInt())
        val pixels = IntArray(width * height)
        for (row in 0 until height) {
            for (column in 0 until width) {
                val x = (column + 0.5f) / width * spanX
                val y = (row + 0.5f) / height * spanY
                var weights = 0f
                var sum = 0f
                var nearest = Float.MAX_VALUE
                for (point in points) {
                    val distance = hypot(x - point.x * spanX, y - point.y * spanY)
                    val weight = 1f / (distance * distance + 1e-6f)
                    weights += weight
                    sum += weight * (point.rssi?.toFloat() ?: DISCONNECTED_DBM)
                    if (distance < nearest) nearest = distance
                }
                val visibility = ((MAX_DISTANCE - nearest) / (MAX_DISTANCE - FULL_COLOR_DISTANCE)).coerceIn(0f, 1f)
                if (visibility > 0f) {
                    val alpha = (visibility * 255).roundToInt()
                    pixels[row * width + column] = (alpha shl 24) or (colorOf(sum / weights, stops) and 0xFFFFFF)
                }
            }
        }
        return Grid(width, height, pixels)
    }

    fun colorOf(dbm: Float, stops: List<ColorStop>): Int {
        if (dbm <= stops.first().dbm) return stops.first().color
        val upper = stops.indexOfFirst { dbm < it.dbm }
        if (upper < 0) return stops.last().color
        val from = stops[upper - 1]
        val to = stops[upper]
        val share = (dbm - from.dbm) / (to.dbm - from.dbm)
        fun channel(shift: Int): Int {
            val a = from.color ushr shift and 0xFF
            val b = to.color ushr shift and 0xFF
            return (a + (b - a) * share).roundToInt() shl shift
        }
        return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
    }

    /** One reading for a spot: the average, or null if WiFi was mostly disconnected. */
    fun combine(readings: List<Int?>): Int? {
        val valid = readings.filterNotNull()
        return if (valid.size * 2 <= readings.size) null else valid.average().roundToInt()
    }
}
