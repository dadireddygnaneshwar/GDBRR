package com.voltcraft.lab.power

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.voltcraft.lab.core.SleepDeltaCalculator
import com.voltcraft.lab.data.db.AppDrainEntity
import com.voltcraft.lab.data.db.ScreenSessionEntity
import com.voltcraft.lab.data.db.SleepSessionEntity
import com.voltcraft.lab.data.db.VoltCraftDatabase
import com.voltcraft.lab.data.prefs.SettingsStore
import com.voltcraft.lab.hardware.HardwareTelemetryEngine
import com.voltcraft.lab.hardware.UsageAttributionReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Interrupt-driven Deep Sleep & Screen-On tracker (States A & B).
 * Uses zero timers, zero polling loops, zero services, and zero wakelocks.
 * - On ACTION_SCREEN_OFF: finalizes ScreenOn window (with one-shot UsageStats attribution if granted)
 *   and saves a single SleepCheckpoint row.
 * - On ACTION_SCREEN_ON: computes exact Deep Sleep %, Awake/Wakelock %, and drain rate instantly
 *   from hardware deltas and saves a ScreenOnCheckpoint.
 */
class ScreenCheckpointManager(
    private val context: Context,
    private val telemetryEngine: HardwareTelemetryEngine,
    private val db: VoltCraftDatabase,
    private val settingsStore: SettingsStore
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.IO)
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> handleScreenOff()
                Intent.ACTION_SCREEN_ON -> handleScreenOn()
            }
        }
    }

    fun register() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        runCatching {
            appContext.registerReceiver(receiver, filter)
            registered = true
        }
        // Seed initial checkpoint if currently awake & unplugged
        scope.launch {
            if (!telemetryEngine.isCurrentlyPluggedIn() &&
                telemetryEngine.isScreenInteractive() &&
                settingsStore.loadScreenOnCheckpoint() == null
            ) {
                settingsStore.saveScreenOnCheckpoint(telemetryEngine.captureCheckpoint())
            }
        }
    }

    fun unregister() {
        if (!registered) return
        runCatching { appContext.unregisterReceiver(receiver) }
        registered = false
    }

    fun clearActiveCheckpoints() {
        scope.launch {
            settingsStore.saveSleepCheckpoint(null)
            settingsStore.saveScreenOnCheckpoint(null)
        }
    }

    private fun handleScreenOff() {
        val nowCp = telemetryEngine.captureCheckpoint()
        val isPlugged = telemetryEngine.isCurrentlyPluggedIn()
        scope.launch {
            val prefs = settingsStore.getSettings()
            val screenStart = settingsStore.loadScreenOnCheckpoint()
            settingsStore.saveScreenOnCheckpoint(null)

            // Finalize State B Screen-On window when unplugged
            if (!isPlugged && screenStart != null) {
                val delta = SleepDeltaCalculator.compute(
                    start = screenStart,
                    end = nowCp,
                    fallbackDesignCapacityMah = prefs.designCapacityMah.toDouble()
                )
                if (delta.isValid && delta.totalOffMs >= 15_000L) {
                    val screenSessionId = db.dao().insertScreenSession(
                        ScreenSessionEntity(
                            startWallMs = delta.startWallMs,
                            endWallMs = delta.endWallMs,
                            durationMs = delta.totalOffMs,
                            drainMah = delta.drainMah,
                            drainPercent = delta.drainPercent,
                            mahPerHour = delta.mahPerHour,
                            percentPerHour = delta.percentPerHour
                        )
                    )
                    // One-shot UsageStatsManager query (ONLY if optional permission granted)
                    val usageWindows = UsageAttributionReader.queryWindow(
                        appContext,
                        delta.startWallMs,
                        delta.endWallMs
                    )
                    val attributions = SleepDeltaCalculator.attributeScreenOnDrain(
                        delta.drainMah,
                        usageWindows
                    )
                    if (attributions.isNotEmpty()) {
                        db.dao().insertAppDrains(
                            attributions.map {
                                AppDrainEntity(
                                    screenSessionId = screenSessionId,
                                    packageName = it.packageName,
                                    appLabel = it.appLabel,
                                    foregroundTimeMs = it.foregroundTimeMs,
                                    sharePercent = it.sharePercent,
                                    estimatedMah = it.estimatedMah,
                                    mahPerHour = it.mahPerHour
                                )
                            }
                        )
                    }
                    db.dao().pruneScreenSessions(120)
                }
            }

            // Enter State A: persist single SleepCheckpoint (0.0% CPU while screen off)
            if (!isPlugged) {
                settingsStore.saveSleepCheckpoint(nowCp)
            } else {
                settingsStore.saveSleepCheckpoint(null)
            }
        }
    }

    private fun handleScreenOn() {
        val nowCp = telemetryEngine.captureCheckpoint()
        val isPlugged = telemetryEngine.isCurrentlyPluggedIn()
        scope.launch {
            val prefs = settingsStore.getSettings()
            val sleepStart = settingsStore.loadSleepCheckpoint()
            settingsStore.saveSleepCheckpoint(null)

            // Exit State A: compute exact Deep Sleep % & wakelock awake % from hardware deltas
            if (!isPlugged && sleepStart != null) {
                val delta = SleepDeltaCalculator.compute(
                    start = sleepStart,
                    end = nowCp,
                    fallbackDesignCapacityMah = prefs.designCapacityMah.toDouble()
                )
                if (delta.isValid && delta.totalOffMs >= 30_000L) {
                    db.dao().insertSleepSession(
                        SleepSessionEntity(
                            startWallMs = delta.startWallMs,
                            endWallMs = delta.endWallMs,
                            totalOffMs = delta.totalOffMs,
                            awakeMs = delta.awakeMs,
                            deepSleepMs = delta.deepSleepMs,
                            deepSleepPercent = delta.deepSleepPercent,
                            drainMah = delta.drainMah,
                            drainPercent = delta.drainPercent,
                            mahPerHour = delta.mahPerHour,
                            percentPerHour = delta.percentPerHour
                        )
                    )
                    db.dao().pruneSleepSessions(120)
                }
            }

            // Enter State B if unplugged
            if (!isPlugged) {
                settingsStore.saveScreenOnCheckpoint(nowCp)
            }
        }
    }
}
