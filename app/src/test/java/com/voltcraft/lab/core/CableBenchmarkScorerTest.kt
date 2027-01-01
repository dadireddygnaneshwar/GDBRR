package com.voltcraft.lab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CableBenchmarkScorerTest {

    @Test
    fun `grades stable high wattage PD setup as S`() {
        val points = (0L..60L).map { sec ->
            ChargeSessionPoint(
                elapsedSec = sec,
                levelPercent = 35f,
                powerWatts = 45.0 - (sec % 2) * 0.2,
                currentMa = 5000.0 - (sec % 2) * 20.0,
                voltageMv = 9000 + (if (sec % 2 == 0L) 5 else -5),
                tempC = 32.0 + sec * 0.01 // 0.6°C/min
            )
        }
        val report = CableBenchmarkScorer.score(points)
        assertEquals(BenchmarkGrade.S, report.grade)
        assertTrue(report.score >= 86)
        assertTrue(report.voltageSagStdDevMv < 10.0)
        assertTrue(report.currentRippleIndex < 1.0)
        assertEquals(0.6, report.thermalRiseDegPerMin, 0.05)
    }

    @Test
    fun `flags flaky high ripple and voltage sag cable as Replace Cable`() {
        val points = (0L..60L).map { sec ->
            val wild = if (sec % 2 == 0L) 1 else -1
            ChargeSessionPoint(
                elapsedSec = sec,
                levelPercent = 40f,
                powerWatts = if (sec % 2 == 0L) 6.5 else 3.0,
                currentMa = 1000.0 + wild * 420.0,
                voltageMv = 4800 + wild * 260,
                tempC = 36.0 + sec * 0.09 // 5.4°C/min
            )
        }
        val report = CableBenchmarkScorer.score(points)
        assertEquals(BenchmarkGrade.REPLACE, report.grade)
        assertTrue(report.currentRippleIndex > 20.0)
        assertTrue(report.voltageSagStdDevMv > 200.0)
        assertTrue(report.thermalRiseDegPerMin > 4.0)
    }

    @Test
    fun `ring buffer preserves order and never overflows`() {
        val buf = FloatRingBuffer(4)
        buf.push(1f)
        buf.push(2f)
        buf.push(3f)
        buf.push(4f)
        buf.push(5f)
        assertEquals(4, buf.size)
        assertEquals(2f, buf.getAt(0), 0.001f)
        assertEquals(5f, buf.latestOr(-1f), 0.001f)
        val out = FloatArray(4)
        val copied = buf.copyInto(out)
        assertEquals(4, copied)
        assertEquals(listOf(2f, 3f, 4f, 5f), out.toList())
    }
}
