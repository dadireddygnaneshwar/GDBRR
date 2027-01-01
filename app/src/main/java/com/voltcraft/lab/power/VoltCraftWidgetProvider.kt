package com.voltcraft.lab.power

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.voltcraft.lab.MainActivity
import com.voltcraft.lab.R
import com.voltcraft.lab.data.prefs.SettingsStore
import com.voltcraft.lab.data.prefs.WidgetSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Zero-drain glanceable home screen widget.
 * updatePeriodMillis="0" in XML — updated strictly on charging telemetry, power events,
 * or foreground snapshots (NEVER polls when unplugged & screen-off).
 */
class VoltCraftWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snap = SettingsStore(context).loadWidgetSnapshot()
                for (id in appWidgetIds) {
                    appWidgetManager.updateAppWidget(id, buildRemoteViews(context, snap))
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun pushSnapshot(context: Context, snapshot: WidgetSnapshot) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, VoltCraftWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val views = buildRemoteViews(context, snapshot)
            for (id in ids) {
                manager.updateAppWidget(id, views)
            }
        }

        private fun buildRemoteViews(context: Context, snap: WidgetSnapshot): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_voltcraft)
            val sign = if (snap.isCharging) "+" else if (snap.powerWatts < 0f) "-" else ""
            val absW = abs(snap.powerWatts)

            views.setTextViewText(R.id.widget_percent, "${snap.levelPercent}%")
            views.setTextViewText(R.id.widget_watts, "$sign${"%.1f".format(absW)} W")
            views.setTextViewText(R.id.widget_temp, "${"%.1f".format(snap.tempC)}°C")
            val healthText = if (snap.healthPercent > 0f) {
                "Health ${"%.0f".format(snap.healthPercent)}%"
            } else {
                "Health --"
            }
            views.setTextViewText(R.id.widget_health, healthText)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                10,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            return views
        }
    }
}
