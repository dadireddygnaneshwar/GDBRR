package com.voltcraft.lab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltcraft.lab.core.CapacityHealthEstimator
import com.voltcraft.lab.core.CellArchitecture
import com.voltcraft.lab.core.ChargingStatus
import com.voltcraft.lab.core.EtaPrediction
import com.voltcraft.lab.core.NormalizedSample
import com.voltcraft.lab.data.prefs.VoltCraftSettings
import com.voltcraft.lab.ui.components.GlassCard
import com.voltcraft.lab.ui.components.KineticArcWattmeter
import com.voltcraft.lab.ui.components.LiveDualSparkline
import com.voltcraft.lab.ui.theme.TabularMono
import com.voltcraft.lab.ui.theme.VoltColors
import com.voltcraft.lab.ui.theme.VoltIcons
import com.voltcraft.lab.ui.theme.accentForTelemetry

@Composable
fun PulseScreen(
    sample: NormalizedSample,
    eta: EtaPrediction,
    settings: VoltCraftSettings,
    estimatedCapacityMah: Double?,
    sparklineWatts: FloatArray,
    sparklineTemps: FloatArray,
    sparklineCount: Int,
    sparklineVersion: Int,
    fgsFallbackActive: Boolean,
    onToggleChargeLimit: () -> Unit,
    onToggleOverheat: () -> Unit,
    onToggleFloatingHud: () -> Unit,
    onEnable2S: () -> Unit,
    onDismissCalibrationHint: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isCharging = sample.isPluggedIn && sample.status != ChargingStatus.DISCHARGING
    val accent = accentForTelemetry(sample.powerWatts, sample.tempC, isCharging)
    val maxScale = if (settings.cellArchitecture == CellArchitecture.DUAL_CELL_2S) 120f else 65f
    val statusLabel = when {
        sample.status == ChargingStatus.FULL -> "Full · ${sample.plugged.label}"
        isCharging -> "${eta.phase.label} · ${sample.plugged.label}"
        else -> "Discharging · Battery"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Guided Dual-Cell 2S Calibration Banner (1-tap)
        if (!settings.calibrationWizardDismissed && settings.cellArchitecture == CellArchitecture.SINGLE_CELL_1S) {
            GlassCard(
                accentBorder = VoltColors.LaserCyan,
                padding = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "65W–150W Dual-Cell Phone?",
                            style = TabularMono.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = VoltColors.LaserCyan)
                        )
                        Text(
                            "SuperVOOC/HyperCharge devices halve HAL voltage. Tap to enable 2S wattage.",
                            fontSize = 11.sp,
                            color = VoltColors.TextSecondary,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallPillButton("2S", VoltColors.LaserCyan, onClick = onEnable2S)
                        SmallPillButton("Skip", VoltColors.TextSecondary, onClick = onDismissCalibrationHint)
                    }
                }
            }
        }

        // Android 12-16 FGS restriction advisory
        if (fgsFallbackActive) {
            GlassCard(accentBorder = VoltColors.ThermalAmber, padding = 10.dp, onClick = onOpenSettings) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(VoltIcons.Warning, null, tint = VoltColors.ThermalAmber, modifier = Modifier.size(16.dp))
                    Text(
                        "Unrestricted battery recommended so charging alarms fire reliably in background.",
                        fontSize = 11.sp,
                        color = VoltColors.ThermalAmber
                    )
                }
            }
        }

        // Hero Kinetic Arc Wattmeter
        GlassCard(padding = 6.dp, accentBorder = accent.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
            KineticArcWattmeter(
                powerWatts = sample.powerWatts,
                currentMa = sample.currentMa,
                voltageMv = sample.voltageMv,
                tempC = sample.tempC,
                levelPercent = sample.levelPercent,
                maxScaleWatts = maxScale,
                accentColor = accent,
                isCharging = isCharging,
                statusLabel = statusLabel,
                thermalHeadroom = sample.thermalHeadroom
            )
        }

        // Dual CC/CV ETA pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EtaPill(
                label = "TO 80% SWEET SPOT",
                value = formatMinutes(eta.minutesTo80, isCharging, sample.levelPercent >= 80f),
                sub = if (isCharging) "CC Fast Phase" else "Unplugged",
                accent = VoltColors.ElectricEmerald,
                modifier = Modifier.weight(1f)
            )
            EtaPill(
                label = "TRUE 100% FULL",
                value = formatMinutes(eta.minutesTo100, isCharging, sample.levelPercent >= 100f),
                sub = if (isCharging) "CV Taper k=${"%.2f".format(settings.learnedTaperK)}" else "${"%.0f".format(eta.estimatedRemainingMah)} mAh used",
                accent = VoltColors.LaserCyan,
                modifier = Modifier.weight(1f)
            )
        }

        // Live 60s rolling dual sparkline
        GlassCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "LIVE 60S TELEMETRY",
                    style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LegendDot("W", accent)
                    LegendDot("°C", VoltColors.ThermalAmber)
                }
            }
            Spacer(Modifier.height(6.dp))
            LiveDualSparkline(
                wattsSamples = sparklineWatts,
                tempSamples = sparklineTemps,
                sampleCount = sparklineCount,
                version = sparklineVersion,
                wattColor = accent
            )
        }

        // Quick Action Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickChip(
                icon = VoltIcons.Bolt,
                label = "Limit ${settings.chargeLimitPercent}%",
                active = settings.chargeLimitEnabled,
                activeColor = VoltColors.ElectricEmerald,
                onClick = onToggleChargeLimit,
                modifier = Modifier.weight(1f)
            )
            QuickChip(
                icon = VoltIcons.Temp,
                label = "${"%.0f".format(settings.overheatThresholdC)}°C Guard",
                active = settings.overheatAlertEnabled,
                activeColor = VoltColors.ThermalAmber,
                onClick = onToggleOverheat,
                modifier = Modifier.weight(1f)
            )
            QuickChip(
                icon = VoltIcons.Pill,
                label = "Live Pill",
                active = settings.floatingHudEnabled,
                activeColor = VoltColors.LaserCyan,
                onClick = onToggleFloatingHud,
                modifier = Modifier.weight(1f)
            )
        }

        // Compact hardware stats strip
        val healthPct = estimatedCapacityMah?.let {
            CapacityHealthEstimator.computeHealthPercent(it, settings.designCapacityMah.toDouble())
        }
        GlassCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatCell("CELL ARCH", if (settings.cellArchitecture == CellArchitecture.DUAL_CELL_2S) "2S (2×)" else if (settings.cellArchitecture == CellArchitecture.CUSTOM) "${"%.2f".format(settings.customMultiplier)}×" else "1S")
                StatCell("HAL UNIT", if (sample.detectedUnitIsMicroAmps) "µA Auto" else "mA Auto")
                StatCell("HEALTH", healthPct?.let { "${"%.1f".format(it)}%" } ?: "Calibr.")
                StatCell("TECH", sample.technology.take(6))
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun EtaPill(label: String, value: String, sub: String, accent: Color, modifier: Modifier) {
    GlassCard(modifier = modifier, padding = 12.dp, cornerRadius = 15.dp) {
        Text(
            text = label,
            style = TabularMono.copy(fontSize = 9.sp, letterSpacing = 0.8.sp, color = VoltColors.TextTertiary)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = TabularMono.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = accent)
        )
        Text(
            text = sub,
            style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.TextSecondary),
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun QuickChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    val bg = if (active) activeColor.copy(alpha = 0.14f) else VoltColors.SlateSurface
    val border = if (active) activeColor.copy(alpha = 0.65f) else VoltColors.MetallicBorder
    val fg = if (active) activeColor else VoltColors.TextSecondary
    Row(
        modifier = modifier
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = TabularMono.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = fg),
            maxLines = 1
        )
    }
}

@Composable
private fun SmallPillButton(label: String, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.15f), shape)
            .border(1.dp, color.copy(alpha = 0.6f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, style = TabularMono.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color))
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(6.dp).background(color, RoundedCornerShape(50)))
        Text(label, style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.TextSecondary))
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    Column {
        Text(label, style = TabularMono.copy(fontSize = 9.sp, color = VoltColors.TextTertiary))
        Text(value, style = TabularMono.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = VoltColors.TextPrimary))
    }
}

private fun formatMinutes(minutes: Int?, isCharging: Boolean, reached: Boolean): String {
    if (!isCharging) return "--"
    if (reached || minutes == 0) return "Done"
    if (minutes == null) return "--"
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}
