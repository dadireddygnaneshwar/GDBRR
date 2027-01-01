package com.voltcraft.lab.hardware

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import kotlin.math.PI
import kotlin.math.sin

/**
 * Non-root hardware toggles used inside the Subsystem Differential Lab ("Drain Detective").
 * Brightness, refresh rate, flashlight torch, and test audio tone operate directly in-app;
 * radios (Wi-Fi, 5G, Bluetooth) open Android's native quick-toggle panels cleanly.
 */
class SubsystemToggler(private val context: Context) {

    private val cameraManager = context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var torchCameraId: String? = findTorchCameraId()
    private var audioTrack: AudioTrack? = null

    val hasTorch: Boolean
        get() = torchCameraId != null

    fun setWindowBrightness(activity: Activity?, fraction: Float) {
        val window = activity?.window ?: return
        val params = window.attributes
        params.screenBrightness = if (fraction < 0f) {
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        } else {
            fraction.coerceIn(0.05f, 1.0f)
        }
        window.attributes = params
    }

    fun setPreferredRefreshRate(activity: Activity?, targetHz: Float) {
        val window = activity?.window ?: return
        val params = window.attributes
        if (targetHz <= 0f) {
            params.preferredRefreshRate = 0f
            params.preferredDisplayModeId = 0
        } else {
            params.preferredRefreshRate = targetHz
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val display = activity.display
                val mode = display?.supportedModes
                    ?.minByOrNull { kotlin.math.abs(it.refreshRate - targetHz) }
                if (mode != null) {
                    params.preferredDisplayModeId = mode.modeId
                }
            }
        }
        window.attributes = params
    }

    fun setTorchEnabled(enabled: Boolean): Boolean {
        val camId = torchCameraId ?: return false
        return runCatching {
            cameraManager.setTorchMode(camId, enabled)
            true
        }.getOrDefault(false)
    }

    fun setSpeakerToneEnabled(enabled: Boolean) {
        if (!enabled) {
            stopTone()
            return
        }
        if (audioTrack != null) return
        runCatching {
            val sampleRate = 22_050
            val numSamples = sampleRate // 1-second loopable buffer
            val buffer = ShortArray(numSamples)
            val freq = 440.0
            for (i in 0 until numSamples) {
                buffer[i] = (sin(2.0 * PI * freq * i / sampleRate) * 10_000).toInt().toShort()
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(buffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(buffer, 0, buffer.size)
            track.setLoopPoints(0, buffer.size, -1)
            track.play()
            audioTrack = track
        }
    }

    fun stopTone() {
        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    fun releaseAll(activity: Activity?) {
        stopTone()
        setTorchEnabled(false)
        setWindowBrightness(activity, -1f)
        setPreferredRefreshRate(activity, 0f)
    }

    fun openConnectivityPanel() {
        val intent = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openWifiPanel() {
        val intent = Intent(Settings.Panel.ACTION_WIFI).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openBluetoothSettings() {
        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun findTorchCameraId(): String? = runCatching {
        cameraManager.cameraIdList.firstOrNull { id ->
            val chars = cameraManager.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    }.getOrNull()
}
