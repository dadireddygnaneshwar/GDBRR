package com.voltcraft.lab.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltcraft.lab.core.CellArchitecture
import com.voltcraft.lab.data.prefs.VoltCraftSettings
import com.voltcraft.lab.hardware.UsageAttributionReader
import com.voltcraft.lab.ui.components.GlassCard
import com.voltcraft.lab.ui.theme.TabularMono
import com.voltcraft.lab.ui.theme.VoltColors
import com.voltcraft.lab.ui.theme.VoltIcons
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: VoltCraftSettings,
    onDismiss: () -> Unit,
    onSetCellArch: (CellArchitecture, Double?) -> Unit,
    onSetDesignCapacity: (Int) -> Unit,
    onSetChargeLimit: (Boolean, Int?) -> Unit,
    onSetTrueSaturation: (Boolean) -> Unit,
    onSetOverheat: (Boolean, Double?) -> Unit,
    onSetSuddenUnplug: (Boolean) -> Unit,
    onSetLowBattery: (Boolean, Int?) -> Unit,
    onSetProgressiveVolume: (Boolean) -> Unit,
    onPickAlarmTone: () -> Unit,
    onToggleFloatingHud: (Boolean) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var capInput by remember(settings.designCapacityMah) { mutableStateOf(settings.designCapacityMah.toString()) }
    var multInput by remember(settings.customMultiplier) { mutableStateOf("%.2f".format(settings.customMultiplier)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = VoltColors.OledBlack
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("VoltCraft Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VoltColors.TextPrimary)
                    Text("Simple controls for alerts & battery calibration", fontSize = 11.sp, color = VoltColors.TextSecondary)
                }
                Icon(VoltIcons.Close, "Close", tint = VoltColors.TextSecondary, modifier = Modifier.size(22.dp).clickable(onClick = onDismiss))
            }

            // Cell Architecture
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("FAST-CHARGE PHONE TYPE", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.LaserCyan))
                Text(
                    "Leave on 'Normal (1-Cell)' unless your phone uses a 65W–150W dual-battery charger and shows half its real speed.",
                    fontSize = 11.sp,
                    color = VoltColors.TextTertiary,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ArchChip("Normal (1-Cell)", settings.cellArchitecture == CellArchitecture.SINGLE_CELL_1S, Modifier.weight(1f)) {
                        onSetCellArch(CellArchitecture.SINGLE_CELL_1S, 1.0)
                    }
                    ArchChip("Fast (2-Cell)", settings.cellArchitecture == CellArchitecture.DUAL_CELL_2S, Modifier.weight(1f)) {
                        onSetCellArch(CellArchitecture.DUAL_CELL_2S, 2.0)
                    }
                    ArchChip("Custom", settings.cellArchitecture == CellArchitecture.CUSTOM, Modifier.weight(1f)) {
                        val m = multInput.toDoubleOrNull() ?: 1.0
                        onSetCellArch(CellArchitecture.CUSTOM, m)
                    }
                }
                if (settings.cellArchitecture == CellArchitecture.CUSTOM) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = multInput,
                            onValueChange = { multInput = it },
                            label = { Text("Speed Multiplier (0.5–4.0)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            multInput.toDoubleOrNull()?.let { onSetCellArch(CellArchitecture.CUSTOM, it) }
                        }) {
                            Text("Apply", color = VoltColors.LaserCyan)
                        }
                    }
                }
            }

            // Design Capacity
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("BATTERY SIZE WHEN NEW (mAh)", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary))
                Text(
                    "Check your phone's box or specs (most phones are 4000–5500 mAh). Used to calculate Health %.",
                    fontSize = 11.sp,
                    color = VoltColors.TextTertiary,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = capInput,
                        onValueChange = { capInput = it.filter(Char::isDigit) },
                        label = { Text("Rated mAh (e.g. 5000)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        capInput.toIntOrNull()?.let(onSetDesignCapacity)
                    }) {
                        Text("Save", color = VoltColors.ElectricEmerald)
                    }
                }
            }

            // Alarms & Safety Guards with 1-line explanations
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("ALERTS & SOUND", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary))
                Spacer(Modifier.height(4.dp))
                SettingSwitch(
                    title = "Charge Limit (${settings.chargeLimitPercent}%)",
                    description = "Rings so you can unplug before battery aging speeds up.",
                    checked = settings.chargeLimitEnabled
                ) { onSetChargeLimit(it, null) }
                if (settings.chargeLimitEnabled) {
                    Slider(
                        value = settings.chargeLimitPercent.toFloat(),
                        onValueChange = { onSetChargeLimit(true, it.roundToInt()) },
                        valueRange = 60f..95f,
                        colors = SliderDefaults.colors(thumbColor = VoltColors.ElectricEmerald, activeTrackColor = VoltColors.ElectricEmerald)
                    )
                }
                SettingSwitch(
                    title = "True Full Alert",
                    description = "Alerts only after power slows below 60 mA at 100% for 2 min (not fake 100%).",
                    checked = settings.trueSaturationAlertEnabled,
                    onCheckedChange = onSetTrueSaturation
                )
                SettingSwitch(
                    title = "Overheat Alert (${"%.0f".format(settings.overheatThresholdC)}°C)",
                    description = "Warns immediately if the battery gets hotter than your limit.",
                    checked = settings.overheatAlertEnabled
                ) { onSetOverheat(it, null) }
                if (settings.overheatAlertEnabled) {
                    Slider(
                        value = settings.overheatThresholdC.toFloat(),
                        onValueChange = { onSetOverheat(true, it.roundToInt().toDouble()) },
                        valueRange = 35f..48f,
                        colors = SliderDefaults.colors(thumbColor = VoltColors.ThermalAmber, activeTrackColor = VoltColors.ThermalAmber)
                    )
                }
                SettingSwitch(
                    title = "Unplugged Early Alert",
                    description = "Alerts if a loose cable disconnects before reaching your limit.",
                    checked = settings.suddenUnplugAlertEnabled,
                    onCheckedChange = onSetSuddenUnplug
                )
                SettingSwitch(
                    title = "Low Battery Alert (${settings.lowBatteryThresholdPercent}%)",
                    description = "Reminds you to plug in before deep-discharge wear.",
                    checked = settings.lowBatteryAlertEnabled
                ) { onSetLowBattery(it, null) }
                SettingSwitch(
                    title = "Fade-In Alert Volume",
                    description = "Starts quiet and gets louder so alerts don't startle you.",
                    checked = settings.progressiveVolume,
                    onCheckedChange = onSetProgressiveVolume
                )
                SettingSwitch(
                    title = "Floating Speed Bubble",
                    description = "Tiny draggable W / °C pill over other apps (screen-on only, off by default).",
                    checked = settings.floatingHudEnabled,
                    onCheckedChange = onToggleFloatingHud
                )
                TextButton(onClick = onPickAlarmTone) {
                    Text(
                        if (settings.alarmToneUri.isBlank()) "Choose Alert Sound (Currently: Default)" else "Change Alert Sound",
                        color = VoltColors.LaserCyan,
                        fontSize = 12.sp
                    )
                }
            }

            // Permissions & Zero-Drain Readiness
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("PHONE PERMISSIONS", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary))
                Spacer(Modifier.height(6.dp))
                val usageOk = UsageAttributionReader.hasUsageStatsPermission(context)
                val overlayOk = Settings.canDrawOverlays(context)
                ReadinessRow(
                    title = "Battery Usage: Unrestricted",
                    desc = "Lets charging alerts fire reliably when screen is off.",
                    status = "Open"
                ) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                }
                ReadinessRow(
                    title = "Usage Access (Optional)",
                    desc = "Needed only to show which apps used battery while screen was on.",
                    status = if (usageOk) "Allowed" else "Allow"
                ) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                }
                ReadinessRow(
                    title = "Display Over Apps (Optional)",
                    desc = "Needed only if you turn on the Floating Speed Bubble.",
                    status = if (overlayOk) "Allowed" else "Allow"
                ) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        )
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ReadinessRow(
                        title = "Notification Channels",
                        desc = "Customize vibration or silent mode for alerts.",
                        status = "Manage"
                    ) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            )
                        }
                    }
                }
            }

            // Local Export
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("SAVE YOUR DATA (100% OFFLINE)", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary))
                Text(
                    "Save your charging history, cable tests, and sleep stats directly to your phone.",
                    fontSize = 11.sp,
                    color = VoltColors.TextTertiary,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    TextButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) {
                        Text("Save as CSV", color = VoltColors.LaserCyan, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                        Text("Save as JSON", color = VoltColors.ElectricEmerald, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun ArchChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .background(if (selected) VoltColors.LaserCyan.copy(alpha = 0.16f) else VoltColors.SlateElevated, shape)
            .border(1.dp, if (selected) VoltColors.LaserCyan else VoltColors.MetallicBorder, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = TabularMono.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) VoltColors.LaserCyan else VoltColors.TextSecondary
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun SettingSwitch(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = VoltColors.TextPrimary)
            Text(description, fontSize = 10.sp, color = VoltColors.TextTertiary, lineHeight = 14.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoltColors.OledBlack,
                checkedTrackColor = VoltColors.ElectricEmerald
            )
        )
    }
}

@Composable
private fun ReadinessRow(title: String, desc: String, status: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = VoltColors.TextPrimary)
            Text(desc, fontSize = 10.sp, color = VoltColors.TextTertiary, lineHeight = 14.sp)
        }
        Text(status, style = TabularMono.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VoltColors.LaserCyan))
    }
}
