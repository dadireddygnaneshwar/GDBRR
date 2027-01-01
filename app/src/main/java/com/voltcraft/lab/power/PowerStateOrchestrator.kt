package com.voltcraft.lab.power

import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.voltcraft.lab.data.BatteryRepository
import com.voltcraft.lab.hardware.HardwareTelemetryEngine

enum class PowerEngineState {
    STATE_A_DEEP_SLEEP,
    STATE_B_UNPLUGGED_AWAKE,
    STATE_C_CHARGING_MONITOR,
    STATE_D_FOREGROUND_APP
}

/**
 * Coordinates the strict 4-state Zero-Drain Power Architecture:
 * - State A (Unplugged & Screen Off): 0.0% CPU, no service, no timers.
 * - State B (Unplugged & Screen On, app closed): no polling, optional screen-on-only HUD.
 * - State C (Plugged In): ChargingMonitorService (specialUse FGS) with safe Android 12-16 fallback.
 * - State D (App Open): ViewModel samples at 1-2 Hz strictly during Lifecycle.State.STARTED.
 */
class PowerStateOrchestrator(
    private val context: Context,
    private val telemetryEngine: HardwareTelemetryEngine,
    private val repository: BatteryRepository,
    val checkpointManager: ScreenCheckpointManager,
    val alarmController: SafetyAlarmController,
    val floatingHud: FloatingHudOverlay
) {
    private val appContext = context.applicationContext

    fun currentState(isAppInForeground: Boolean): PowerEngineState {
        return when {
            telemetryEngine.isCurrentlyPluggedIn() -> PowerEngineState.STATE_C_CHARGING_MONITOR
            isAppInForeground -> PowerEngineState.STATE_D_FOREGROUND_APP
            telemetryEngine.isScreenInteractive() -> PowerEngineState.STATE_B_UNPLUGGED_AWAKE
            else -> PowerEngineState.STATE_A_DEEP_SLEEP
        }
    }

    fun onPowerConnected() {
        checkpointManager.clearActiveCheckpoints()
        alarmController.resetSessionFlags()
        startChargingServiceSafely()
    }

    fun onPowerDisconnected() {
        val intent = Intent(appContext, ChargingMonitorService::class.java).apply {
            action = ChargingMonitorService.ACTION_STOP_DISCONNECTED
        }
        runCatching { appContext.startService(intent) }
        repository.setFgsFallbackActive(false)
    }

    fun startChargingServiceSafely() {
        val intent = Intent(appContext, ChargingMonitorService::class.java).apply {
            action = ChargingMonitorService.ACTION_START_CHARGING
        }
        try {
            ContextCompat.startForegroundService(appContext, intent)
            repository.setFgsFallbackActive(false)
        } catch (e: Exception) {
            // Gracefully handle ForegroundServiceStartNotAllowedException on Android 12-16
            // when battery optimization exemption hasn't been granted yet.
            val isNotAllowed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            if (isNotAllowed || e is IllegalStateException || e is SecurityException) {
                repository.setFgsFallbackActive(true)
                val level = telemetryEngine.readRawSample().level.coerceIn(0, 100)
                alarmController.postFgsFallbackNotification(level)
            }
        }
    }

    fun syncFloatingHud(enabled: Boolean) {
        if (enabled && floatingHud.canDrawOverlays()) {
            floatingHud.show()
        } else {
            floatingHud.hide()
        }
    }
}
