package com.voltcraft.lab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapacityHealthEstimatorTest {

    @Test
    fun `computes session estimated capacity when delta level at least 20`() {
        val est = CapacityHealthEstimator.computeSessionEstimatedMah(
            startLevelPercent = 20.0,
            endLevelPercent = 80.0,
            startChargeCounterUah = 900_000,
            endChargeCounterUah = 3_600_000
        )
        // Δcounter = 2700 mAh over 60% => 4500 mAh
        assertNotNull(est)
        assertEquals(4500.0, est!!, 0.5)
    }

    @Test
    fun `rejects short interrupted or invalid sessions`() {
        assertNull(
            CapacityHealthEstimator.computeSessionEstimatedMah(
                startLevelPercent = 50.0,
                endLevelPercent = 69.0, // < 20%
                startChargeCounterUah = 2_000_000,
                endChargeCounterUah = 2_900_000
            )
        )
        assertNull(
            CapacityHealthEstimator.computeSessionEstimatedMah(
                startLevelPercent = 20.0,
                endLevelPercent = 80.0,
                startChargeCounterUah = 1_000_000,
                endChargeCounterUah = 3_500_000,
                wasInterrupted = true
            )
        )
        assertNull(
            CapacityHealthEstimator.computeSessionEstimatedMah(
                startLevelPercent = 20.0,
                endLevelPercent = 80.0,
                startChargeCounterUah = -1,
                endChargeCounterUah = 3_500_000
            )
        )
    }

    @Test
    fun `weighted rolling median trims outliers and weights larger sessions`() {
        val samples = listOf(
            SessionCapacitySample(1, 100L, 25.0, 4450.0),
            SessionCapacitySample(2, 200L, 65.0, 4520.0),
            SessionCapacitySample(3, 300L, 30.0, 4480.0),
            SessionCapacitySample(4, 400L, 60.0, 4510.0),
            SessionCapacitySample(5, 500L, 22.0, 4490.0),
            SessionCapacitySample(6, 600L, 25.0, 9900.0) // wild outlier
        )
        val est = CapacityHealthEstimator.estimateCapacityWeightedMedian(samples)
        assertNotNull(est)
        assertTrue("Expected outlier trimmed near 4500, got $est", est!! in 4460.0..4530.0)
    }

    @Test
    fun `wear simulator matches empirical 80 percent vs 100 percent cycle stress`() {
        val w80 = CapacityHealthEstimator.simulateWear(targetPercent = 80)
        val w100 = CapacityHealthEstimator.simulateWear(targetPercent = 100)

        assertEquals(0.22, w80.cycleWearPerCharge, 0.01)
        assertEquals(1.00, w100.cycleWearPerCharge, 0.01)
        assertTrue(w80.projectedHealth1Yr > w100.projectedHealth1Yr)
        assertTrue(w80.projectedHealth2Yr > w100.projectedHealth2Yr)
        assertTrue(w80.fullEquivalentLifespanCharges > w100.fullEquivalentLifespanCharges * 3)
    }
}
