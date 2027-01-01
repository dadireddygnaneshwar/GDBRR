package com.voltcraft.lab.core

import kotlin.math.abs

/**
 * Analyzes completed charge curves to automatically pin Smart Diagnostic Markers:
 * - ⚡ Peak Power Point
 * - 📉 Thermal Throttle Cliff (>20% wattage drop while temp > 38°C below 80% SoC)
 * - 🔋 CC-to-CV Taper Knee
 * - ✅ True Saturation Point (<60mA near 100%)
 */
object ThermalCliffDetector {

    const val THROTTLE_TEMP_THRESHOLD_C = 38.0
    const val THROTTLE_MAX_SOC = 80.0
    const val THROTTLE_DROP_RATIO = 0.20
    const val SATURATION_CURRENT_MA = 60.0

    fun detect(points: List<ChargeSessionPoint>): List<DiagnosticMarker> {
        if (points.isEmpty()) return emptyList()
        val sorted = points.sortedBy { it.elapsedSec }
        val markers = mutableListOf<DiagnosticMarker>()

        // 1. Peak Power Point
        val peak = sorted.maxByOrNull { it.powerWatts }
        if (peak != null && peak.powerWatts > 0.5) {
            markers.add(
                DiagnosticMarker(
                    type = DiagnosticMarkerType.PEAK_POWER,
                    elapsedSec = peak.elapsedSec,
                    levelPercent = peak.levelPercent,
                    powerWatts = peak.powerWatts,
                    tempC = peak.tempC,
                    detail = "Peak %.1fW at %.0f%% (%.1f°C)".format(
                        peak.powerWatts, peak.levelPercent, peak.tempC
                    )
                )
            )
        }

        // 2. Thermal Throttle Cliff(s)
        // Track rolling pre-cliff baseline power (max of previous 3-sample smoothed power)
        if (sorted.size >= 4) {
            var baselineWatts = 0.0
            var inThrottleCliff = false
            for (i in sorted.indices) {
                val p = sorted[i]
                val smoothedW = smoothedPower(sorted, i)

                if (p.levelPercent >= THROTTLE_MAX_SOC) break

                if (smoothedW > baselineWatts) {
                    baselineWatts = smoothedW
                    inThrottleCliff = false
                } else if (
                    !inThrottleCliff &&
                    baselineWatts >= 4.0 &&
                    p.tempC > THROTTLE_TEMP_THRESHOLD_C &&
                    smoothedW < baselineWatts * (1.0 - THROTTLE_DROP_RATIO)
                ) {
                    val dropPct = ((baselineWatts - smoothedW) / baselineWatts) * 100.0
                    markers.add(
                        DiagnosticMarker(
                            type = DiagnosticMarkerType.THERMAL_THROTTLE_CLIFF,
                            elapsedSec = p.elapsedSec,
                            levelPercent = p.levelPercent,
                            powerWatts = p.powerWatts,
                            tempC = p.tempC,
                            detail = "Dropped %.0f%% (to %.1fW) at %.1f°C (%.0f%% SoC)".format(
                                dropPct, p.powerWatts, p.tempC, p.levelPercent
                            )
                        )
                    )
                    inThrottleCliff = true
                    // Update baseline so a second deeper cliff can also be caught
                    baselineWatts = smoothedW
                }
            }
        }

        // 3. CC-to-CV Taper Knee (first point >= 68% SoC where smoothed power stays below 85% of peak CC power)
        if (peak != null && peak.powerWatts >= 4.0 && sorted.size >= 5) {
            val kneeThreshold = peak.powerWatts * 0.85
            val kneeIndex = sorted.indices.firstOrNull { idx ->
                val p = sorted[idx]
                if (p.levelPercent < 68f || p.levelPercent > 94f) return@firstOrNull false
                val cur = smoothedPower(sorted, idx)
                if (cur > kneeThreshold) return@firstOrNull false
                // Confirm it remains below threshold (not a momentary spike)
                val endIdx = minOf(sorted.size - 1, idx + 2)
                (idx..endIdx).all { sorted[it].powerWatts <= peak.powerWatts * 0.90 }
            }
            if (kneeIndex != null) {
                val kp = sorted[kneeIndex]
                markers.add(
                    DiagnosticMarker(
                        type = DiagnosticMarkerType.CC_CV_KNEE,
                        elapsedSec = kp.elapsedSec,
                        levelPercent = kp.levelPercent,
                        powerWatts = kp.powerWatts,
                        tempC = kp.tempC,
                        detail = "CV taper started at %.0f%% (%.1fW)".format(kp.levelPercent, kp.powerWatts)
                    )
                )
            }
        }

        // 4. True Saturation Point (< 60 mA at >= 99% SoC)
        val satPoint = sorted.firstOrNull {
            it.levelPercent >= 99.0f && abs(it.currentMa) < SATURATION_CURRENT_MA
        }
        if (satPoint != null) {
            markers.add(
                DiagnosticMarker(
                    type = DiagnosticMarkerType.TRUE_SATURATION,
                    elapsedSec = satPoint.elapsedSec,
                    levelPercent = satPoint.levelPercent,
                    powerWatts = satPoint.powerWatts,
                    tempC = satPoint.tempC,
                    detail = "True full (<60 mA) at %dm".format((satPoint.elapsedSec / 60L).coerceAtLeast(0L))
                )
            )
        }

        return markers.sortedBy { it.elapsedSec }
    }

    private fun smoothedPower(sorted: List<ChargeSessionPoint>, index: Int): Double {
        val from = maxOf(0, index - 1)
        val to = minOf(sorted.size - 1, index + 1)
        var sum = 0.0
        var count = 0
        for (i in from..to) {
            sum += sorted[i].powerWatts.coerceAtLeast(0.0)
            count++
        }
        return if (count > 0) sum / count else 0.0
    }
}
