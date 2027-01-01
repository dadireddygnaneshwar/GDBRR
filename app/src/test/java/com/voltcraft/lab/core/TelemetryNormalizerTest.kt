package com.voltcraft.lab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryNormalizerTest {

    private fun rawSample(
        currentNow: Int,
        currentAvg: Int = currentNow,
        voltageMv: Int = 4200,
        tempDeciC: Int = 340,
        level: Int = 50,
        scale: Int = 100,
        status: ChargingStatus = ChargingStatus.CHARGING,
        plugged: PluggedSource = PluggedSource.AC
    ) = RawHardwareSample(
        timestampMs = 1_000_000L,
        elapsedRealtimeMs = 50_000L,
        currentNowRaw = currentNow,
        currentAvgRaw = currentAvg,
        chargeCounterUah = 2_500_000,
        voltageMv = voltageMv,
        tempDeciC = tempDeciC,
        level = level,
        scale = scale,
        status = status,
        plugged = plugged
    )

    @Test
    fun `auto detects microamps and keeps sticky scale during trickle`() {
        val normalizer = TelemetryNormalizer()

        // First sample in µA: +3,200,000 µA = +3200 mA
        val s1 = normalizer.normalize(rawSample(currentNow = 3_200_000, voltageMv = 4350))
        assertTrue(s1.detectedUnitIsMicroAmps)
        assertEquals(3200.0, s1.currentMa, 0.01)
        assertEquals(13.92, s1.powerWatts, 0.01)

        // Trickle sample below 15,000 threshold: 12,000 µA must still be 12 mA (NOT 12,000 mA!)
        val s2 = normalizer.normalize(rawSample(currentNow = 12_000, voltageMv = 4400))
        assertTrue(s2.detectedUnitIsMicroAmps)
        assertEquals(12.0, s2.currentMa, 0.01)
        assertEquals(0.0528, s2.powerWatts, 0.001)
    }

    @Test
    fun `normalizes inverted OEM polarity using status as ground truth`() {
        val normalizer = TelemetryNormalizer()

        // OEM reports negative raw value while CHARGING
        val charging = normalizer.normalize(
            rawSample(currentNow = -2_500_000, status = ChargingStatus.CHARGING, plugged = PluggedSource.AC)
        )
        assertTrue(charging.invertedPolarity)
        assertEquals(2500.0, charging.currentMa, 0.01)
        assertTrue(charging.powerWatts > 0.0)

        // OEM reports positive raw value while DISCHARGING
        val discharging = normalizer.normalize(
            rawSample(currentNow = 450_000, status = ChargingStatus.DISCHARGING, plugged = PluggedSource.NONE)
        )
        assertTrue(discharging.invertedPolarity)
        assertEquals(-450.0, discharging.currentMa, 0.01)
        assertTrue(discharging.powerWatts < 0.0)

        // FULL state reuses learned inverted polarity
        val full = normalizer.normalize(
            rawSample(currentNow = -40_000, status = ChargingStatus.FULL, plugged = PluggedSource.AC)
        )
        assertEquals(40.0, full.currentMa, 0.01)
    }

    @Test
    fun `handles milliamp reporting OEMs accurately`() {
        val normalizer = TelemetryNormalizer()
        val s = normalizer.normalize(rawSample(currentNow = 3500, voltageMv = 4300))
        assertFalse(s.detectedUnitIsMicroAmps)
        assertEquals(3500.0, s.currentMa, 0.01)
        assertEquals(15.05, s.powerWatts, 0.01)
    }

    @Test
    fun `applies dual cell 2S and custom multipliers to wattage`() {
        val normalizer = TelemetryNormalizer()
        val s1s = normalizer.normalize(
            rawSample(currentNow = 7_500_000, voltageMv = 4200),
            architecture = CellArchitecture.SINGLE_CELL_1S
        )
        val s2s = normalizer.normalize(
            rawSample(currentNow = 7_500_000, voltageMv = 4200),
            architecture = CellArchitecture.DUAL_CELL_2S
        )
        val sCustom = normalizer.normalize(
            rawSample(currentNow = 7_500_000, voltageMv = 4200),
            architecture = CellArchitecture.CUSTOM,
            customMultiplier = 1.5
        )
        assertEquals(31.5, s1s.powerWatts, 0.01)
        assertEquals(63.0, s2s.powerWatts, 0.01)
        assertEquals(47.25, sCustom.powerWatts, 0.01)
    }

    @Test
    fun `handles Int MIN_VALUE sentinel and zero scale gracefully`() {
        val normalizer = TelemetryNormalizer()
        val s = normalizer.normalize(
            rawSample(currentNow = Int.MIN_VALUE, currentAvg = Int.MIN_VALUE, level = 50, scale = 0)
        )
        assertEquals(0.0, s.currentMa, 0.01)
        assertEquals(0.0, s.powerWatts, 0.01)
        assertEquals(0f, s.levelPercent, 0.01f)
    }
}
