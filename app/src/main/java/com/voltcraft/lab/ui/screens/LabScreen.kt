package com.voltcraft.lab.ui.screens

import android.app.Activity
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltcraft.lab.core.CableBenchmarkReport
import com.voltcraft.lab.core.NormalizedSample
import com.voltcraft.lab.data.db.BenchmarkResultEntity
import com.voltcraft.lab.data.db.CableProfileEntity
import com.voltcraft.lab.hardware.SubsystemToggler
import com.voltcraft.lab.ui.BenchmarkUiState
import com.voltcraft.lab.ui.DrainDetectiveState
import com.voltcraft.lab.ui.components.GlassCard
import com.voltcraft.lab.ui.theme.TabularMono
import com.voltcraft.lab.ui.theme.VoltColors
import com.voltcraft.lab.ui.theme.VoltIcons
import com.voltcraft.lab.ui.theme.gradeColor
import kotlin.math.abs

@Composable
fun LabScreen(
    activity: Activity?,
    sample: NormalizedSample,
    benchmarkState: BenchmarkUiState,
    cableProfiles: List<CableProfileEntity>,
    activeCableId: Long,
    benchmarks: List<BenchmarkResultEntity>,
    drainState: DrainDetectiveState,
    capacityMah: Double,
    subsystemToggler: SubsystemToggler,
    onSetHighSpeed: (Boolean) -> Unit,
    onStartBenchmark: () -> Unit,
    onCancelBenchmark: () -> Unit,
    onAddCableProfile: (String, String) -> Unit,
    onSelectCableProfile: (CableProfileEntity) -> Unit,
    onDeleteBenchmark: (Long) -> Unit,
    onTareBaseline: () -> Unit,
    onClearTare: () -> Unit,
    onToggleTorch: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onSetBrightness: (Float) -> Unit,
    onSetRefreshRate: (Float) -> Unit,
    onReleaseLab: () -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Cable Bench, 1 = Drain Detective
    var showAddGear by remember { mutableStateOf(false) }

    DisposableEffect(mode) {
        onSetHighSpeed(mode == 1 || benchmarkState.isRunning)
        onDispose {
            onSetHighSpeed(false)
            if (mode == 1) onReleaseLab()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Segmented top mode switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VoltColors.SlateSurface, RoundedCornerShape(14.dp))
                .border(1.dp, VoltColors.MetallicBorder, RoundedCornerShape(14.dp))
                .padding(4.dp)
        ) {
            ModeTab("Cable Benchmarker", mode == 0, Modifier.weight(1f)) { mode = 0 }
            ModeTab("Drain Detective", mode == 1, Modifier.weight(1f)) { mode = 1 }
        }

        if (mode == 0) {
            CableBenchmarkerContent(
                sample = sample,
                state = benchmarkState,
                profiles = cableProfiles,
                activeCableId = activeCableId,
                benchmarks = benchmarks,
                onStart = onStartBenchmark,
                onCancel = onCancelBenchmark,
                onOpenAddGear = { showAddGear = true },
                onSelectProfile = onSelectCableProfile,
                onDeleteBenchmark = onDeleteBenchmark
            )
        } else {
            DrainDetectiveContent(
                sample = sample,
                drainState = drainState,
                capacityMah = capacityMah,
                hasTorch = subsystemToggler.hasTorch,
                onTare = onTareBaseline,
                onClearTare = onClearTare,
                onToggleTorch = onToggleTorch,
                onToggleSpeaker = onToggleSpeaker,
                onSetBrightness = onSetBrightness,
                onSetRefreshRate = onSetRefreshRate,
                onOpenWifi = { subsystemToggler.openWifiPanel() },
                onOpenCellular = { subsystemToggler.openConnectivityPanel() },
                onOpenBluetooth = { subsystemToggler.openBluetoothSettings() }
            )
        }

        Spacer(Modifier.height(8.dp))
    }

    if (showAddGear) {
        AddCableProfileDialog(
            onDismiss = { showAddGear = false },
            onSave = { name, spec ->
                onAddCableProfile(name, spec)
                showAddGear = false
            }
        )
    }
}

