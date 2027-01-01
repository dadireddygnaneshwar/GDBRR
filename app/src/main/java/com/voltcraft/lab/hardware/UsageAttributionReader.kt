package com.voltcraft.lab.hardware

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import com.voltcraft.lab.core.AppUsageWindow

/**
 * Performs a ONE-SHOT UsageStatsManager query when a screen-on window ends (ACTION_SCREEN_OFF).
 * Zero background polling loops. Gracefully returns empty list if optional permission isn't granted.
 */
object UsageAttributionReader {

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun queryWindow(
        context: Context,
        startWallMs: Long,
        endWallMs: Long
    ): List<AppUsageWindow> {
        if (!hasUsageStatsPermission(context)) return emptyList()
        if (endWallMs <= startWallMs + 5_000L) return emptyList()

        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val pm = context.packageManager
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, startWallMs, endWallMs)
                ?: return@runCatching emptyList()

            val windowDuration = endWallMs - startWallMs
            stats
                .filter {
                    it.lastTimeUsed in startWallMs..endWallMs &&
                        it.totalTimeInForeground > 1_000L &&
                        it.packageName != context.packageName
                }
                .map { usage ->
                    val label = runCatching {
                        val ai = pm.getApplicationInfo(usage.packageName, 0)
                        pm.getApplicationLabel(ai).toString()
                    }.getOrDefault(usage.packageName.substringAfterLast('.'))

                    AppUsageWindow(
                        packageName = usage.packageName,
                        appLabel = label,
                        // Bound individual reading to window length to prevent cumulative overflow
                        foregroundTimeMs = usage.totalTimeInForeground.coerceAtMost(windowDuration)
                    )
                }
        }.getOrDefault(emptyList())
    }
}
