package com.voltcraft.lab.core

import kotlin.math.abs

/**
 * Handles Android OEM BatteryManager HAL quirks:
 * 1) Auto-scales microamps (µA) vs milliamps (mA) with sticky hysteresis so trickle currents
 *    near 100% saturation (e.g., 12,000 µA = 12 mA) aren't misread as 12,000 mA.
 * 2) Auto-detects sign polarity using EXTRA_STATUS (CHARGING vs DISCHARGING) as ground truth
 *    so charging is always +mA/+W and discharging is always -mA/-W.
 * 3) Applies 1S / 2S / custom dual-cell multiplier for 65W-150W fast-charge phones.
 */
class TelemetryNormalizer(
    initialAssumeMicroAmps: Boolean? = null,
    initialInvertedPolarity: Boolean? = null
) {
    private var stickyMicroAmps: Boolean? = initialAssumeMicroAmps
    private var stickyInvertedPolarity: Boolean? = initialInvertedPolarity

    val isMicroAmpsDetected: Boolean?
        get() = stickyMicroAmps

    val isPolarityInverted: Boolean?
        get() = stickyInvertedPolarity

    fun reset() {
        stickyMicroAmps = null
        stickyInvertedPolarity = null
    }

    fun normalize(
        raw: RawHardwareSample,
        architecture: CellArchitecture = CellArchitecture.SINGLE_CELL_1S,
        customMultiplier: Double = 1.0
    ): NormalizedSample {
        val currentNowValid = raw.currentNowRaw != Int.MIN_VALUE && raw.currentNowRaw != Int.MAX_VALUE
        val currentAvgValid = raw.currentAvgRaw != Int.MIN_VALUE && raw.currentAvgRaw != Int.MAX_VALUE

        val rawNow = if (currentNowValid) raw.currentNowRaw else 0
        val rawAvg = if (currentAvgValid) raw.currentAvgRaw else rawNow

        val absNow = abs(rawNow.toLong())
        val absAvg = abs(rawAvg.toLong())
        val maxAbs = maxOf(absNow, absAvg)

        // Sticky µA/mA detection: Android spec says µA, many OEMs report mA.
        val isMicroAmps = when {
            maxAbs > MICRO_AMP_THRESHOLD -> {
                stickyMicroAmps = true
                true
            }
            stickyMicroAmps != null -> stickyMicroAmps!!
            // Small phones rarely draw > 10,000 mA; values between 10,000 and 15,000 could be µA trickle,
            // while values <= 10,000 without prior history default cautiously to mA unless later disproven.
            else -> false
        }

        val scaleDivisor = if (isMicroAmps) 1000.0 else 1.0
        val scaledNowMag = absNow / scaleDivisor
        val scaledAvgMag = absAvg / scaleDivisor

        val rawSign = when {
            rawNow > 0 -> 1
            rawNow < 0 -> -1
            rawAvg > 0 -> 1
            rawAvg < 0 -> -1
            else -> 0
        }

        // Update sticky polarity detection whenever we have a clear ground-truth status and non-zero reading
        if (rawSign != 0 && scaledNowMag >= POLARITY_LEARNING_FLOOR_MA) {
            when (raw.status) {
                ChargingStatus.CHARGING -> stickyInvertedPolarity = (rawSign < 0)
                ChargingStatus.DISCHARGING -> stickyInvertedPolarity = (rawSign > 0)
                else -> Unit
            }
        }

        val inverted = stickyInvertedPolarity ?: false

        // Ground-truth polarity normalization
        val signedNowMa = when (raw.status) {
            ChargingStatus.CHARGING -> +scaledNowMag
            ChargingStatus.DISCHARGING -> -scaledNowMag
            ChargingStatus.FULL, ChargingStatus.NOT_CHARGING -> {
                val effectiveSign = if (inverted) -rawSign else rawSign
                scaledNowMag * effectiveSign
            }
            ChargingStatus.UNKNOWN -> {
                val effectiveSign = if (inverted) -rawSign else rawSign
                scaledNowMag * effectiveSign
            }
        }

        val signedAvgMa = when (raw.status) {
            ChargingStatus.CHARGING -> +scaledAvgMag
            ChargingStatus.DISCHARGING -> -scaledAvgMag
            else -> {
                val avgSign = when {
                    rawAvg > 0 -> 1
                    rawAvg < 0 -> -1
                    else -> 0
                }
                val effectiveSign = if (inverted) -avgSign else avgSign
                scaledAvgMag * effectiveSign
            }
        }

        val multiplier = when (architecture) {
            CellArchitecture.SINGLE_CELL_1S -> 1.0
            CellArchitecture.DUAL_CELL_2S -> 2.0
            CellArchitecture.CUSTOM -> customMultiplier.coerceIn(0.5, 4.0)
        }

        val sanitizedVoltageMv = raw.voltageMv.coerceIn(0, 20_000)
        val powerWatts = (sanitizedVoltageMv / 1000.0) * (signedNowMa / 1000.0) * multiplier
        val powerMw = powerWatts * 1000.0

        val levelPercent = if (raw.scale > 0 && raw.level >= 0) {
            ((raw.level.toFloat() / raw.scale.toFloat()) * 100f).coerceIn(0f, 100f)
        } else {
            0f
        }

        val sanitizedCounter = if (raw.chargeCounterUah > 0 && raw.chargeCounterUah != Int.MAX_VALUE) {
            raw.chargeCounterUah
        } else {
            -1
        }

        return NormalizedSample(
            timestampMs = raw.timestampMs,
            elapsedRealtimeMs = raw.elapsedRealtimeMs,
            currentMa = signedNowMa,
            currentAvgMa = signedAvgMa,
            voltageMv = sanitizedVoltageMv,
            effectivePowerMultiplier = multiplier,
            powerWatts = powerWatts,
            powerMw = powerMw,
            tempC = raw.tempDeciC / 10.0,
            levelPercent = levelPercent,
            chargeCounterUah = sanitizedCounter,
            status = raw.status,
            plugged = raw.plugged,
            technology = raw.technology.ifBlank { "Li-ion" },
            healthCode = raw.healthCode,
            cycleCount = if (raw.cycleCount >= 0) raw.cycleCount else -1,
            thermalHeadroom = raw.thermalHeadroom,
            detectedUnitIsMicroAmps = isMicroAmps,
            invertedPolarity = inverted
        )
    }

    companion object {
        /** Threshold above which a raw integer reading must be microamps rather than milliamps. */
        const val MICRO_AMP_THRESHOLD = 15_000L
        /** Ignore tiny noise around zero when learning sticky polarity. */
        const val POLARITY_LEARNING_FLOOR_MA = 5.0
    }
}
