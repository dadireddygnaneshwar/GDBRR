package com.voltcraft.lab.power

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import com.voltcraft.lab.data.prefs.SettingsStore
import com.voltcraft.lab.hardware.HardwareTelemetryEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Optional Floating Live Watt/Temp Pill (OFF by default).
 * Strictly active ONLY while screen is ON — immediately halts its 2s adaptive timer on ACTION_SCREEN_OFF.
 */
class FloatingHudOverlay(
    private val context: Context,
    private val telemetryEngine: HardwareTelemetryEngine,
    private val settingsStore: SettingsStore
) {
    private val appContext = context.applicationContext
    private val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.IO)

    private var pillView: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var isShowing = false
    private var screenReceiverRegistered = false
    private var cachedArch = com.voltcraft.lab.core.CellArchitecture.SINGLE_CELL_1S
    private var cachedMultiplier = 1.0

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!isShowing || !telemetryEngine.isScreenInteractive()) return
            updateReading()
            mainHandler.postDelayed(this, 2_000L)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> mainHandler.removeCallbacks(tickRunnable)
                Intent.ACTION_SCREEN_ON -> {
                    if (isShowing) {
                        mainHandler.removeCallbacks(tickRunnable)
                        mainHandler.post(tickRunnable)
                    }
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    if (isShowing && telemetryEngine.isScreenInteractive()) updateReading()
                }
            }
        }
    }

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(appContext)

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (isShowing || !canDrawOverlays()) return
        scope.launch {
            val s = settingsStore.getSettings()
            cachedArch = s.cellArchitecture
            cachedMultiplier = s.customMultiplier
            mainHandler.post { attachPillInternal() }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachPillInternal() {
        if (isShowing || !canDrawOverlays()) return
        val tv = TextView(appContext).apply {
            setTextColor(Color.parseColor("#E6F4F1"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
            setPadding(24, 10, 24, 10)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f
                setColor(Color.parseColor("#E60E131B"))
                setStroke(2, Color.parseColor("#FF00E5FF"))
            }
            text = "-- W · --°C"
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 180
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        tv.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (event.rawX - touchX).toInt()
                    lp.y = startY + (event.rawY - touchY).toInt()
                    runCatching { wm.updateViewLayout(tv, lp) }
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(tv, lp)
            pillView = tv
            params = lp
            isShowing = true

            if (!screenReceiverRegistered) {
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_BATTERY_CHANGED)
                }
                appContext.registerReceiver(screenReceiver, filter)
                screenReceiverRegistered = true
            }

            if (telemetryEngine.isScreenInteractive()) {
                mainHandler.post(tickRunnable)
            }
        }
    }

    fun refreshSettings() {
        scope.launch {
            val s = settingsStore.getSettings()
            cachedArch = s.cellArchitecture
            cachedMultiplier = s.customMultiplier
        }
    }

    fun hide() {
        mainHandler.removeCallbacks(tickRunnable)
        if (screenReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        pillView?.let { runCatching { wm.removeView(it) } }
        pillView = null
        params = null
        isShowing = false
    }

    private fun updateReading() {
        val sample = telemetryEngine.readNormalized(cachedArch, cachedMultiplier)
        val sign = if (sample.powerWatts >= 0) "+" else ""
        val label = "$sign${"%.1f".format(sample.powerWatts)}W · ${"%.1f".format(sample.tempC)}°C"
        pillView?.let { tv ->
            tv.text = label
            val strokeColor = when {
                sample.tempC >= 40.0 -> Color.parseColor("#FFFF3D57")
                sample.tempC >= 37.5 -> Color.parseColor("#FFFFB300")
                sample.powerWatts > 2.0 -> Color.parseColor("#FF00E676")
                else -> Color.parseColor("#FF00E5FF")
            }
            (tv.background as? GradientDrawable)?.setStroke(2, strokeColor)
        }
    }
}
