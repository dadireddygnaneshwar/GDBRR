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
                "BATTERY HEALTH & CAPACITY",
                style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary)
            )
            Spacer(Modifier.height(6.dp))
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
                    if (sample.cycleCount >= 0) "${sample.cycleCount}" else "N/A (API<34)"
                )
                HealthMetric("HAL STATUS", healthStatusText)
                HealthMetric("SESSIONS", "$capacitySampleCount / 15")
                HealthMetric("DESIGN", "${settings.designCapacityMah}")
            }
            if (estimatedCapacityMah == null) {
                Text(
                    "Charge uninterrupted by ≥20% (e.g., 30% → 80%) to calibrate real hardware capacity.",
                    fontSize = 11.sp,
                    color = VoltColors.TextTertiary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        // Interactive Li-Ion Wear Cycle Simulator
        GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = VoltColors.ElectricEmerald.copy(alpha = 0.45f)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "LI-ION WEAR SIMULATOR",
                    style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.ElectricEmerald)
                )
                Text(
                    "Target ${simTarget.roundToInt()}%",
                    style = TabularMono.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = VoltColors.ElectricEmerald)
                )
            }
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
                HealthMetric("WEAR / CHARGE", "${"%.2f".format(wear.cycleWearPerCharge)} cyc")
                HealthMetric("1 YR EST.", "${"%.1f".format(wear.projectedHealth1Yr)}%")
                HealthMetric("2 YR EST.", "${"%.1f".format(wear.projectedHealth2Yr)}%")
                HealthMetric("TO 80%", "${wear.fullEquivalentLifespanCharges} chg")
            }
            Text(
                "At ${simTarget.roundToInt()}% cap vs 100% (1.00 cycle), voltage stress is reduced by ${((1.0 - wear.cycleWearPerCharge) * 100).roundToInt()}% per charge.",
                fontSize = 11.sp,
                color = VoltColors.TextSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        // Zero-Drain Deep Sleep vs Awake (Wakelock) Breakdown
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "ZERO-DRAIN SLEEP ANALYTICS",
                style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary)
            )
            Spacer(Modifier.height(8.dp))
            if (sleepSessions.isEmpty()) {
                Text(
                    "No screen-off windows recorded yet. Lock your phone unplugged — VoltCraft computes exact Deep Sleep % with 0% background polling on next wake.",
                    fontSize = 11.sp,
                    color = VoltColors.TextTertiary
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
                    HealthMetric("DEEP SLEEP", "${"%.1f".format(avgDeepSleepPct)}%", VoltColors.LaserCyan)
                    HealthMetric("WAKELOCK", "${"%.1f".format(100.0 - avgDeepSleepPct)}%", VoltColors.ThermalAmber)
                    HealthMetric("OFF DRAIN", "${"%.2f".format(avgSleepPctHr)}%/h")
                    HealthMetric("OFF mAh/h", "${"%.0f".format(avgSleepMahHr)}")
                }
                Spacer(Modifier.height(8.dp))
                sleepSessions.take(4).forEach { sl ->
                    val mins = (sl.totalOffMs / 60_000L).coerceAtLeast(1L)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${mins}m off · ${"%.0f".format(sl.deepSleepPercent)}% sleep", style = TabularMono.copy(fontSize = 11.sp, color = VoltColors.TextPrimary))
                        Text("-${"%.0f".format(sl.drainMah)} mAh (${"%.2f".format(sl.percentPerHour)}%/h)", style = TabularMono.copy(fontSize = 11.sp, color = VoltColors.TextSecondary))
                    }
                }
            }
        }

        // Screen-On & Per-App Drain Breakdown
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "SCREEN-ON & APP DRAIN",
                    style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary)
                )
                if (!hasUsagePerm) {
                    Text(
                        "Enable Usage Access",
                        style = TabularMono.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VoltColors.LaserCyan),
                        modifier = Modifier.clickable {
                            runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                        }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HealthMetric("ON DRAIN", if (screenSessions.isNotEmpty()) "${"%.1f".format(avgScreenPctHr)}%/h" else "--")
                HealthMetric("ON mAh/h", if (screenSessions.isNotEmpty()) "${"%.0f".format(avgScreenMahHr)}" else "--")
                HealthMetric("WINDOWS", "${screenSessions.size}")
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
                    "Grant optional Usage Access to attribute screen-on mAh once at screen-off with zero background polling.",
                    fontSize = 11.sp,
                    color = VoltColors.TextTertiary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HealthMetric(label: String, value: String, color: Color = VoltColors.TextPrimary) {
    Column {
        Text(label, style = TabularMono.copy(fontSize = 9.sp, color = VoltColors.TextTertiary))
        Text(value, style = TabularMono.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color))
    }
}
