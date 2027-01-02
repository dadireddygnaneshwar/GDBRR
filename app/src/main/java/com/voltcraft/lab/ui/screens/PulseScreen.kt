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
import com.voltcraft.lab.core.ChargePhase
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
import kotlin.math.abs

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
    onDismissWelcomeGuide: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isCharging = sample.isPluggedIn && sample.status != ChargingStatus.DISCHARGING
    val accent = accentForTelemetry(sample.powerWatts, sample.tempC, isCharging)
    val maxScale = if (settings.cellArchitecture == CellArchitecture.DUAL_CELL_2S) 120f else 65f

    val statusLabel = when {
        sample.status == ChargingStatus.FULL -> "Fully Charged"
        isCharging -> when (eta.phase) {
            ChargePhase.CC_FAST -> "Fast Charging · ${sample.plugged.label}"
            ChargePhase.CV_TAPER -> "Gentle Top-Up · ${sample.plugged.label}"
            ChargePhase.SATURATING -> "Finishing 100% · ${sample.plugged.label}"
            ChargePhase.COMPLETE -> "Fully Charged"
            ChargePhase.DISCHARGING -> "Using Battery"
        }
        else -> "Using Battery"
    }

    val plainSummary = buildPlainSummary(sample, eta, isCharging)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // First-launch 3-step welcome card (dismissible; guide always available via "?" icon)
        if (!settings.welcomeGuideDismissed) {
            GlassCard(
                accentBorder = VoltColors.LaserCyan.copy(alpha = 0.65f),
                padding = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Welcome to VoltCraft",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = VoltColors.LaserCyan
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallPillButton("Guide", VoltColors.LaserCyan, onClick = onOpenGuide)
                        SmallPillButton("Got it", VoltColors.TextSecondary, onClick = onDismissWelcomeGuide)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "• Live: Real-time charging speed, heat & finish times.\n" +
                        "• Test: Check cable quality or find what drains battery.\n" +
                        "• Health: Battery wear, charge limits & overnight sleep.\n" +
                        "• History: Saved charging charts (tap ? anytime for help).",
                    fontSize = 11.sp,
                    color = VoltColors.TextSecondary,
                    lineHeight = 16.sp
                )
            }
        }

        // Plain-English live status banner
        GlassCard(padding = 11.dp, accentBorder = accent.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.size(8.dp).background(accent, RoundedCornerShape(50)))
                Text(
                    text = plainSummary,
                    fontSize = 12.sp,
                    color = VoltColors.TextPrimary,
                    lineHeight = 16.sp
                )
            }
        }

        // Guided Dual-Cell 2S Calibration Banner (1-tap)
        if (!settings.calibrationWizardDismissed && settings.cellArchitecture == CellArchitecture.SINGLE_CELL_1S) {
            GlassCard(
                accentBorder = VoltColors.PrecisionIndigo.copy(alpha = 0.7f),
                padding = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            "Using a 65W–150W super-fast charger?",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VoltColors.TextPrimary
                        )
                        Text(
                            "Some dual-battery phones show half their real speed. Tap Enable if your watts look too low.",
                            fontSize = 11.sp,
                            color = VoltColors.TextSecondary,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallPillButton("Enable", VoltColors.LaserCyan, onClick = onEnable2S)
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
                        "Tap here to set Battery usage to 'Unrestricted' so charging alerts always ring on time.",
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

        // Dual ETA cards in plain language
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EtaPill(
                label = "TIME TO 80%",
                value = formatMinutes(eta.minutesTo80, isCharging, sample.levelPercent >= 80f),
                sub = if (isCharging) "Fastest, healthiest spot" else "Plug in to estimate",
                accent = VoltColors.ElectricEmerald,
                modifier = Modifier.weight(1f)
            )
            EtaPill(
                label = "TIME TO 100%",
                value = formatMinutes(eta.minutesTo100, isCharging, sample.levelPercent >= 100f),
                sub = if (isCharging) "Last 20% slows gently" else "Used ~${"%.0f".format(eta.estimatedRemainingMah)} mAh",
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
                    "SPEED & HEAT (LAST 60 SECONDS)",
                    style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LegendDot("Speed (W)", accent)
                    LegendDot("Temp (°C)", VoltColors.ThermalAmber)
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
            Text(
                "Flat line = steady power. Sudden drop while warm = phone slowed down to cool off.",
                fontSize = 10.sp,
                color = VoltColors.TextTertiary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        // Quick Action Chips with clear ON/OFF state
        Text(
            "QUICK ALERTS & OVERLAY",
            style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickChip(
                icon = VoltIcons.Bolt,
                label = "Stop ${settings.chargeLimitPercent}%",
                status = if (settings.chargeLimitEnabled) "Alert ON" else "Off",
                active = settings.chargeLimitEnabled,
                activeColor = VoltColors.ElectricEmerald,
                onClick = onToggleChargeLimit,
                modifier = Modifier.weight(1f)
            )
            QuickChip(
                icon = VoltIcons.Temp,
                label = "${"%.0f".format(settings.overheatThresholdC)}°C Heat",
                status = if (settings.overheatAlertEnabled) "Alert ON" else "Off",
                active = settings.overheatAlertEnabled,
                activeColor = VoltColors.ThermalAmber,
                onClick = onToggleOverheat,
                modifier = Modifier.weight(1f)
            )
            QuickChip(
                icon = VoltIcons.Pill,
                label = "Mini Bubble",
                status = if (settings.floatingHudEnabled) "Showing" else "Off",
                active = settings.floatingHudEnabled,
                activeColor = VoltColors.LaserCyan,
                onClick = onToggleFloatingHud,
                modifier = Modifier.weight(1f)
            )
        }

        // Friendly hardware summary strip
        val healthPct = estimatedCapacityMah?.let {
            CapacityHealthEstimator.computeHealthPercent(it, settings.designCapacityMah.toDouble())
        }
        GlassCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatCell(
                    "BATTERY TYPE",
                    when (settings.cellArchitecture) {
                        CellArchitecture.DUAL_CELL_2S -> "2-Cell (2×)"
                        CellArchitecture.CUSTOM -> "${"%.1f".format(settings.customMultiplier)}× Custom"
                        else -> "1-Cell"
                    }
                )
                StatCell("SENSOR", if (sample.detectedUnitIsMicroAmps) "Auto (µA)" else "Auto (mA)")
                StatCell("HEALTH", healthPct?.let { "${"%.1f".format(it)}%" } ?: "Needs charge")
                StatCell("TYPE", sample.technology.take(6))
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

private fun buildPlainSummary(sample: NormalizedSample, eta: EtaPrediction, isCharging: Boolean): String = when {
    sample.tempC >= 41.0 -> "Battery is hot (${"%.1f".format(sample.tempC)}°C). Pause heavy use or fast charging so it can cool."
    sample.tempC >= 38.0 && isCharging -> "Battery is getting warm (${"%.1f".format(sample.tempC)}°C) — charging may slow down automatically."
    sample.status == ChargingStatus.FULL || (isCharging && eta.phase == ChargePhase.COMPLETE) ->
        "Battery is completely full and resting. Safe to unplug."
    isCharging && sample.levelPercent >= 98f ->
        "Finishing the last few percent slowly so the battery truly reaches 100%."
    isCharging && sample.levelPercent >= 80f ->
        "Slowing down gently above 80% to protect long-term battery health."
    isCharging && sample.powerWatts >= 18.0 ->
        "Fast charging at ${"%.1f".format(sample.powerWatts)} W — temperature is safe (${"%.1f".format(sample.tempC)}°C)."
    isCharging ->
        "Charging normally at ${"%.1f".format(sample.powerWatts)} W (${"%.1f".format(sample.tempC)}°C)."
    abs(sample.powerWatts) >= 5.0 ->
        "Using heavy battery power right now (${"%.1f".format(abs(sample.powerWatts))} W) — screen or heavy apps are active."
    else ->
        "Running on battery normally — cool at ${"%.1f".format(sample.tempC)}°C and light power use."
}

@Composable
private fun EtaPill(label: String, value: String, sub: String, accent: Color, modifier: Modifier) {
    GlassCard(modifier = modifier, padding = 12.dp, cornerRadius = 15.dp) {
        Text(
            text = label,
            style = TabularMono.copy(fontSize = 9.sp, letterSpacing = 0.7.sp, color = VoltColors.TextTertiary)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = TabularMono.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = accent)
        )
        Text(
            text = sub,
            fontSize = 10.sp,
            color = VoltColors.TextSecondary,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun QuickChip(
    icon: ImageVector,
    label: String,
    status: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    val bg = if (active) activeColor.copy(alpha = 0.14f) else VoltColors.SlateSurface
    val border = if (active) activeColor.copy(alpha = 0.65f) else VoltColors.MetallicBorder
    val fg = if (active) activeColor else VoltColors.TextSecondary
    Column(
        modifier = modifier
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = TabularMono.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = fg),
                maxLines = 1
            )
        }
        Text(
            text = status,
            fontSize = 9.sp,
            color = if (active) fg.copy(alpha = 0.9f) else VoltColors.TextTertiary,
            modifier = Modifier.padding(top = 2.dp)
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
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(label, style = TabularMono.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color))
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(6.dp).background(color, RoundedCornerShape(50)))
        Text(label, fontSize = 10.sp, color = VoltColors.TextSecondary)
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    Column {
        Text(label, style = TabularMono.copy(fontSize = 8.sp, color = VoltColors.TextTertiary))
        Text(value, style = TabularMono.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = VoltColors.TextPrimary))
    }
}

private fun formatMinutes(minutes: Int?, isCharging: Boolean, reached: Boolean): String {
    if (!isCharging) return "--"
    if (reached || minutes == 0) return "Done"
    if (minutes == null) return "--"
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}
