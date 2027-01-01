package com.voltcraft.lab.power

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.voltcraft.lab.MainActivity
import com.voltcraft.lab.R
import com.voltcraft.lab.core.NormalizedSample
import com.voltcraft.lab.data.prefs.VoltCraftSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Manages charging safety & longevity alarms with zero wake locks:
 * - Charge Limit Alarm (default 80%, configurable 60%-95%)
 * - True Full Saturation Detector (< 60 mA at >= 99.5% for 2 minutes)
 * - Thermal Overheat Guard (>= threshold while charging or active)
 * - Sudden Unplug Alert (anti-loose-cable while charging)
 * - Low Battery Alert
 */
class SafetyAlarmController(private val context: Context) {

    private val appContext = context.applicationContext
    private val nm = NotificationManagerCompat.from(appContext)
    private val scope = CoroutineScope(Dispatchers.Main.immediate)

    private var chargeLimitFired = false
    private var saturationFired = false
    private var overheatFired = false
    private var lowBatteryFired = false
    private var saturationStartedAtMs = 0L
    private var activePlayer: MediaPlayer? = null
    private var volumeRampJob: Job? = null

    init {
        ensureChannels()
    }

    fun resetSessionFlags() {
        chargeLimitFired = false
        saturationFired = false
        overheatFired = false
        saturationStartedAtMs = 0L
    }

