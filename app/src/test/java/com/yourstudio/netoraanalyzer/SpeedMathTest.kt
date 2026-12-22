package com.yourstudio.netoraanalyzer

import com.yourstudio.netoraanalyzer.data.SpeedMath
import com.yourstudio.netoraanalyzer.data.SpeedMath.Sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedMathTest {

    @Test
    fun sustainedSpeedLeavesOutTheRampUp() {
        // 1 Mbps for 2 s, then 80 Mbps (1 MB per 100 ms) for 6 s.
        var bytes = 0L
        val samples = (1..80).map { i ->
            bytes += if (i <= 15) 12_500 else 1_000_000
            Sample(i * 100L, bytes)
        }
        assertEquals(80.0, SpeedMath.sustainedMbps(samples)!!, 0.5)
    }

    @Test
    fun sustainedSpeedIsNotDilutedByAnIdleTail() {
        val samples = listOf(Sample(100, 125_000), Sample(1000, 1_250_000), Sample(2000, 2_500_000), Sample(5000, 2_500_000))
        assertEquals(10.0, SpeedMath.sustainedMbps(samples)!!, 0.01)
    }

    @Test
    fun noDataGivesNoSpeed() {
        assertNull(SpeedMath.sustainedMbps(emptyList()))
        assertNull(SpeedMath.sustainedMbps(listOf(Sample(100, 0), Sample(200, 0))))
    }

    @Test
    fun latencyStatistics() {
        assertEquals(20.0, SpeedMath.median(listOf(20.0, 10.0, 300.0)), 0.0)
        assertEquals(15.0, SpeedMath.median(listOf(20.0, 10.0)), 0.0)
        assertEquals(10.0, SpeedMath.jitter(listOf(10.0, 20.0, 10.0)), 0.0)
        assertEquals(0.0, SpeedMath.jitter(listOf(10.0)), 0.0)
    }

    @Test
    fun readsServerTiming() {
        // As sent by the live server: two headers, only one of them with durations.
        val headers = listOf("cfL4;desc=\"?proto=TCP&rtt=9254&min_rtt=9150\"", "cfSpeedEdge;dur=4, cfSpeedWorker;dur=21")
        assertEquals(25.0, SpeedMath.serverTimeMs(headers), 0.0)
        assertEquals(0.0, SpeedMath.serverTimeMs(emptyList()), 0.0)
    }

    @Test
    fun packetLossIsBlankWhenPingIsBlocked() {
        assertEquals(0.0, SpeedMath.packetLoss("20 packets transmitted, 20 received, 0% packet loss, time 3805ms")!!, 0.0)
        assertEquals(5.0, SpeedMath.packetLoss("20 packets transmitted, 19 received, 5% packet loss")!!, 0.0)
        assertNull(SpeedMath.packetLoss("20 packets transmitted, 0 received, 100% packet loss"))
        assertNull(SpeedMath.packetLoss("ping: unknown host"))
    }

    @Test
    fun pingStatisticsCountLostRepliesOnlyAsLoss() {
        val stats = SpeedMath.pingStats(listOf(10.0, null, 14.0, 12.0))
        assertEquals(25.0, stats.lossPercent, 0.0)
        assertEquals(12.0, stats.average!!, 0.0)
        assertEquals(10.0, stats.lowest!!, 0.0)
        assertEquals(14.0, stats.highest!!, 0.0)
        assertEquals(3.0, stats.jitter!!, 0.0)
        assertEquals(100.0, SpeedMath.pingStats(listOf(null, null)).lossPercent, 0.0)
        assertNull(SpeedMath.pingStats(listOf(null, 5.0)).jitter)
    }
}
