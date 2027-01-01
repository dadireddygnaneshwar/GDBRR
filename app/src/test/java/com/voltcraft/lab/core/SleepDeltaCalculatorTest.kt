package com.voltcraft.lab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepDeltaCalculatorTest {

    @Test
    fun `computes exact deep sleep and drain rates from checkpoints`() {
        // 4 hour window: 14,400,000 ms elapsed, 1,440,000 ms awake (10%), 90% deep sleep
        val start = SleepCheckpoint(
            wallTimeMs = 1_000_000L,
            elapsedRealtimeMs = 100_000L,
            uptimeMillis = 50_000L,
            chargeCounterUah = 4_000_000,
            batteryLevel = 80,
            voltageMv = 4150,
            tempDeciC = 290
        )
        val end = SleepCheckpoint(
            wallTimeMs = 15_400_000L,
            elapsedRealtimeMs = 14_500_000L,
            uptimeMillis = 1_490_000L,
            chargeCounterUah = 3_800_000, // 200 mAh drained
            batteryLevel = 76,            // 4% drained
            voltageMv = 4100,
            tempDeciC = 270
        )

        val result = SleepDeltaCalculator.compute(start, end)
        assertTrue(result.isValid)
        assertEquals(90.0, result.deepSleepPercent, 0.01)
        assertEquals(10.0, result.awakePercent, 0.01)
        assertEquals(200.0, result.drainMah, 0.01)
        assertEquals(50.0, result.mahPerHour, 0.01)
        assertEquals(1.0, result.percentPerHour, 0.01)
    }

    @Test
    fun `rejects window across reboot or charging session`() {
        val start = SleepCheckpoint(1000L, 500_000L, 100_000L, 3_000_000, 60, 3900, 300)
        val afterReboot = SleepCheckpoint(5_000_000L, 100_000L, 50_000L, 2_900_000, 58, 3880, 295)
        assertFalse(SleepDeltaCalculator.compute(start, afterReboot).isValid)

        val afterCharge = SleepCheckpoint(5_000_000L, 4_500_000L, 200_000L, 3_900_000, 78, 4150, 330)
        assertFalse(SleepDeltaCalculator.compute(start, afterCharge).isValid)
    }

    @Test
    fun `proportionally attributes screen on drain across foreground apps`() {
        val windows = listOf(
            AppUsageWindow("com.app.video", "Video Player", 30 * 60_000L),
            AppUsageWindow("com.app.browser", "Browser", 15 * 60_000L),
            AppUsageWindow("com.app.chat", "Chat", 15 * 60_000L)
        )
        val attributions = SleepDeltaCalculator.attributeScreenOnDrain(400.0, windows)
        assertEquals(3, attributions.size)
        assertEquals("com.app.video", attributions[0].packageName)
        assertEquals(50.0, attributions[0].sharePercent, 0.01)
        assertEquals(200.0, attributions[0].estimatedMah, 0.01)
        assertEquals(400.0, attributions[0].mahPerHour, 0.01)
        assertEquals(100.0, attributions[1].estimatedMah, 0.01)
    }
}
