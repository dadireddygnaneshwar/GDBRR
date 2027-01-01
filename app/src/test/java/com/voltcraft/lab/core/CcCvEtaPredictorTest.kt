package com.voltcraft.lab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp

class CcCvEtaPredictorTest {

    @Test
    fun `predicts cc and cv phases with separate 80 and 100 ETAs`() {
        val pred = CcCvEtaPredictor.predict(
            levelPercent = 40f,
            rollingCurrentMa = 4000.0,
            capacityMah = 5000.0,
            isCharging = true
        )
        assertEquals(ChargePhase.CC_FAST, pred.phase)
        assertNotNull(pred.minutesTo80)
        assertNotNull(pred.minutesTo100)
        // 40% of 5000 = 2000 mAh / (4000 * 0.94) ≈ 0.532 h ≈ 32 min
        assertTrue("Expected ~32 min to 80%, got ${pred.minutesTo80}", pred.minutesTo80!! in 29..36)
        assertTrue(
            "Expected CV tail to add significant time (>20m), got 80=${pred.minutesTo80}, 100=${pred.minutesTo100}",
            pred.minutesTo100!! > pred.minutesTo80!! + 20
        )
    }

    @Test
    fun `fits exponential taper constant from synthetic cv curve`() {
        val trueK = 0.10
        val points = (80..98 step 2).mapIndexed { i, soc ->
            ChargeSessionPoint(
                elapsedSec = i * 120L,
                levelPercent = soc.toFloat(),
                powerWatts = 15.0 * exp(-trueK * (soc - 80)),
                currentMa = 3500.0 * exp(-trueK * (soc - 80)),
                voltageMv = 4380,
                tempC = 34.0
            )
        }
        val fitted = CcCvEtaPredictor.fitTaperDecayRate(points)
        assertEquals(trueK, fitted, 0.005)
    }

    @Test
    fun `returns complete at 100 percent below saturation current`() {
        val pred = CcCvEtaPredictor.predict(
            levelPercent = 100f,
            rollingCurrentMa = 35.0,
            capacityMah = 5000.0,
            isCharging = true
        )
        assertEquals(ChargePhase.COMPLETE, pred.phase)
        assertEquals(0, pred.minutesTo80)
        assertEquals(0, pred.minutesTo100)
    }

    @Test
    fun `returns null ETAs while discharging`() {
        val pred = CcCvEtaPredictor.predict(
            levelPercent = 50f,
            rollingCurrentMa = -500.0,
            capacityMah = 5000.0,
            isCharging = false
        )
        assertEquals(ChargePhase.DISCHARGING, pred.phase)
        assertNull(pred.minutesTo80)
        assertNull(pred.minutesTo100)
    }
}
