package com.voltcraft.lab.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Two-phase Lithium-ion CC/CV ETA predictor:
 * - Constant Current (0% -> 80%): uses rolling net charging current / wattage.
 * - Constant Voltage Taper (80% -> 100%): models exponential current decay I(s) = I_80 * e^(-k*(s-80))
 *   where k can be learned from historical charge curves on the specific phone.
 */
object CcCvEtaPredictor {

    const val CC_CV_KNEE_PERCENT = 80.0
    const val DEFAULT_TAPER_DECAY_K = 0.085 // ~5.5x taper from 80% to 100%
    const val SATURATION_CURRENT_MA = 60.0
    private const val CHARGE_EFFICIENCY = 0.94

    /**
     * Fits the exponential CV taper decay constant k from past session points >= 80% SoC.
     * Returns clamped k in [0.03, 0.22] or [DEFAULT_TAPER_DECAY_K] when insufficient data exists.
     */
    fun fitTaperDecayRate(points: List<ChargeSessionPoint>): Double {
        val cvPoints = points
            .filter { it.levelPercent >= CC_CV_KNEE_PERCENT && it.currentMa > SATURATION_CURRENT_MA }
            .sortedBy { it.levelPercent }

        if (cvPoints.size < 3) return DEFAULT_TAPER_DECAY_K

        val first = cvPoints.first()
        val last = cvPoints.last()
        val ds = (last.levelPercent - first.levelPercent).toDouble()
        if (ds < 5.0 || last.currentMa >= first.currentMa) return DEFAULT_TAPER_DECAY_K

        // Ordinary least-squares slope of ln(I) vs (s - 80)
        val n = cvPoints.size.toDouble()
        var sumX = 0.0
        var sumY = 0.0
        var sumXX = 0.0
        var sumXY = 0.0
        for (p in cvPoints) {
            val x = p.levelPercent - CC_CV_KNEE_PERCENT
            val y = ln(p.currentMa)
            sumX += x
            sumY += y
            sumXX += x * x
            sumXY += x * y
        }
        val denom = n * sumXX - sumX * sumX
        if (abs(denom) < 1e-6) return DEFAULT_TAPER_DECAY_K

        val slope = (n * sumXY - sumX * sumY) / denom
        val k = -slope
        return if (k.isFinite()) k.coerceIn(0.03, 0.22) else DEFAULT_TAPER_DECAY_K
    }

    /**
     * Predicts separate minutes to 80% and minutes to True 100%.
     */
    fun predict(
        levelPercent: Float,
        rollingCurrentMa: Double,
        capacityMah: Double,
        isCharging: Boolean,
        learnedTaperK: Double = DEFAULT_TAPER_DECAY_K
    ): EtaPrediction {
        val safeLevel = levelPercent.toDouble().coerceIn(0.0, 100.0)
        val safeCapMah = capacityMah.coerceIn(1000.0, 20_000.0)
        val remainingMah = safeCapMah * ((100.0 - safeLevel) / 100.0)

        if (!isCharging) {
            return EtaPrediction(
                minutesTo80 = null,
                minutesTo100 = null,
                phase = ChargePhase.DISCHARGING,
                estimatedRemainingMah = remainingMah
            )
        }

        if (safeLevel >= 99.9 && rollingCurrentMa < SATURATION_CURRENT_MA) {
            return EtaPrediction(
                minutesTo80 = 0,
                minutesTo100 = 0,
                phase = ChargePhase.COMPLETE,
                estimatedRemainingMah = 0.0
            )
        }

        val effCurrentMa = rollingCurrentMa.coerceAtLeast(100.0) * CHARGE_EFFICIENCY
        val k = learnedTaperK.coerceIn(0.03, 0.22)

        return if (safeLevel < CC_CV_KNEE_PERCENT) {
            val mahTo80 = safeCapMah * ((CC_CV_KNEE_PERCENT - safeLevel) / 100.0)
            val hoursTo80 = mahTo80 / effCurrentMa
            val minTo80 = (hoursTo80 * 60.0).roundToInt().coerceIn(1, 1440)

            // Integral over [80, 100] with I_80 estimated as capped current (typical CV knee <= 0.7C)
            val i80 = minOf(effCurrentMa, safeCapMah * 0.75).coerceAtLeast(250.0)
            val hoursCv = (safeCapMah / (100.0 * i80 * k)) * (exp(k * 20.0) - 1.0)
            val minTo100 = ((hoursTo80 + hoursCv) * 60.0).roundToInt().coerceIn(minTo80 + 1, 1440)

            EtaPrediction(
                minutesTo80 = minTo80,
                minutesTo100 = minTo100,
                phase = ChargePhase.CC_FAST,
                estimatedRemainingMah = remainingMah
            )
        } else {
            val phase = if (safeLevel >= 98.0 || rollingCurrentMa < 250.0) {
                ChargePhase.SATURATING
            } else {
                ChargePhase.CV_TAPER
            }

            // Reconstruct I_80 from current point inside the exponential CV tail: I(s) = I_80 * e^(-k*(s-80))
            val deltaAbove80 = safeLevel - CC_CV_KNEE_PERCENT
            val effectiveTailCurrent = maxOf(rollingCurrentMa * CHARGE_EFFICIENCY, SATURATION_CURRENT_MA)
            val hoursRemaining = if (safeLevel >= 99.5) {
                // Near 100% saturation tail
                (safeCapMah * 0.005 / effectiveTailCurrent).coerceIn(1.0 / 60.0, 0.5)
            } else {
                val i80Reconstructed = effectiveTailCurrent * exp(k * deltaAbove80)
                (safeCapMah / (100.0 * i80Reconstructed * k)) *
                    (exp(k * 20.0) - exp(k * deltaAbove80))
            }

            val minTo100 = (hoursRemaining * 60.0).roundToInt().coerceIn(1, 360)
            EtaPrediction(
                minutesTo80 = 0,
                minutesTo100 = minTo100,
                phase = phase,
                estimatedRemainingMah = remainingMah
            )
        }
    }
}