@Composable
private fun CableBenchmarkerContent(
    sample: NormalizedSample,
    state: BenchmarkUiState,
    profiles: List<CableProfileEntity>,
    activeCableId: Long,
    benchmarks: List<BenchmarkResultEntity>,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onOpenAddGear: () -> Unit,
    onSelectProfile: (CableProfileEntity) -> Unit,
    onDeleteBenchmark: (Long) -> Unit
) {
    // Gear Profile selector
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("GEAR PROFILE", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(VoltColors.LaserCyan.copy(alpha = 0.14f))
                    .clickable(onClick = onOpenAddGear)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(VoltIcons.Plus, null, tint = VoltColors.LaserCyan, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Gear", style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.LaserCyan, fontWeight = FontWeight.Bold))
            }
        }
        Spacer(Modifier.height(8.dp))
        if (profiles.isEmpty()) {
            Text(
                "No gear profiles yet. Add e.g. \"Stock 67W + Original Cable\" or run directly to auto-create one.",
                fontSize = 11.sp,
                color = VoltColors.TextTertiary
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                profiles.forEach { profile ->
                    val selected = profile.id == activeCableId || (activeCableId <= 0L && profile == profiles.first())
                    val border = if (selected) VoltColors.LaserCyan else VoltColors.MetallicBorder
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) VoltColors.LaserCyan.copy(alpha = 0.10f) else VoltColors.SlateElevated)
                            .border(1.dp, border, RoundedCornerShape(10.dp))
                            .clickable { onSelectProfile(profile) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(profile.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = VoltColors.TextPrimary)
                            Text(profile.adapterSpec, style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.TextSecondary))
                        }
                        if (selected) {
                            Icon(VoltIcons.Check, null, tint = VoltColors.LaserCyan, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    // 60-Second Guided Benchmark card
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentBorder = if (state.isRunning) VoltColors.ElectricEmerald else null
    ) {
        Text("60-SECOND USB-C BENCHMARK", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary))
        Spacer(Modifier.height(6.dp))
        if (state.isRunning) {
            Text(
                "${state.elapsedSec}s / ${state.targetSec}s · ${state.sampleCount} samples",
                style = TabularMono.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VoltColors.ElectricEmerald)
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { state.elapsedSec.toFloat() / state.targetSec.toFloat() },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = VoltColors.ElectricEmerald,
                trackColor = VoltColors.MetallicBorder
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BenchStat("LIVE W", "${"%.1f".format(state.liveWatts)}W", VoltColors.LaserCyan)
                BenchStat("VOLT", "${state.liveVoltageMv}mV", VoltColors.TextPrimary)
                BenchStat("CUR", "${"%.0f".format(state.liveCurrentMa)}mA", VoltColors.ElectricEmerald)
                BenchStat("TEMP", "${"%.1f".format(state.liveTempC)}°C", VoltColors.ThermalAmber)
            }
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) {
                Text("Cancel", color = VoltColors.AlertCrimson)
            }
        } else {
            Text(
                if (sample.isPluggedIn) {
                    "Charger detected (${sample.plugged.label}, ${"%.1f".format(sample.powerWatts)}W). Captures peak/sustained W, voltage sag, ripple jitter & °C/min."
                } else {
                    "Plug in a USB-C charger and cable to measure real wattage stability, ripple jitter, and grade your gear."
                },
                fontSize = 12.sp,
                color = VoltColors.TextSecondary
            )
            if (state.errorMessage != null) {
                Text(state.errorMessage, fontSize = 11.sp, color = VoltColors.AlertCrimson, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onStart,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (sample.isPluggedIn) VoltColors.ElectricEmerald else VoltColors.MetallicBorder,
                    contentColor = if (sample.isPluggedIn) VoltColors.OledBlack else VoltColors.TextSecondary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Start 60-Second Benchmark", fontWeight = FontWeight.Bold)
            }
        }
    }

    // Immediate report card
    state.lastReport?.let { r -> BenchmarkReportCard(r) }

    // Gear Leaderboard
    Text(
        "GEAR LEADERBOARD (${benchmarks.size})",
        style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary),
        modifier = Modifier.padding(top = 4.dp)
    )
    if (benchmarks.isEmpty()) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Run your first benchmark to compare cables and bricks side-by-side.", fontSize = 12.sp, color = VoltColors.TextTertiary)
        }
    } else {
        benchmarks.forEach { b ->
            val gColor = gradeColor(b.gradeLabel)
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = gColor.copy(alpha = 0.45f), padding = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(gColor.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                .border(1.dp, gColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (b.gradeLabel.length > 2) "F" else b.gradeLabel,
                                style = TabularMono.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = gColor)
                            )
                        }
                        Column {
                            Text(b.profileName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = VoltColors.TextPrimary)
                            Text(
                                "${"%.1f".format(b.sustainedAvgWatts)}W avg · ${"%.1f".format(b.peakWatts)}W peak · ${b.score}/100",
                                style = TabularMono.copy(fontSize = 11.sp, color = gColor)
                            )
                            Text(
                                "Sag ±${"%.0f".format(b.voltageSagStdDevMv)}mV · Ripple ${"%.1f".format(b.currentRippleIndex)}% · ${"%.1f".format(b.thermalRiseDegPerMin)}°C/m",
                                style = TabularMono.copy(fontSize = 9.sp, color = VoltColors.TextTertiary)
                            )
                        }
                    }
                    Icon(
                        VoltIcons.Trash,
                        contentDescription = "Delete benchmark",
                        tint = VoltColors.TextTertiary,
                        modifier = Modifier.size(18.dp).clickable { onDeleteBenchmark(b.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BenchmarkReportCard(r: CableBenchmarkReport) {
    val gColor = gradeColor(r.grade.label)
    GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = gColor) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("BENCHMARK COMPLETE", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = gColor))
            Text("GRADE ${r.grade.label.uppercase()} (${r.score})", style = TabularMono.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = gColor))
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BenchStat("PEAK", "${"%.1f".format(r.peakWatts)}W", VoltColors.ElectricEmerald)
            BenchStat("AVG", "${"%.1f".format(r.sustainedAvgWatts)}W", VoltColors.LaserCyan)
            BenchStat("SAG σ", "±${"%.0f".format(r.voltageSagStdDevMv)}mV", VoltColors.TextPrimary)
            BenchStat("RIPPLE", "${"%.1f".format(r.currentRippleIndex)}%", VoltColors.ThermalAmber)
        }
        Spacer(Modifier.height(6.dp))
        Text(r.summary, fontSize = 11.sp, color = VoltColors.TextSecondary)
    }
}

