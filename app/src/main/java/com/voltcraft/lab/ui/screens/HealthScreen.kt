package com.voltcraft.lab.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltcraft.lab.core.CapacityHealthEstimator
import com.voltcraft.lab.core.NormalizedSample
import com.voltcraft.lab.data.db.AppDrainAggregate
import com.voltcraft.lab.data.db.ScreenSessionEntity
import com.voltcraft.lab.data.db.SleepSessionEntity
import com.voltcraft.lab.data.prefs.VoltCraftSettings
import com.voltcraft.lab.hardware.UsageAttributionReader
import com.voltcraft.lab.ui.components.GlassCard
import com.voltcraft.lab.ui.components.HealthRingGauge
import com.voltcraft.lab.ui.theme.TabularMono
import com.voltcraft.lab.ui.theme.VoltColors
import kotlin.math.roundToInt

@Composable
fun HealthScreen(
    sample: NormalizedSample,
    settings: VoltCraftSettings,
    estimatedCapacityMah: Double?,
    capacitySampleCount: Int,
    sleepSessions: List<SleepSessionEntity>,
    screenSessions: List<ScreenSessionEntity>,
    appDrains: List<AppDrainAggregate>,
    healthStatusText: String
) {
    val context = LocalContext.current
    val healthPct = estimatedCapacityMah?.let {
        CapacityHealthEstimator.computeHealthPercent(it, settings.designCapacityMah.toDouble())
    } ?: 0.0

    var simTarget by remember { mutableFloatStateOf(settings.chargeLimitPercent.toFloat()) }
    val wear = remember(simTarget, healthPct) {
        CapacityHealthEstimator.simulateWear(
            targetPercent = simTarget.roundToInt(),
            startingHealthPercent = if (healthPct > 0.0) healthPct else 100.0
        )
    }

    val avgDeepSleepPct = if (sleepSessions.isNotEmpty()) sleepSessions.map { it.deepSleepPercent }.average() else 0.0
    val avgSleepPctHr = if (sleepSessions.isNotEmpty()) sleepSessions.map { it.percentPerHour }.average() else 0.0
    val avgSleepMahHr = if (sleepSessions.isNotEmpty()) sleepSessions.map { it.mahPerHour }.average() else 0.0
    val avgScreenPctHr = if (screenSessions.isNotEmpty()) screenSessions.map { it.percentPerHour }.average() else 0.0
    val avgScreenMahHr = if (screenSessions.isNotEmpty()) screenSessions.map { it.mahPerHour }.average() else 0.0
    val hasUsagePerm = UsageAttributionReader.hasUsageStatsPermission(context)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // True Hardware Capacity Ring
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "BATTERY HEALTH",
                style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary)
            )
            Text(
                "How much charge your battery still holds compared to when it was brand new.",
                fontSize = 11.sp,
                color = VoltColors.TextTertiary,
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(Modifier.height(4.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                HealthRingGauge(
                    healthPercent = healthPct,
                    estimatedMah = estimatedCapacityMah,
                    designCapacityMah = settings.designCapacityMah,
                    modifier = Modifier.size(190.dp)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HealthMetric(
                    "CYCLES",
                    if (sample.cycleCount >= 0) "${sample.cycleCount}" else "Not shown"
                )
                HealthMetric("CONDITION", healthStatusText)
                HealthMetric("MEASURED", "$capacitySampleCount / 15")
                HealthMetric("NEW SIZE", "${settings.designCapacityMah}")
            }
            if (estimatedCapacityMah == null) {
                Text(
                    "How to unlock: Charge continuously by 20% or more without unplugging (for example, 30% → 80%). Each full charge improves accuracy.",
                    fontSize = 11.sp,
                    color = VoltColors.LaserCyan.copy(alpha = 0.9f),
                    modifier = Modifier.padding(top = 8.dp),
                    lineHeight = 16.sp
                )
            }
        }

        // Interactive Charge Limit Wear Simulator
        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = VoltColors.ElectricEmerald.copy(alpha = 0.45f)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "CHARGE LIMIT SIMULATOR",
                    style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.ElectricEmerald)
                )
                Text(
                    "Stop at ${simTarget.roundToInt()}%",
                    style = TabularMono.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = VoltColors.ElectricEmerald)
                )
            }
            Text(
                "Slide to see how unplugging earlier slows battery aging over 1–2 years.",
                fontSize = 11.sp,
                color = VoltColors.TextTertiary,
                modifier = Modifier.padding(top = 2.dp)
            )
            Slider(
                value = simTarget,
                onValueChange = { simTarget = it },
                valueRange = 60f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = VoltColors.ElectricEmerald,
                    activeTrackColor = VoltColors.ElectricEmerald
                )
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HealthMetric("WEAR / CHARGE", "${"%.2f".format(wear.cycleWearPerCharge)}×")
                HealthMetric("AFTER 1 YR", "${"%.1f".format(wear.projectedHealth1Yr)}%")
                HealthMetric("AFTER 2 YR", "${"%.1f".format(wear.projectedHealth2Yr)}%")
                HealthMetric("CHARGES TO 80%", "${wear.fullEquivalentLifespanCharges}")
            }
            val savedPct = ((1.0 - wear.cycleWearPerCharge) * 100).roundToInt()
            Text(
                if (simTarget.roundToInt() >= 100) {
                    "Charging to 100% puts maximum stress on the battery (1.00 full wear cycle each time)."
                } else {
                    "Stopping at ${simTarget.roundToInt()}% causes $savedPct% less battery wear per charge than always going to 100%."
                },
                fontSize = 11.sp,
                color = VoltColors.TextSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        // Overnight / Screen-Off Sleep Analytics
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "OVERNIGHT & STANDBY SLEEP",
                    style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary)
                )
                if (sleepSessions.isNotEmpty()) {
                    val tag = if (avgDeepSleepPct >= 85.0) "Great rest" else if (avgDeepSleepPct >= 70.0) "Okay" else "Check apps"
                    val tc = if (avgDeepSleepPct >= 85.0) VoltColors.ElectricEmerald else if (avgDeepSleepPct >= 70.0) VoltColors.LaserCyan else VoltColors.ThermalAmber
                    Text(tag, style = TabularMono.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tc))
                }
            }
            Text(
                "Shows whether your phone truly rests with the screen off, or if apps keep waking it up and draining battery.",
                fontSize = 11.sp,
                color = VoltColors.TextTertiary,
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(Modifier.height(8.dp))
            if (sleepSessions.isEmpty()) {
                Text(
                    "No standby data yet. Just lock your phone unplugged — VoltCraft automatically calculates this the next time you unlock (uses zero background battery).",
                    fontSize = 11.sp,
                    color = VoltColors.TextSecondary,
                    lineHeight = 16.sp
                )
            } else {
                val sleepFrac = (avgDeepSleepPct / 100.0).toFloat().coerceIn(0f, 1f)
                Row(modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
                    if (sleepFrac > 0f) {
                        Box(modifier = Modifier.weight(sleepFrac.coerceAtLeast(0.01f)).fillMaxSize().background(VoltColors.LaserCyan))
                    }
                    if (sleepFrac < 1f) {
                        Box(modifier = Modifier.weight((1f - sleepFrac).coerceAtLeast(0.01f)).fillMaxSize().background(VoltColors.ThermalAmber))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HealthMetric("RESTING", "${"%.1f".format(avgDeepSleepPct)}%", VoltColors.LaserCyan)
                    HealthMetric("KEPT AWAKE", "${"%.1f".format(100.0 - avgDeepSleepPct)}%", VoltColors.ThermalAmber)
                    HealthMetric("DROP / HR", "${"%.2f".format(avgSleepPctHr)}%")
                    HealthMetric("POWER / HR", "${"%.0f".format(avgSleepMahHr)} mAh")
                }
                Spacer(Modifier.height(8.dp))
                sleepSessions.take(4).forEach { sl ->
                    val mins = (sl.totalOffMs / 60_000L).coerceAtLeast(1L)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${mins}m locked · ${"%.0f".format(sl.deepSleepPercent)}% rested", style = TabularMono.copy(fontSize = 11.sp, color = VoltColors.TextPrimary))
                        Text("-${"%.0f".format(sl.drainMah)} mAh (${"%.2f".format(sl.percentPerHour)}%/h)", style = TabularMono.copy(fontSize = 11.sp, color = VoltColors.TextSecondary))
                    }
                }
            }
        }

        // Screen-On & Per-App Drain Breakdown
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "APP BATTERY USE (SCREEN ON)",
                    style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary)
                )
                if (!hasUsagePerm) {
                    Text(
                        "Turn On",
                        style = TabularMono.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VoltColors.LaserCyan),
                        modifier = Modifier.clickable {
                            runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                        }
                    )
                }
            }
            Text(
                "Shows which apps were open when your battery drained while using the phone.",
                fontSize = 11.sp,
                color = VoltColors.TextTertiary,
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HealthMetric("DROP / HR", if (screenSessions.isNotEmpty()) "${"%.1f".format(avgScreenPctHr)}%" else "--")
                HealthMetric("POWER / HR", if (screenSessions.isNotEmpty()) "${"%.0f".format(avgScreenMahHr)} mAh" else "--")
                HealthMetric("SESSIONS", "${screenSessions.size}")
            }
            if (appDrains.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                appDrains.take(6).forEach { app ->
                    val mins = (app.totalForegroundMs / 60_000L).coerceAtLeast(1L)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(app.appLabel.take(22), fontSize = 12.sp, color = VoltColors.TextPrimary)
                        Text("${mins}m · ~${"%.0f".format(app.totalEstimatedMah)} mAh", style = TabularMono.copy(fontSize = 11.sp, color = VoltColors.ThermalAmber))
                    }
                }
            } else if (!hasUsagePerm) {
                Text(
                    "Optional: tap \"Turn On\" above to allow Usage Access. VoltCraft checks it once when you lock your screen — never continuously in the background.",
                    fontSize = 11.sp,
                    color = VoltColors.TextSecondary,
                    modifier = Modifier.padding(top = 6.dp),
                    lineHeight = 16.sp
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HealthMetric(label: String, value: String, color: Color = VoltColors.TextPrimary) {
    Column {
        Text(label, style = TabularMono.copy(fontSize = 8.sp, color = VoltColors.TextTertiary))
        Text(value, style = TabularMono.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color))
    }
}
