package com.yourstudio.netoraanalyzer

import com.yourstudio.netoraanalyzer.model.HeatmapMath
import com.yourstudio.netoraanalyzer.model.HeatmapMath.ColorStop
import com.yourstudio.netoraanalyzer.model.HeatmapPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeatmapMathTest {

    private val stops = listOf(ColorStop(-80, 0xFF0000FF.toInt()), ColorStop(-40, 0xFFFF0000.toInt()))

    private fun point(x: Float, y: Float, rssi: Int?) = HeatmapPoint(0, x, y, rssi, null, null, 0)

    private fun HeatmapMath.Grid.at(x: Float, y: Float) =
        pixels[(y * height).toInt().coerceAtMost(height - 1) * width + (x * width).toInt().coerceAtMost(width - 1)]

    @Test
    fun colorsFollowTheMeasurements() {
        val grid = HeatmapMath.render(listOf(point(0.4f, 0.5f, -40), point(0.6f, 0.5f, -80)), 1000, 1000, stops)
        val strong = grid.at(0.4f, 0.5f)
        val weak = grid.at(0.6f, 0.5f)
        val middle = grid.at(0.5f, 0.5f)
        assertTrue((strong ushr 16 and 0xFF) > 230)
        assertTrue((weak and 0xFF) > 230)
        assertEquals(128f, (middle ushr 16 and 0xFF).toFloat(), 25f)
    }

    @Test
    fun unmeasuredAreasStayEmpty() {
        val grid = HeatmapMath.render(listOf(point(0.1f, 0.1f, -50)), 1000, 1000, stops)
        assertEquals(255, grid.at(0.1f, 0.1f) ushr 24)
        assertEquals(0, grid.at(0.9f, 0.9f))
        assertEquals(0, grid.at(0.1f, 0.4f) ushr 24)
    }

    @Test
    fun keepsTheShapeOfThePlan() {
        val grid = HeatmapMath.render(listOf(point(0.5f, 0.5f, -50)), 2000, 1000, stops)
        assertEquals(96, grid.width)
        assertEquals(48, grid.height)
        // The colored area is a circle on the plan, not an ellipse.
        val columns = (0 until grid.width).count { grid.pixels[24 * grid.width + it] ushr 24 > 0 }
        val rows = (0 until grid.height).count { grid.pixels[it * grid.width + 48] ushr 24 > 0 }
        assertEquals(columns.toFloat(), rows.toFloat(), 1f)
    }

    @Test
    fun disconnectedSpotsCountAsWeakest() {
        val grid = HeatmapMath.render(listOf(point(0.5f, 0.5f, null)), 1000, 1000, stops)
        assertEquals(0xFF0000FF.toInt(), grid.at(0.5f, 0.5f))
    }

    @Test
    fun combinesReadings() {
        assertEquals(-61, HeatmapMath.combine(listOf(-60, -61, -62)))
        assertEquals(-60, HeatmapMath.combine(listOf(-60, null, -60)))
        assertNull(HeatmapMath.combine(listOf(null, null, -60)))
        assertNull(HeatmapMath.combine(emptyList()))
    }
}
