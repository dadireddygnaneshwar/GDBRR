package com.voltcraft.lab.hardware

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.voltcraft.lab.core.CellArchitecture
import com.voltcraft.lab.core.ChargingStatus
import com.voltcraft.lab.core.NormalizedSample
import com.voltcraft.lab.core.PluggedSource
import com.voltcraft.lab.core.RawHardwareSample
import com.voltcraft.lab.core.SleepCheckpoint
import com.voltcraft.lab.core.TelemetryNormalizer

/**
 * Reads Android BatteryManager HAL and PowerManager thermal headroom (API 30+),
 * normalizes OEM quirks via [TelemetryNormalizer], and builds zero-drain checkpoints.
 */
class HardwareTelemetryEngine(private val context: Context) {

    private val appContext = context.applicationContext
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val normalizer = TelemetryNormalizer()
    private val batteryIntentFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)

    fun readRawSample(): RawHardwareSample {
        val sticky = appContext.registerReceiver(null, batteryIntentFilter)
        val nowWall = System.currentTimeMillis()
        val elapsedMs = SystemClock.elapsedRealtime()

        val currentNow = safeIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentAvg = safeIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val chargeCounter = safeIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)

        val voltageMv = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tempDeciC = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val statusInt = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val pluggedInt = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val technology = sticky?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY).orEmpty()
        val healthCode = sticky?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
            ?: BatteryManager.BATTERY_HEALTH_GOOD

        val cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            sticky?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1
        } else {
            -1
        }

        val thermalHeadroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { powerManager.getThermalHeadroom(10) }.getOrDefault(Float.NaN)
        } else {
            Float.NaN
        }

        val status = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> ChargingStatus.CHARGING
            BatteryManager.BATTERY_STATUS_DISCHARGING -> ChargingStatus.DISCHARGING
            BatteryManager.BATTERY_STATUS_FULL -> ChargingStatus.FULL
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> ChargingStatus.NOT_CHARGING
            else -> ChargingStatus.UNKNOWN
        }

        val plugged = when (pluggedInt) {
            BatteryManager.BATTERY_PLUGGED_AC -> PluggedSource.AC
            BatteryManager.BATTERY_PLUGGED_USB -> PluggedSource.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> PluggedSource.WIRELESS
            BatteryManager.BATTERY_PLUGGED_DOCK -> PluggedSource.DOCK
            0 -> PluggedSource.NONE
            else -> PluggedSource.UNKNOWN
        }

        return RawHardwareSample(
            timestampMs = nowWall,
            elapsedRealtimeMs = elapsedMs,
            currentNowRaw = currentNow,
            currentAvgRaw = currentAvg,
            chargeCounterUah = chargeCounter,
            voltageMv = voltageMv,
            tempDeciC = tempDeciC,
            level = level,
            scale = scale,
            status = status,
            plugged = plugged,
            technology = technology,
            healthCode = healthCode,
            cycleCount = cycleCount,
            thermalHeadroom = thermalHeadroom
        )
    }

    fun readNormalized(
        architecture: CellArchitecture,
        customMultiplier: Double
    ): NormalizedSample {
        return normalizer.normalize(readRawSample(), architecture, customMultiplier)
    }

    fun isCurrentlyPluggedIn(): Boolean {
        val sticky = appContext.registerReceiver(null, batteryIntentFilter)
        val pluggedInt = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        return pluggedInt != 0
    }

    fun isScreenInteractive(): Boolean = powerManager.isInteractive

    fun captureCheckpoint(): SleepCheckpoint {
        val raw = readRawSample()
        val pct = if (raw.scale > 0 && raw.level >= 0) {
            ((raw.level * 100) / raw.scale).coerceIn(0, 100)
        } else {
            0
        }
        return SleepCheckpoint(
            wallTimeMs = raw.timestampMs,
            elapsedRealtimeMs = SystemClock.elapsedRealtime(),
            uptimeMillis = SystemClock.uptimeMillis(),
            chargeCounterUah = raw.chargeCounterUah,
            batteryLevel = pct,
            voltageMv = raw.voltageMv,
            tempDeciC = raw.tempDeciC
        )
    }

    private fun safeIntProperty(id: Int): Int {
        return runCatching { batteryManager.getIntProperty(id) }.getOrDefault(Int.MIN_VALUE)
    }

    companion object {
        fun healthLabel(healthCode: Int): String = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degraded"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over-Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
    }
}
