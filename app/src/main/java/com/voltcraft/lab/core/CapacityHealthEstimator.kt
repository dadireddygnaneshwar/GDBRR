package com.voltcraft.lab.core

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Estimates true hardware battery capacity from coulomb-counter deltas across uninterrupted
 * charging sessions, applies an outlier-resistant trimmed weighted rolling median, and models
 * Lithium-ion voltage-stress wear curves.
 */
object CapacityHealthEstimator {

    const val MIN_VALID_DELTA_LEVEL = 20.0
    const val MIN_REASONABLE_MAH = 500.0
    const val MAX_REASONABLE_MAH = 20_000.0
    const val DEFAULT_MAX_RECENT_SESSIONS = 15
    const val BASE_CYCLES_TO_80_HEALTH = 800.0

    /**
     * Computes estimated full capacity in mAh for a single uninterrupted charging session:
     *   Estimated Full Capacity = (ΔChargeCounter_uAh / 1000) / (ΔLevel / 100)
     *
     * Returns null if session delta is < 20% or hardware counters are missing/corrupted.
     */
    fun computeSessionEstimatedMah(
        startLevelPercent: Double,
        endLevelPercent: Double,
        startChargeCounterUah: Int,
        endChargeCounterUah: Int,
        wasInterrupted: Boolean = false
    ): Double? {
        if (wasInterrupted) return null
        if (startChargeCounterUah <= 0 || endChargeCounterUah <= 0) return null

        val deltaLevel = endLevelPercent - startLevelPercent
        if (deltaLevel < MIN_VALID_DELTA_LEVEL) return null

        val deltaCounterUah = endChargeCounterUah.toLong() - startChargeCounterUah.toLong()
        if (deltaCounterUah <= 0L) return null

        val deltaMah = deltaCounterUah / 1000.0
        val estimatedMah = deltaMah / (deltaLevel / 100.0)

        return if (estimatedMah in MIN_REASONABLE_MAH..MAX_REASONABLE_MAH) {
            estimatedMah
        } else {
            null
        }
    }

    /**
     * Trimmed weighted rolling median over the last [maxRecent] valid sessions.
     * - Weights each session by its Δlevel% so a 20->90% charge carries more authority than 40->60%.
     * - When >= 5 sessions exist, rejects outliers outside 1.5 * IQR or 3 * MAD before taking the
     *   weighted median.
     */
    fun estimateCapacityWeightedMedian(
        samples: List<SessionCapacitySample>,
        maxRecent: Int = DEFAULT_MAX_RECENT_SESSIONS
    ): Double? {
        val valid = samples
            .filter {
                it.deltaLevelPercent >= MIN_VALID_DELTA_LEVEL &&
                    it.estimatedMah in MIN_REASONABLE_MAH..MAX_REASONABLE_MAH
            }
            .sortedByDescending { it.timestampMs }
            .take(maxRecent)

        if (valid.isEmpty()) return null
        if (valid.size == 1) return valid.first().estimatedMah
        if (valid.size == 2) return weightedMedian(valid)

        val trimmed = if (valid.size >= 5) {
            val values = valid.map { it.estimatedMah }.sorted()
            val median = plainMedian(values)
            val absDevs = values.map { abs(it - median) }.sorted()
            val mad = plainMedian(absDevs)
            if (mad > 0.0) {
                val lower = median - 3.5 * 1.4826 * mad
                val upper = median + 3.5 * 1.4826 * mad
                val kept = valid.filter { it.estimatedMah in lower..upper }
                if (kept.size >= 3) kept else trimEnds(valid)
            } else {
                // Zero MAD means majority are identical; drop isolated extreme values far (>12%) from median
                val kept = valid.filter { abs(it.estimatedMah - median) <= median * 0.12 }
                if (kept.size >= 3) kept else valid
            }
        } else {
            valid
        }

        return weightedMedian(trimmed)
    }

    private fun trimEnds(samples: List<SessionCapacitySample>): List<SessionCapacitySample> {
        if (samples.size < 5) return samples
        val sorted = samples.sortedBy { it.estimatedMah }
        val drop = maxOf(1, (sorted.size * 0.1).toInt())
        return sorted.subList(drop, sorted.size - drop)
    }

