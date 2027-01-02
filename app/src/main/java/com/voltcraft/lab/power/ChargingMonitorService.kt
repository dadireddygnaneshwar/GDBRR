package com.voltcraft.lab.power

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.voltcraft.lab.MainActivity
import com.voltcraft.lab.R
import com.voltcraft.lab.VoltCraftApp
import com.voltcraft.lab.core.CapacityHealthEstimator
import com.voltcraft.lab.core.CcCvEtaPredictor
import com.voltcraft.lab.core.ChargeSessionPoint
import com.voltcraft.lab.core.FloatRingBuffer
import com.voltcraft.lab.core.NormalizedSample
import com.voltcraft.lab.data.db.ChargePointEntity
import com.voltcraft.lab.data.db.ChargeSessionEntity
import com.voltcraft.lab.data.prefs.WidgetSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * State C Foreground Service (specialUse) — runs STRICTLY while plugged in.
 * Samples BatteryManager at 1 Hz into a fixed primitive ring buffer, flushes batches to Room WAL
 * every 15 seconds, triggers safety alarms, and terminates immediately on ACTION_POWER_DISCONNECTED.
 */
class ChargingMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var samplingJob: Job? = null
    private var isStopping = false

    private val wattsRing = FloatRingBuffer(60)
    private val tempRing = FloatRingBuffer(60)
    private val pendingPoints = ArrayList<ChargePointEntity>(20)
    private val sessionCurveSummary = ArrayList<ChargeSessionPoint>(240)

    private var sessionId = 0L
    private var sessionStartWallMs = 0L
    private var sessionStartLevel = 0f
    private var sessionStartCounterUah = -1
    private var peakWatts = 0.0
    private var sumWatts = 0.0
    private var maxTempC = 0.0
    private var sumTempC = 0.0
    private var sampleCount = 0
    private var lastLevel = 0f
    private var lastCounterUah = -1
    private var pluggedSourceLabel = "AC"
    private var cableName = ""
    private var isTrueSaturated = false
    private var disconnectReceiverRegistered = false
    private var lastWidgetPushLevel = -1
    private var lastWidgetPushSec = -999L

    private val app by lazy { application as VoltCraftApp }

    private val disconnectReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_POWER_DISCONNECTED) {
                finalizeAndStop(wasDisconnected = true)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_DISCONNECTED -> {
                finalizeAndStop(wasDisconnected = true)
                return START_NOT_STICKY
            }
        }

        if (!app.telemetryEngine.isCurrentlyPluggedIn()) {
            stopCleanly()
            return START_NOT_STICKY
        }

        app.alarmController.ensureChannels()
        startInForeground(levelPct = app.telemetryEngine.readRawSample().level.coerceIn(0, 100), watts = 0.0, tempC = 0.0)
        registerDisconnectReceiver()

        if (samplingJob?.isActive != true) {
            startSamplingLoop()
        }
        return START_NOT_STICKY
    }

    private fun startInForeground(levelPct: Int, watts: Double, tempC: Double) {
        val notification = buildNotification(levelPct, watts, tempC)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, SafetyAlarmController.NOTIF_MONITOR, notification, fgsType)
    }

    private fun buildNotification(levelPct: Int, watts: Double, tempC: Double) =
        NotificationCompat.Builder(this, SafetyAlarmController.CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_stat_voltcraft)
            .setContentTitle("Charging · $levelPct% · ${"%.1f".format(watts)} W")
            .setContentText("Temp ${"%.1f".format(tempC)}°C · Stops automatically when unplugged")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    1,
                    Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    private fun registerDisconnectReceiver() {
        if (disconnectReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_POWER_DISCONNECTED)
        runCatching {
            registerReceiver(disconnectReceiver, filter)
            disconnectReceiverRegistered = true
        }
    }

    private fun startSamplingLoop() {
        samplingJob = serviceScope.launch {
            val prefs0 = app.settingsStore.getSettings()
            val first = app.telemetryEngine.readNormalized(prefs0.cellArchitecture, prefs0.customMultiplier)
            sessionStartWallMs = first.timestampMs
            sessionStartLevel = first.levelPercent
            sessionStartCounterUah = first.chargeCounterUah
            lastLevel = first.levelPercent
            lastCounterUah = first.chargeCounterUah
            pluggedSourceLabel = first.plugged.label
            cableName = prefs0.activeCableProfileName.ifBlank { "Default Gear" }
            maxTempC = first.tempC
            app.alarmController.resetSessionFlags()

            sessionId = app.repository.startChargeSession(
                ChargeSessionEntity(
                    startWallMs = sessionStartWallMs,
                    endWallMs = sessionStartWallMs,
                    startLevel = sessionStartLevel,
                    endLevel = sessionStartLevel,
                    startCounterUah = sessionStartCounterUah,
                    endCounterUah = sessionStartCounterUah,
                    peakWatts = 0.0,
                    avgWatts = 0.0,
                    maxTempC = maxTempC,
                    avgTempC = maxTempC,
                    pluggedSource = pluggedSourceLabel,
                    cableProfileName = cableName,
                    estimatedCapacityMah = null,
                    wasInterrupted = false,
                    isTrueSaturated = false,
                    taperDecayK = prefs0.learnedTaperK
                )
            )

            var elapsedSec = 0L
            while (isActive && !isStopping) {
                val prefs = app.settingsStore.getSettings()
                val sample = app.telemetryEngine.readNormalized(prefs.cellArchitecture, prefs.customMultiplier)

                if (!sample.isPluggedIn) {
                    finalizeAndStop(wasDisconnected = true)
                    break
                }

                recordSample(sample, elapsedSec, prefs)

                // Flush to SQLite WAL every 15 seconds (compressed 1-point-per-5s for long curves > 5m, 1Hz early)
                if (elapsedSec % 15L == 0L && pendingPoints.isNotEmpty()) {
                    val batch = pendingPoints.toList()
                    pendingPoints.clear()
                    app.repository.flushChargePoints(batch)
                }

                // Update ongoing notification every 5s
                if (elapsedSec % 5L == 0L) {
                    runCatching {
                        val nm = NotificationManagerCompat.from(this@ChargingMonitorService)
                        if (nm.areNotificationsEnabled()) {
                            nm.notify(
                                SafetyAlarmController.NOTIF_MONITOR,
                                buildNotification(sample.levelPercent.toInt(), sample.powerWatts, sample.tempC)
                            )
                        }
                    }
                }

                // Throttled widget push (every 30s or >=1% jump)
                val levelInt = sample.levelPercent.toInt()
                if (levelInt != lastWidgetPushLevel || elapsedSec - lastWidgetPushSec >= 30L) {
                    lastWidgetPushLevel = levelInt
                    lastWidgetPushSec = elapsedSec
                    val estCap = app.repository.getEstimatedCapacitySnapshot()
                    val health = estCap?.let {
                        CapacityHealthEstimator.computeHealthPercent(it, prefs.designCapacityMah.toDouble()).toFloat()
                    } ?: 0f
                    val snap = WidgetSnapshot(
                        levelPercent = levelInt,
                        powerWatts = sample.powerWatts.toFloat(),
                        tempC = sample.tempC.toFloat(),
                        healthPercent = health,
                        isCharging = true
                    )
                    app.settingsStore.saveWidgetSnapshot(snap)
                    VoltCraftWidgetProvider.pushSnapshot(this@ChargingMonitorService, snap)
                }

                elapsedSec++
                delay(1_000L)
            }
        }
    }

    private fun recordSample(
        sample: NormalizedSample,
        elapsedSec: Long,
        prefs: com.voltcraft.lab.data.prefs.VoltCraftSettings
    ) {
        val posWatts = sample.powerWatts.coerceAtLeast(0.0)
        wattsRing.push(posWatts.toFloat())
        tempRing.push(sample.tempC.toFloat())

        if (posWatts > peakWatts) peakWatts = posWatts
        sumWatts += posWatts
        if (sample.tempC > maxTempC) maxTempC = sample.tempC
        sumTempC += sample.tempC
        sampleCount++
        lastLevel = sample.levelPercent
        if (sample.chargeCounterUah > 0) lastCounterUah = sample.chargeCounterUah

        val satNow = app.alarmController.evaluateChargingSample(sample, prefs)
        if (satNow) isTrueSaturated = true

        // Adaptive compression: store every 3s during first 10 minutes, every 10s thereafter
        val shouldPersist = elapsedSec == 0L ||
            (elapsedSec <= 600L && elapsedSec % 3L == 0L) ||
            (elapsedSec % 10L == 0L)

        if (shouldPersist) {
            pendingPoints.add(
                ChargePointEntity(
                    sessionId = sessionId,
                    elapsedSec = elapsedSec,
                    levelPercent = sample.levelPercent,
                    powerWatts = posWatts,
                    currentMa = sample.currentMa,
                    voltageMv = sample.voltageMv,
                    tempC = sample.tempC,
                    chargeCounterUah = sample.chargeCounterUah
                )
            )
            // Keep compact in-memory summary for taper K fitting
            if (sessionCurveSummary.size < 400) {
                sessionCurveSummary.add(
                    ChargeSessionPoint(
                        elapsedSec = elapsedSec,
                        levelPercent = sample.levelPercent,
                        powerWatts = posWatts,
                        currentMa = sample.currentMa,
                        voltageMv = sample.voltageMv,
                        tempC = sample.tempC,
                        chargeCounterUah = sample.chargeCounterUah
                    )
                )
            }
        }
    }

    private fun finalizeAndStop(wasDisconnected: Boolean) {
        if (isStopping) return
        isStopping = true
        samplingJob?.cancel()

        serviceScope.launch {
            try {
                val prefs = app.settingsStore.getSettings()
                if (wasDisconnected) {
                    app.alarmController.onSuddenUnplug(lastLevel, prefs)
                }

                if (sessionId > 0L) {
                    if (pendingPoints.isNotEmpty()) {
                        val batch = pendingPoints.toList()
                        pendingPoints.clear()
                        app.repository.flushChargePoints(batch)
                    }

                    val avgW = if (sampleCount > 0) sumWatts / sampleCount else 0.0
                    val avgT = if (sampleCount > 0) sumTempC / sampleCount else maxTempC
                    val estCap = CapacityHealthEstimator.computeSessionEstimatedMah(
                        startLevelPercent = sessionStartLevel.toDouble(),
                        endLevelPercent = lastLevel.toDouble(),
                        startChargeCounterUah = sessionStartCounterUah,
                        endChargeCounterUah = lastCounterUah,
                        wasInterrupted = false
                    )
                    val fittedK = CcCvEtaPredictor.fitTaperDecayRate(sessionCurveSummary)
                    if (sessionCurveSummary.any { it.levelPercent >= 88f }) {
                        app.settingsStore.updateLearnedTaperK(fittedK)
                    }

                    app.repository.finalizeChargeSession(
                        ChargeSessionEntity(
                            id = sessionId,
                            startWallMs = sessionStartWallMs,
                            endWallMs = System.currentTimeMillis(),
                            startLevel = sessionStartLevel,
                            endLevel = lastLevel,
                            startCounterUah = sessionStartCounterUah,
                            endCounterUah = lastCounterUah,
                            peakWatts = peakWatts,
                            avgWatts = avgW,
                            maxTempC = maxTempC,
                            avgTempC = avgT,
                            pluggedSource = pluggedSourceLabel,
                            cableProfileName = cableName,
                            estimatedCapacityMah = estCap,
                            wasInterrupted = false,
                            isTrueSaturated = isTrueSaturated,
                            taperDecayK = fittedK
                        )
                    )
                }

                // Update widget once on unplug to show battery mode
                val finalSample = app.telemetryEngine.readNormalized(prefs.cellArchitecture, prefs.customMultiplier)
                val estCap = app.repository.getEstimatedCapacitySnapshot()
                val health = estCap?.let {
                    CapacityHealthEstimator.computeHealthPercent(it, prefs.designCapacityMah.toDouble()).toFloat()
                } ?: 0f
                val snap = WidgetSnapshot(
                    levelPercent = finalSample.levelPercent.toInt(),
                    powerWatts = finalSample.powerWatts.toFloat(),
                    tempC = finalSample.tempC.toFloat(),
                    healthPercent = health,
                    isCharging = false
                )
                app.settingsStore.saveWidgetSnapshot(snap)
                VoltCraftWidgetProvider.pushSnapshot(this@ChargingMonitorService, snap)
            } finally {
                stopCleanly()
            }
        }
    }

    private fun stopCleanly() {
        if (disconnectReceiverRegistered) {
            runCatching { unregisterReceiver(disconnectReceiver) }
            disconnectReceiverRegistered = false
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (disconnectReceiverRegistered) {
            runCatching { unregisterReceiver(disconnectReceiver) }
            disconnectReceiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_CHARGING = "com.voltcraft.lab.action.START_CHARGING"
        const val ACTION_STOP_DISCONNECTED = "com.voltcraft.lab.action.STOP_DISCONNECTED"
    }
}