@Composable
private fun DrainDetectiveContent(
    sample: NormalizedSample,
    drainState: DrainDetectiveState,
    capacityMah: Double,
    hasTorch: Boolean,
    onTare: () -> Unit,
    onClearTare: () -> Unit,
    onToggleTorch: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onSetBrightness: (Float) -> Unit,
    onSetRefreshRate: (Float) -> Unit,
    onOpenWifi: () -> Unit,
    onOpenCellular: () -> Unit,
    onOpenBluetooth: () -> Unit
) {
    val baseMw = drainState.tareBaselineMw
    val baseMa = drainState.tareBaselineMa
    val deltaMw = if (baseMw != null) abs(sample.powerMw) - abs(baseMw) else null
    val deltaMa = if (baseMa != null) abs(sample.currentMa) - abs(baseMa) else null
    val deltaPct = if (baseMw != null && abs(baseMw) > 50.0 && deltaMw != null) {
        (deltaMw / abs(baseMw)) * 100.0
    } else null

    val estLifeImpactHours = if (baseMa != null && abs(baseMa) > 20.0 && abs(sample.currentMa) > 20.0) {
        val baseHrs = capacityMah / abs(baseMa)
        val curHrs = capacityMah / abs(sample.currentMa)
        curHrs - baseHrs
    } else null

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentBorder = if (baseMw != null) VoltColors.LaserCyan else null
    ) {
        Text("SUBSYSTEM DIFFERENTIAL BENCH", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary))
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column {
                Text("LIVE DRAW", style = TabularMono.copy(fontSize = 9.sp, color = VoltColors.TextTertiary))
                Text(
                    "${"%.0f".format(abs(sample.powerMw))} mW",
                    style = TabularMono.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold, color = VoltColors.TextPrimary)
                )
                Text("${"%.0f".format(abs(sample.currentMa))} mA · ${sample.voltageMv} mV", style = TabularMono.copy(fontSize = 11.sp, color = VoltColors.TextSecondary))
            }
            if (deltaMw != null && deltaMa != null) {
                val dc = if (deltaMw > 40) VoltColors.AlertCrimson else if (deltaMw < -40) VoltColors.ElectricEmerald else VoltColors.LaserCyan
                Column(horizontalAlignment = Alignment.End) {
                    Text("DELTA VS TARE", style = TabularMono.copy(fontSize = 9.sp, color = dc))
                    Text(
                        "${if (deltaMw >= 0) "+" else ""}${"%.0f".format(deltaMw)} mW",
                        style = TabularMono.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = dc)
                    )
                    Text(
                        "${if (deltaMa >= 0) "+" else ""}${"%.0f".format(deltaMa)} mA" +
                            (deltaPct?.let { " (${if (it >= 0) "+" else ""}${"%.0f".format(it)}%)" } ?: ""),
                        style = TabularMono.copy(fontSize = 10.sp, color = dc)
                    )
                    estLifeImpactHours?.let {
                        Text(
                            "Life: ${if (it >= 0) "+" else ""}${"%.1f".format(it)} h est.",
                            style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.TextSecondary)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onTare,
                colors = ButtonDefaults.buttonColors(containerColor = VoltColors.LaserCyan, contentColor = VoltColors.OledBlack),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(if (baseMw == null) "Zero / Tare Baseline" else "Re-Zero Tare", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            if (baseMw != null) {
                TextButton(onClick = onClearTare) {
                    Text("Clear", color = VoltColors.TextSecondary)
                }
            }
        }
        if (baseMw != null) {
            Text(
                "Locked baseline: ${"%.0f".format(abs(baseMa ?: 0.0))} mA / ${"%.0f".format(abs(baseMw))} mW. Toggle hardware below to see real delta.",
                fontSize = 10.sp,
                color = VoltColors.TextTertiary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }

    // In-app interactive hardware controls
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("IN-APP HARDWARE TOGGLES", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary))
        Spacer(Modifier.height(8.dp))

        val bVal = if (drainState.brightnessFraction < 0f) 0.5f else drainState.brightnessFraction
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Display Brightness", fontSize = 12.sp, color = VoltColors.TextPrimary)
            Text(
                if (drainState.brightnessFraction < 0f) "Auto" else "${(bVal * 100).toInt()}%",
                style = TabularMono.copy(fontSize = 12.sp, color = VoltColors.LaserCyan)
            )
        }
        Slider(
            value = bVal,
            onValueChange = onSetBrightness,
            valueRange = 0.1f..1.0f,
            colors = SliderDefaults.colors(thumbColor = VoltColors.LaserCyan, activeTrackColor = VoltColors.LaserCyan)
        )

        Spacer(Modifier.height(6.dp))
        Text("Refresh Rate Target", fontSize = 12.sp, color = VoltColors.TextPrimary)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ToggleChip("Auto", drainState.preferredRefreshHz == 0f, Modifier.weight(1f)) { onSetRefreshRate(0f) }
            ToggleChip("60 Hz", drainState.preferredRefreshHz == 60f, Modifier.weight(1f)) { onSetRefreshRate(60f) }
            ToggleChip("120 Hz", drainState.preferredRefreshHz == 120f, Modifier.weight(1f)) { onSetRefreshRate(120f) }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ToggleChip(
                label = if (drainState.torchEnabled) "Torch ON" else "Torch OFF",
                active = drainState.torchEnabled,
                enabled = hasTorch,
                modifier = Modifier.weight(1f),
                onClick = onToggleTorch
            )
            ToggleChip(
                label = if (drainState.speakerEnabled) "Speaker ON" else "Speaker Tone",
                active = drainState.speakerEnabled,
                modifier = Modifier.weight(1f),
                onClick = onToggleSpeaker
            )
        }
    }

    // Radio quick panels
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("RADIO PANELS (TEST & RETURN)", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ToggleChip("Wi-Fi Panel", false, Modifier.weight(1f), onClick = onOpenWifi)
            ToggleChip("5G / Data", false, Modifier.weight(1f), onClick = onOpenCellular)
            ToggleChip("Bluetooth", false, Modifier.weight(1f), onClick = onOpenBluetooth)
        }
    }
}

