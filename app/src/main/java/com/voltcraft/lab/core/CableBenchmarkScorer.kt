package com.voltcraft.lab.core

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Evaluates a guided 60-second USB-C cable & charger benchmark capture.
 * Measures peak/sustained wattage, voltage sag std-dev, current ripple/jitter index,
 * thermal rise rate (°C/min), and computes an overall S / A / B / C / Replace Cable grade.
 */
object CableBenchmarkScorer {

    fun score(points: List<ChargeSessionPoint>): CableBenchmarkReport {
        if (points.isEmpty()) {
            return CableBenchmarkReport(
                peakWatts = 0.0,
                sustainedAvgWatts = 0.0,
                voltageSagStdDevMv = 0.0,
                currentRippleIndex = 0.0,
                thermalRiseDegPerMin = 0.0,
                avgTempC = 0.0,
                maxTempC = 0.0,
                sampleCount = 0,
                durationSec = 0L,
                score = 0,
                grade = BenchmarkGrade.REPLACE,
                summary = "No samples captured."
            )
        }

        val sorted = points.sortedBy { it.elapsedSec }
        val durationSec = (sorted.last().elapsedSec - sorted.first().elapsedSec).coerceAtLeast(1L)

        // Skip initial 3s handshake ramp when computing sustained stability if enough samples exist
        val steady = if (sorted.size > 10) {
            sorted.filter { it.elapsedSec - sorted.first().elapsedSec >= 3L }.ifEmpty { sorted }
        } else {
            sorted
        }

        val peakWatts = sorted.maxOf { it.powerWatts.coerceAtLeast(0.0) }
        val sustainedAvgWatts = steady.map { it.powerWatts.coerceAtLeast(0.0) }.average()

        val voltages = steady.map { it.voltageMv.toDouble() }
        val vMean = voltages.average()
        val vVar = voltages.sumOf { (it - vMean) * (it - vMean) } / voltages.size
        val voltageSagStdDevMv = sqrt(vVar)

        val currents = steady.map { abs(it.currentMa) }
        val cMean = currents.average()
        val rippleIndex = if (steady.size >= 2 && cMean > 50.0) {
            // High-frequency adjacent-sample RMS jitter normalized by mean current (%)
            var sumSqDiff = 0.0
            for (i in 1 until currents.size) {
                val d = currents[i] - currents[i - 1]
                sumSqDiff += d * d
            }
            val rmsDiff = sqrt(sumSqDiff / (currents.size - 1))
            (rmsDiff / cMean) * 100.0
        } else {
            0.0
        }

        val avgTempC = sorted.map { it.tempC }.average()
        val maxTempC = sorted.maxOf { it.tempC }
        val thermalRiseDegPerMin = computeSlopeDegPerMin(sorted)

        // Composite weighted score (0..100):
        // - Power delivery (40 pts): sustained wattage benchmarked against modern USB-C PD (30W+ near full)
        //   plus sustained-to-peak efficiency ratio.
        // - Voltage stability (25 pts): lower mV std-dev = cleaner regulation.
        // - Current ripple / jitter (20 pts): lower ripple = tight connector & clean switching brick.
        // - Thermal discipline (15 pts): lower °C/min rise = lower cable I²R loss & cooler brick.
        val wattageScore = (sustainedAvgWatts / 30.0).coerceIn(0.0, 1.0) * 30.0
        val sustainabilityRatio = if (peakWatts > 1.0) (sustainedAvgWatts / peakWatts).coerceIn(0.0, 1.0) else 0.0
        val powerScore = wattageScore + sustainabilityRatio * 10.0

        val voltageScore = (1.0 - (voltageSagStdDevMv / 180.0).coerceIn(0.0, 1.0)) * 25.0
        val rippleScore = (1.0 - (rippleIndex / 25.0).coerceIn(0.0, 1.0)) * 20.0
        val thermalPenalty = ((thermalRiseDegPerMin - 0.5) / 5.0).coerceIn(0.0, 1.0)
        val thermalScore = (1.0 - thermalPenalty) * 15.0

        val totalScore = when {
            peakWatts < 2.0 -> 15 // Dead or broken data-only charging path
            else -> (powerScore + voltageScore + rippleScore + thermalScore).roundToInt().coerceIn(0, 100)
        }

        val grade = when {
            totalScore >= 86 -> BenchmarkGrade.S
            totalScore >= 74 -> BenchmarkGrade.A
            totalScore >= 58 -> BenchmarkGrade.B
            totalScore >= 42 -> BenchmarkGrade.C
            else -> BenchmarkGrade.REPLACE
        }

        val summary = buildSummary(grade, voltageSagStdDevMv, rippleIndex, thermalRiseDegPerMin, sustainedAvgWatts)

        return CableBenchmarkReport(
            peakWatts = peakWatts,
            sustainedAvgWatts = sustainedAvgWatts,
            voltageSagStdDevMv = voltageSagStdDevMv,
            currentRippleIndex = rippleIndex,
            thermalRiseDegPerMin = thermalRiseDegPerMin,
            avgTempC = avgTempC,
            maxTempC = maxTempC,
            sampleCount = sorted.size,
            durationSec = durationSec,
            score = totalScore,
            grade = grade,
            summary = summary
        )
    }

    private fun computeSlopeDegPerMin(sorted: List<ChargeSessionPoint>): Double {
        if (sorted.size < 2) return 0.0
        val t0 = sorted.first().elapsedSec
        val n = sorted.size.toDouble()
        var sumX = 0.0
        var sumY = 0.0
        var sumXX = 0.0
        var sumXY = 0.0
        for (p in sorted) {
            val xMin = (p.elapsedSec - t0) / 60.0
            val y = p.tempC
            sumX += xMin
            sumY += y
            sumXX += xMin * xMin
            sumXY += xMin * y
        }
        val denom = n * sumXX - sumX * sumX
        if (abs(denom) < 1e-9) return 0.0
        val slope = (n * sumXY - sumX * sumY) / denom
        return if (slope.isFinite()) slope else 0.0
    }

    private fun buildSummary(
        grade: BenchmarkGrade,
        vSagMv: Double,
        ripplePct: Double,
        tempRisePerMin: Double,
        sustainedW: Double
    ): String = when {
        sustainedW < 2.0 -> "Extremely low power (<2W). Check adapter or replace cable."
        ripplePct > 18.0 -> "High current jitter (${"%.1f".format(ripplePct)}%). Possible flaky USB-C port or noisy brick."
        vSagMv > 120.0 -> "Noticeable voltage sag (±${"%.0f".format(vSagMv)} mV). Likely high-resistance or overly long cable."
        tempRisePerMin > 3.5 -> "Fast thermal climb (${"%.1f".format(tempRisePerMin)}°C/min). Monitor heat closely."
        grade == BenchmarkGrade.S -> "Reference-grade delivery with rock-solid voltage and minimal ripple."
        grade == BenchmarkGrade.A -> "Strong sustained wattage and clean signal regulation."
        grade == BenchmarkGrade.B -> "Reliable everyday cable; slight voltage drop under load."
        grade == BenchmarkGrade.C -> "Modest throughput or elevated ripple. Best as a backup."
        else -> "Poor signal/power integrity. Replace cable or power brick."
    }
}
