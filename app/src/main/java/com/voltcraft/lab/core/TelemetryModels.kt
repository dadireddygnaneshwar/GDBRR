package com.voltcraft.lab.core

enum class CellArchitecture(val label: String, val defaultMultiplier: Double) {
    SINGLE_CELL_1S("Single-Cell 1S", 1.0),
    DUAL_CELL_2S("Dual-Cell 2S (2× W)", 2.0),
    CUSTOM("Custom Multiplier", 1.0)
}

enum class ChargingStatus {
    CHARGING,
    DISCHARGING,
    FULL,
    NOT_CHARGING,
    UNKNOWN
}

enum class PluggedSource(val label: String) {
    NONE("Battery"),
    AC("AC Fast"),
    USB("USB"),
    WIRELESS("Wireless"),
    DOCK("Dock"),
    UNKNOWN("External")
}

data class RawHardwareSample(
    val timestampMs: Long,
    val elapsedRealtimeMs: Long,
    val currentNowRaw: Int,
    val currentAvgRaw: Int,
    val chargeCounterUah: Int,
    val voltageMv: Int,
    val tempDeciC: Int,
    val level: Int,
    val scale: Int,
    val status: ChargingStatus,
    val plugged: PluggedSource,
    val technology: String = "Li-ion",
    val healthCode: Int = 2, // BatteryManager.BATTERY_HEALTH_GOOD
    val cycleCount: Int = -1,
    val thermalHeadroom: Float = Float.NaN
)

data class NormalizedSample(
    val timestampMs: Long,
    val elapsedRealtimeMs: Long,
    val currentMa: Double,
    val currentAvgMa: Double,
    val voltageMv: Int,
    val effectivePowerMultiplier: Double,
    val powerWatts: Double,
    val powerMw: Double,
    val tempC: Double,
    val levelPercent: Float,
    val chargeCounterUah: Int,
    val status: ChargingStatus,
    val plugged: PluggedSource,
    val technology: String,
    val healthCode: Int,
    val cycleCount: Int,
    val thermalHeadroom: Float,
    val detectedUnitIsMicroAmps: Boolean,
    val invertedPolarity: Boolean
) {
    val isPluggedIn: Boolean
        get() = plugged != PluggedSource.NONE
}

data class SleepCheckpoint(
    val wallTimeMs: Long,
    val elapsedRealtimeMs: Long,
    val uptimeMillis: Long,
    val chargeCounterUah: Int,
    val batteryLevel: Int,
    val voltageMv: Int,
    val tempDeciC: Int
)

data class SleepDeltaResult(
    val startWallMs: Long,
    val endWallMs: Long,
    val totalOffMs: Long,
    val awakeMs: Long,
    val deepSleepMs: Long,
    val deepSleepPercent: Double,
    val awakePercent: Double,
    val drainMah: Double,
    val drainPercent: Double,
    val mahPerHour: Double,
    val percentPerHour: Double,
    val isValid: Boolean
)

data class AppUsageWindow(
    val packageName: String,
    val appLabel: String,
    val foregroundTimeMs: Long
)

data class AppDrainAttribution(
    val packageName: String,
    val appLabel: String,
    val foregroundTimeMs: Long,
    val sharePercent: Double,
    val estimatedMah: Double,
    val mahPerHour: Double
)

data class ChargeSessionPoint(
    val elapsedSec: Long,
    val levelPercent: Float,
    val powerWatts: Double,
    val currentMa: Double,
    val voltageMv: Int,
    val tempC: Double,
    val chargeCounterUah: Int = -1
)

enum class DiagnosticMarkerType(val title: String) {
    PEAK_POWER("Peak Power"),
    THERMAL_THROTTLE_CLIFF("Thermal Throttle Cliff"),
    CC_CV_KNEE("CC-to-CV Taper Knee"),
    TRUE_SATURATION("True Saturation")
}

data class DiagnosticMarker(
    val type: DiagnosticMarkerType,
    val elapsedSec: Long,
    val levelPercent: Float,
    val powerWatts: Double,
    val tempC: Double,
    val detail: String
)

enum class BenchmarkGrade(val label: String) {
    S("S"),
    A("A"),
    B("B"),
    C("C"),
    REPLACE("Replace Cable")
}

data class CableBenchmarkReport(
    val peakWatts: Double,
    val sustainedAvgWatts: Double,
    val voltageSagStdDevMv: Double,
    val currentRippleIndex: Double,
    val thermalRiseDegPerMin: Double,
    val avgTempC: Double,
    val maxTempC: Double,
    val sampleCount: Int,
    val durationSec: Long,
    val score: Int,
    val grade: BenchmarkGrade,
    val summary: String
)

data class WearProjection(
    val targetPercent: Int,
    val cycleWearPerCharge: Double,
    val cyclesPerYear: Double,
    val projectedHealth1Yr: Double,
    val projectedHealth2Yr: Double,
    val fullEquivalentLifespanCharges: Int
)

enum class ChargePhase(val label: String) {
    CC_FAST("CC Fast"),
    CV_TAPER("CV Taper"),
    SATURATING("Saturating"),
    COMPLETE("Full"),
    DISCHARGING("Discharging")
}

data class EtaPrediction(
    val minutesTo80: Int?,
    val minutesTo100: Int?,
    val phase: ChargePhase,
    val estimatedRemainingMah: Double
)

data class SessionCapacitySample(
    val sessionId: Long,
    val timestampMs: Long,
    val deltaLevelPercent: Double,
    val estimatedMah: Double
)
