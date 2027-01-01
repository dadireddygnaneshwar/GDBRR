package com.voltcraft.lab.ui.screens

import android.content.Intent
import android.media.RingtoneManager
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
import androidx.compose.ui.graphics.Color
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
                Text("VoltCraft Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VoltColors.TextPrimary)
                Icon(VoltIcons.Close, "Close", tint = VoltColors.TextSecondary, modifier = Modifier.size(22.dp).clickable(onClick = onDismiss))
            }

            // Cell Architecture (1S / 2S / Custom)
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("CELL ARCHITECTURE (DUAL-CELL 2S)", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.LaserCyan))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ArchChip("1S Default", settings.cellArchitecture == CellArchitecture.SINGLE_CELL_1S, Modifier.weight(1f)) {
                        onSetCellArch(CellArchitecture.SINGLE_CELL_1S, 1.0)
                    }
                    ArchChip("2S (2× W)", settings.cellArchitecture == CellArchitecture.DUAL_CELL_2S, Modifier.weight(1f)) {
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
                            label = { Text("Watt Multiplier (0.5–4.0)") },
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
                Text("DESIGN CAPACITY (mAh)", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary))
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

            // Alarms & Safety Guards
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("SAFETY & LONGEVITY ALARMS", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary))
                SettingSwitch("Charge Limit (${settings.chargeLimitPercent}%)", settings.chargeLimitEnabled) {
                    onSetChargeLimit(it, null)
                }
                if (settings.chargeLimitEnabled) {
                    Slider(
                        value = settings.chargeLimitPercent.toFloat(),
                        onValueChange = { onSetChargeLimit(true, it.roundToInt()) },
                        valueRange = 60f..95f,
                        colors = SliderDefaults.colors(thumbColor = VoltColors.ElectricEmerald, activeTrackColor = VoltColors.ElectricEmerald)
                    )
                }
                SettingSwitch("True Saturation (<60mA @ 100%)", settings.trueSaturationAlertEnabled, onSetTrueSaturation)
                SettingSwitch("Overheat Guard (${"%.0f".format(settings.overheatThresholdC)}°C)", settings.overheatAlertEnabled) {
                    onSetOverheat(it, null)
                }
                if (settings.overheatAlertEnabled) {
                    Slider(
                        value = settings.overheatThresholdC.toFloat(),
                        onValueChange = { onSetOverheat(true, it.roundToInt().toDouble()) },
                        valueRange = 35f..48f,
                        colors = SliderDefaults.colors(thumbColor = VoltColors.ThermalAmber, activeTrackColor = VoltColors.ThermalAmber)
                    )
                }
                SettingSwitch("Sudden Unplug Alert", settings.suddenUnplugAlertEnabled, onSetSuddenUnplug)
                SettingSwitch("Low Battery Alert (${settings.lowBatteryThresholdPercent}%)", settings.lowBatteryAlertEnabled) {
                    onSetLowBattery(it, null)
                }
                SettingSwitch("Progressive Volume Ramp", settings.progressiveVolume, onSetProgressiveVolume)
                SettingSwitch("Floating Watt/Temp Pill (Screen-On)", settings.floatingHudEnabled, onToggleFloatingHud)
                TextButton(onClick = onPickAlarmTone) {
                    Text(
                        if (settings.alarmToneUri.isBlank()) "Choose Alarm Tone (Default)" else "Change Alarm Tone",
                        color = VoltColors.LaserCyan,
                        fontSize = 12.sp
                    )
                }
            }

            // Permissions & Zero-Drain Readiness
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("PERMISSIONS & READINESS", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary))
                Spacer(Modifier.height(6.dp))
                val usageOk = UsageAttributionReader.hasUsageStatsPermission(context)
                val overlayOk = Settings.canDrawOverlays(context)
                ReadinessRow("Battery Optimization Settings", "Tap to allow Unrestricted") {
                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                }
                ReadinessRow("Usage Access (App Drain)", if (usageOk) "Granted" else "Optional · Tap") {
                    runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                }
                ReadinessRow("Overlay (Floating Pill)", if (overlayOk) "Granted" else "Optional · Tap") {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        )
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ReadinessRow("Notification Channels", "Manage alerts") {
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
                Text("LOCAL DATA EXPORT (100% OFFLINE)", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    TextButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) {
                        Text("Export CSV", color = VoltColors.LaserCyan, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                        Text("Export JSON", color = VoltColors.ElectricEmerald, fontWeight = FontWeight.Bold)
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
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = TabularMono.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) VoltColors.LaserCyan else VoltColors.TextSecondary
            )
        )
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = VoltColors.TextPrimary, modifier = Modifier.weight(1f))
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
private fun ReadinessRow(title: String, status: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 12.sp, color = VoltColors.TextPrimary)
        Text(status, style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.LaserCyan))
    }
}
