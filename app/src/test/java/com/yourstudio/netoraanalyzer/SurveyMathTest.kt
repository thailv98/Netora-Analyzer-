package com.yourstudio.netoraanalyzer

import com.yourstudio.netoraanalyzer.model.SurveyMath
import com.yourstudio.netoraanalyzer.model.SurveySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurveyMathTest {

    private fun walk(vararg parts: Triple<Int, Int?, String?>) =
        parts.flatMap { (seconds, rssi, place) -> List(seconds) { rssi to place } }
            .mapIndexed { i, (rssi, place) -> SurveySample(i * 1_000L, rssi, place) }

    @Test
    fun findsWeakAndDeadZones() {
        val analysis = SurveyMath.analyze(
            walk(
                Triple(10, -50, "Hall"), Triple(5, -75, "Kitchen"), Triple(5, -55, "Hall"),
                Triple(4, -85, "Garage"), Triple(5, null, "Cellar"), Triple(5, -60, "Hall")
            )
        )
        assertEquals(listOf("Kitchen", "Garage", "Cellar"), analysis.zones.map { it.place })
        assertEquals(listOf(false, true, true), analysis.zones.map { it.isDead })
        assertEquals(1, analysis.weakZones)
        assertEquals(2, analysis.deadZones)
        assertEquals(10_000L to 15_000L, analysis.zones[0].run { startMs to endMs })
        assertEquals(-75, analysis.zones[0].lowest)
        assertNull(analysis.zones[2].lowest)
        val cellar = analysis.places.first { it.place == "Cellar" }
        assertTrue(cellar.lostConnection)
        assertNull(cellar.average)
        assertFalse(analysis.places.first { it.place == "Hall" }.lostConnection)
    }

    @Test
    fun ignoresShortDipsAndOutliers() {
        assertTrue(SurveyMath.analyze(walk(Triple(5, -50, null), Triple(2, -90, null), Triple(5, -50, null))).zones.isEmpty())
        // One good reading does not split a zone.
        val zones = SurveyMath.analyze(
            walk(Triple(5, -50, null), Triple(5, -78, null), Triple(1, -60, null), Triple(5, -78, null), Triple(5, -50, null))
        ).zones
        assertEquals(1, zones.size)
        assertEquals(11_000L, zones[0].endMs - zones[0].startMs)
    }

    @Test
    fun limitsMatchTheSignalGuide() {
        assertTrue(SurveyMath.analyze(walk(Triple(5, -70, null))).zones.isEmpty())
        assertFalse(SurveyMath.analyze(walk(Triple(5, -80, null))).zones.single().isDead)
        assertTrue(SurveyMath.analyze(walk(Triple(5, -81, null))).zones.single().isDead)
    }

    @Test
    fun handlesNoData() {
        val empty = SurveyMath.analyze(emptyList())
        assertNull(empty.average)
        assertTrue(empty.zones.isEmpty())
        assertNull(SurveyMath.analyze(walk(Triple(5, null, null))).average)
    }
}