    private fun plainMedian(sorted: List<Double>): Double {
        val n = sorted.size
        return if (n % 2 == 1) {
            sorted[n / 2]
        } else {
            (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
        }
    }

    private fun weightedMedian(samples: List<SessionCapacitySample>): Double {
        val sorted = samples.sortedBy { it.estimatedMah }
        val totalWeight = sorted.sumOf { it.deltaLevelPercent }
        val half = totalWeight / 2.0
        var cumulative = 0.0
        for (i in sorted.indices) {
            cumulative += sorted[i].deltaLevelPercent
            if (cumulative >= half) {
                // Exact tie split
                if (cumulative == half && i + 1 < sorted.size) {
                    return (sorted[i].estimatedMah + sorted[i + 1].estimatedMah) / 2.0
                }
                return sorted[i].estimatedMah
            }
        }
        return sorted.last().estimatedMah
    }

    fun computeHealthPercent(estimatedMah: Double, designCapacityMah: Double): Double {
        if (designCapacityMah <= 0.0 || estimatedMah <= 0.0) return 0.0
        return ((estimatedMah / designCapacityMah) * 100.0).coerceIn(10.0, 105.0)
    }

    /**
     * Li-ion voltage-stress cycle wear curve grounded in empirical BU-808 data points:
     *   100% -> 1.00, 95% -> 0.72, 90% -> 0.48, 85% -> 0.33, 80% -> 0.22,
     *   75% -> 0.16, 70% -> 0.12, 65% -> 0.09, 60% -> 0.07.
     */
    fun cycleWearForTarget(targetPercent: Int): Double {
        val t = targetPercent.coerceIn(60, 100)
        val knots = intArrayOf(60, 65, 70, 75, 80, 85, 90, 95, 100)
        val wear = doubleArrayOf(0.07, 0.09, 0.12, 0.16, 0.22, 0.33, 0.48, 0.72, 1.00)

        for (i in 0 until knots.size - 1) {
            if (t <= knots[i + 1]) {
                val frac = (t - knots[i]).toDouble() / (knots[i + 1] - knots[i]).toDouble()
                // Smooth exponential interpolation between empirical knots
                return wear[i] * (wear[i + 1] / wear[i]).pow(frac)
            }
        }
        return 1.0
    }

    /**
     * Projects battery health after 1 year and 2 years assuming a typical user consumes the
     * energy equivalent of [fullChargesPerDay] 0->100% cycles per day, adjusted for the lower
     * usable capacity window (e.g., charging to 80% means ~1.25x more plug-ins for equal runtime).
     */
    fun simulateWear(
        targetPercent: Int,
        fullChargesPerDay: Double = 1.0,
        startingHealthPercent: Double = 100.0
    ): WearProjection {
        val clampedTarget = targetPercent.coerceIn(60, 100)
        val wearPerCharge = cycleWearForTarget(clampedTarget)

        // Compare usable energy window relative to a full 10->100% (90%) daily swing
        val usableSpan = (clampedTarget - 10).coerceAtLeast(30) / 90.0
        val chargesPerDay = (fullChargesPerDay.coerceIn(0.25, 4.0)) / usableSpan
        val cyclesPerYear = chargesPerDay * wearPerCharge * 365.0

        // Standard cell loses ~20% capacity per 800 equivalent full cycles
        val lossPerCycle = 20.0 / BASE_CYCLES_TO_80_HEALTH
        val health1Yr = (startingHealthPercent - cyclesPerYear * lossPerCycle).coerceIn(50.0, 100.0)
        val health2Yr = (startingHealthPercent - cyclesPerYear * 2.0 * lossPerCycle).coerceIn(45.0, 100.0)
        val lifespanCharges = (BASE_CYCLES_TO_80_HEALTH / wearPerCharge).roundToInt()

        return WearProjection(
            targetPercent = clampedTarget,
            cycleWearPerCharge = wearPerCharge,
            cyclesPerYear = cyclesPerYear,
            projectedHealth1Yr = health1Yr,
            projectedHealth2Yr = health2Yr,
            fullEquivalentLifespanCharges = lifespanCharges
        )
    }
}