    fun ensureChannels() {
        val sysNm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR,
            "Charging Telemetry",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live charging wattage and temperature while plugged in"
            setShowBadge(false)
        }
        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM,
            "Battery Safety Alarms",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Charge limit, true saturation, thermal overheat, and unplug alerts"
            enableVibration(true)
        }
        sysNm.createNotificationChannel(monitorChannel)
        sysNm.createNotificationChannel(alarmChannel)
    }

    fun evaluateChargingSample(sample: NormalizedSample, settings: VoltCraftSettings): Boolean {
        // 1. Charge Limit Alarm
        if (settings.chargeLimitEnabled) {
            if (!chargeLimitFired && sample.levelPercent >= settings.chargeLimitPercent) {
                chargeLimitFired = true
                fireAlarm(
                    id = NOTIF_CHARGE_LIMIT,
                    title = "Charge Limit Reached (${settings.chargeLimitPercent}%)",
                    body = "Unplug now to minimize Li-ion voltage stress (%.1fW · %.1f°C)".format(
                        sample.powerWatts, sample.tempC
                    ),
                    pattern = longArrayOf(0, 300, 150, 300),
                    settings = settings
                )
            } else if (chargeLimitFired && sample.levelPercent <= settings.chargeLimitPercent - 3f) {
                chargeLimitFired = false
            }
        }

        // 2. True Full Saturation (< 60 mA at >= 99.5% sustained for 120s)
        var isTrueSaturated = false
        if (sample.levelPercent >= 99.5f && abs(sample.currentMa) < 60.0) {
            if (saturationStartedAtMs == 0L) {
                saturationStartedAtMs = sample.timestampMs
            } else if (sample.timestampMs - saturationStartedAtMs >= 120_000L) {
                isTrueSaturated = true
                if (settings.trueSaturationAlertEnabled && !saturationFired) {
                    saturationFired = true
                    fireAlarm(
                        id = NOTIF_SATURATION,
                        title = "True 100% Saturation Complete",
                        body = "Current tapered to %.0f mA for 2 min — safe to unplug.".format(abs(sample.currentMa)),
                        pattern = longArrayOf(0, 200, 120, 200, 120, 400),
                        settings = settings
                    )
                }
            }
        } else {
            saturationStartedAtMs = 0L
        }

        // 3. Thermal Overheat Guard
        if (settings.overheatAlertEnabled) {
            if (!overheatFired && sample.tempC >= settings.overheatThresholdC) {
                overheatFired = true
                fireAlarm(
                    id = NOTIF_OVERHEAT,
                    title = "Battery Overheat Warning (%.1f°C)".format(sample.tempC),
                    body = "Exceeded %.0f°C threshold. Pause fast charging or let device cool.".format(
                        settings.overheatThresholdC
                    ),
                    pattern = longArrayOf(0, 500, 150, 500, 150, 500),
                    settings = settings
                )
            } else if (overheatFired && sample.tempC <= settings.overheatThresholdC - 1.5) {
                overheatFired = false
            }
        }

        return isTrueSaturated
    }

    fun evaluateBatteryGuardOnly(sample: NormalizedSample, settings: VoltCraftSettings) {
        if (settings.overheatAlertEnabled && !overheatFired && sample.tempC >= settings.overheatThresholdC) {
            overheatFired = true
            fireAlarm(
                id = NOTIF_OVERHEAT,
                title = "High Battery Temperature (%.1f°C)".format(sample.tempC),
                body = "Battery reached %.1f°C during active use.".format(sample.tempC),
                pattern = longArrayOf(0, 400, 150, 400),
                settings = settings
            )
        } else if (overheatFired && sample.tempC <= settings.overheatThresholdC - 1.5) {
            overheatFired = false
        }

        if (settings.lowBatteryAlertEnabled && !sample.isPluggedIn) {
            if (!lowBatteryFired && sample.levelPercent <= settings.lowBatteryThresholdPercent) {
                lowBatteryFired = true
                fireAlarm(
                    id = NOTIF_LOW_BATTERY,
                    title = "Low Battery (${sample.levelPercent.toInt()}%)",
                    body = "Connect charger soon to avoid deep-discharge wear.",
                    pattern = longArrayOf(0, 250, 120, 250),
                    settings = settings
                )
            } else if (lowBatteryFired && sample.levelPercent >= settings.lowBatteryThresholdPercent + 5) {
                lowBatteryFired = false
            }
        }
    }

    fun onSuddenUnplug(lastLevel: Float, settings: VoltCraftSettings) {
        val reachedIntendedTarget =
            (settings.chargeLimitEnabled && lastLevel >= settings.chargeLimitPercent - 1f) ||
                lastLevel >= 99f
        if (settings.suddenUnplugAlertEnabled && !reachedIntendedTarget) {
            fireAlarm(
                id = NOTIF_UNPLUG,
                title = "Charger Disconnected Early (${lastLevel.toInt()}%)",
                body = "Check for a loose USB-C cable or tripped adapter.",
                pattern = longArrayOf(0, 220, 100, 220),
                settings = settings
            )
        }
    }

    fun postFgsFallbackNotification(levelPct: Int) {
        val notif = NotificationCompat.Builder(appContext, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_stat_voltcraft)
            .setContentTitle("Charging Detected ($levelPct%)")
            .setContentText("Tap to open VoltCraft for live wattage (unrestricted battery recommended).")
            .setContentIntent(launchIntent())
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
        safeNotify(NOTIF_FGS_FALLBACK, notif)
    }

    fun stopTone() {
        volumeRampJob?.cancel()
        volumeRampJob = null
        runCatching {
            activePlayer?.stop()
            activePlayer?.release()
        }
        activePlayer = null
    }

    private fun fireAlarm(
        id: Int,
        title: String,
        body: String,
        pattern: LongArray,
        settings: VoltCraftSettings
    ) {
        val notif = NotificationCompat.Builder(appContext, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_stat_voltcraft)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(launchIntent())
            .setAutoCancel(true)
            .build()

        safeNotify(id, notif)
        vibrate(pattern)
        playAlertTone(settings)
    }

    private fun safeNotify(id: Int, notif: android.app.Notification) {
        runCatching {
            if (nm.areNotificationsEnabled()) {
                nm.notify(id, notif)
            }
        }
    }

    private fun launchIntent(): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            appContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun vibrate(pattern: LongArray) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
        }
    }

    private fun playAlertTone(settings: VoltCraftSettings) {
        stopTone()
        val uri: Uri = if (settings.alarmToneUri.isNotBlank()) {
            Uri.parse(settings.alarmToneUri)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: return
        }
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(appContext, uri)
                isLooping = false
                setOnCompletionListener { stopTone() }
                prepare()
            }
            activePlayer = player
            if (settings.progressiveVolume) {
                player.setVolume(0.2f, 0.2f)
                player.start()
                volumeRampJob = scope.launch {
                    val steps = listOf(0.35f, 0.55f, 0.78f, 1.0f)
                    for (vol in steps) {
                        delay(700L)
                        runCatching { activePlayer?.setVolume(vol, vol) }
                    }
                    delay(4_000L)
                    stopTone()
                }
            } else {
                player.setVolume(0.85f, 0.85f)
                player.start()
            }
        }
    }

    companion object {
        const val CHANNEL_MONITOR = "voltcraft_charging_monitor"
        const val CHANNEL_ALARM = "voltcraft_safety_alarms"
        const val NOTIF_MONITOR = 1001
        const val NOTIF_CHARGE_LIMIT = 2001
        const val NOTIF_SATURATION = 2002
        const val NOTIF_OVERHEAT = 2003
        const val NOTIF_UNPLUG = 2004
        const val NOTIF_LOW_BATTERY = 2005
        const val NOTIF_FGS_FALLBACK = 2006
    }
}