@Composable
private fun ModeTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) VoltColors.SlateElevated else Color.Transparent, shape)
            .border(1.dp, if (selected) VoltColors.MetallicTopLit else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = TabularMono.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) VoltColors.LaserCyan else VoltColors.TextSecondary
            )
        )
    }
}

@Composable
private fun ToggleChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val bg = if (active) VoltColors.ElectricEmerald.copy(alpha = 0.16f) else VoltColors.SlateElevated
    val border = if (active) VoltColors.ElectricEmerald else VoltColors.MetallicBorder
    val fg = when {
        !enabled -> VoltColors.TextTertiary
        active -> VoltColors.ElectricEmerald
        else -> VoltColors.TextPrimary
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = TabularMono.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = fg), maxLines = 1)
    }
}

@Composable
private fun BenchStat(label: String, value: String, color: Color) {
    Column {
        Text(label, style = TabularMono.copy(fontSize = 9.sp, color = VoltColors.TextTertiary))
        Text(value, style = TabularMono.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = color))
    }
}

@Composable
private fun AddCableProfileDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var spec by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VoltColors.SlateSurface,
        title = { Text("Add Cable & Charger Profile", color = VoltColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name (e.g., Stock 67W + Original)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = spec,
                    onValueChange = { spec = it },
                    label = { Text("Adapter Spec (e.g., PD 3.0 / PPS 45W)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, spec) }, enabled = name.isNotBlank()) {
                Text("Save", color = VoltColors.LaserCyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = VoltColors.TextSecondary)
            }
        }
    )
}
