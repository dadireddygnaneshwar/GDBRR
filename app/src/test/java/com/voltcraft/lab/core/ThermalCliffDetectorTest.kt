package com.voltcraft.lab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalCliffDetectorTest {

    @Test
    fun `detects peak power thermal throttle cliff cc cv knee and true saturation`() {
        val points = listOf(
            ChargeSessionPoint(0, 20f, 35.0, 8000.0, 4375, 31.0),
            ChargeSessionPoint(60, 26f, 40.0, 9000.0, 4444, 34.0),   // Peak
            ChargeSessionPoint(120, 33f, 39.5, 8900.0, 4438, 37.0),
            ChargeSessionPoint(180, 40f, 26.0, 5900.0, 4406, 40.5),  // Thermal cliff (>20% drop, >38°C, <80% SoC)
            ChargeSessionPoint(240, 45f, 24.0, 5450.0, 4403, 41.0),
            ChargeSessionPoint(300, 52f, 24.5, 5550.0, 4414, 39.5),
            ChargeSessionPoint(600, 74f, 20.0, 4550.0, 4395, 37.0),  // CC-to-CV knee (<85% peak, >=68% SoC)
            ChargeSessionPoint(720, 82f, 14.0, 3200.0, 4385, 35.5),
            ChargeSessionPoint(900, 90f, 8.0, 1820.0, 4390, 33.5),
            ChargeSessionPoint(1200, 99.5f, 0.2, 45.0, 4400, 31.0)   // True saturation (<60 mA)
        )

        val markers = ThermalCliffDetector.detect(points)
        val types = markers.map { it.type }.toSet()

        assertTrue(DiagnosticMarkerType.PEAK_POWER in types)
        assertTrue(DiagnosticMarkerType.THERMAL_THROTTLE_CLIFF in types)
        assertTrue(DiagnosticMarkerType.CC_CV_KNEE in types)
        assertTrue(DiagnosticMarkerType.TRUE_SATURATION in types)

        val peak = markers.first { it.type == DiagnosticMarkerType.PEAK_POWER }
        assertEquals(40.0, peak.powerWatts, 0.01)

        val cliff = markers.first { it.type == DiagnosticMarkerType.THERMAL_THROTTLE_CLIFF }
        assertTrue(cliff.tempC > 38.0)
        assertTrue(cliff.levelPercent < 80f)
    }

    @Test
    fun `does not flag cool power drops above 80 percent as thermal cliffs`() {
        val points = listOf(
            ChargeSessionPoint(0, 70f, 30.0, 6800.0, 4410, 32.0),
            ChargeSessionPoint(60, 75f, 30.0, 6800.0, 4410, 33.0),
            ChargeSessionPoint(120, 82f, 16.0, 3600.0, 4420, 34.0),
            ChargeSessionPoint(180, 88f, 10.0, 2250.0, 4420, 33.5),
            ChargeSessionPoint(240, 95f, 4.0, 900.0, 4420, 32.0)
        )
        val markers = ThermalCliffDetector.detect(points)
        assertTrue(markers.none { it.type == DiagnosticMarkerType.THERMAL_THROTTLE_CLIFF })
    }
}
