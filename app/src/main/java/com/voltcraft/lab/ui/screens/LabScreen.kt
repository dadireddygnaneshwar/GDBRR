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
    var mode by remember { mutableIntStateOf(0) } // 0 = Test Cable, 1 = Find Drain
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
        // Plain-English top mode switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VoltColors.SlateSurface, RoundedCornerShape(14.dp))
                .border(1.dp, VoltColors.MetallicBorder, RoundedCornerShape(14.dp))
                .padding(4.dp)
        ) {
            ModeTab("Test Cable", mode == 0, Modifier.weight(1f)) { mode = 0 }
            ModeTab("Find Drain", mode == 1, Modifier.weight(1f)) { mode = 1 }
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
    // Plain-English intro + 3 steps
    GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = VoltColors.LaserCyan.copy(alpha = 0.45f), padding = 12.dp) {
        Text("Check if your cable & charger are healthy", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = VoltColors.TextPrimary)
        Text(
            "1. Pick or name your cable & brick below.\n" +
                "2. Plug in and run the 60-second test.\n" +
                "3. Compare scores (S = Best · F = Replace cable).",
            fontSize = 11.sp,
            color = VoltColors.TextSecondary,
            lineHeight = 16.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }

    // Gear Profile selector
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("STEP 1 · PICK YOUR CHARGER / CABLE", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.6.sp, color = VoltColors.TextSecondary))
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
                Text("Add Name", style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.LaserCyan, fontWeight = FontWeight.Bold))
            }
        }
        Spacer(Modifier.height(8.dp))
        if (profiles.isEmpty()) {
            Text(
                "Tap \"Add Name\" to label your cable (like \"Original 65W\" or \"Bedside Cable\"), or start the test right away to create a default profile.",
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
        Text("STEP 2 · RUN 60-SECOND SPEED TEST", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.6.sp, color = VoltColors.TextSecondary))
        Spacer(Modifier.height(6.dp))
        if (state.isRunning) {
            Text(
                "${state.elapsedSec}s of ${state.targetSec}s · Testing…",
                style = TabularMono.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VoltColors.ElectricEmerald)
            )
            Text("Keep the cable plugged in and phone still.", fontSize = 11.sp, color = VoltColors.TextSecondary)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { state.elapsedSec.toFloat() / state.targetSec.toFloat() },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = VoltColors.ElectricEmerald,
                trackColor = VoltColors.MetallicBorder
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BenchStat("SPEED", "${"%.1f".format(state.liveWatts)} W", "Now", VoltColors.LaserCyan)
                BenchStat("VOLT", "${state.liveVoltageMv}", "mV", VoltColors.TextPrimary)
                BenchStat("FLOW", "${"%.0f".format(state.liveCurrentMa)}", "mA", VoltColors.ElectricEmerald)
                BenchStat("TEMP", "${"%.1f".format(state.liveTempC)}°C", "Now", VoltColors.ThermalAmber)
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) {
                Text("Cancel Test", color = VoltColors.AlertCrimson)
            }
        } else {
            Text(
                if (sample.isPluggedIn) {
                    "Charger connected (${sample.plugged.label}, ${"%.1f".format(sample.powerWatts)} W right now). Tap below to measure speed, power stability, and heat."
                } else {
                    "Plug in a charger and cable first. Then tap below to test how fast and steady they are."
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
                Text("Start 60-Second Cable Test", fontWeight = FontWeight.Bold)
            }
        }
    }

    // Immediate report card
    state.lastReport?.let { r -> BenchmarkReportCard(r) }

    // Gear Leaderboard
    Text(
        "STEP 3 · SAVED RESULTS (${benchmarks.size})",
        style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.6.sp, color = VoltColors.TextSecondary),
        modifier = Modifier.padding(top = 4.dp)
    )
    if (benchmarks.isEmpty()) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("No tests yet. Test 2 different cables to see which one charges faster and safer.", fontSize = 12.sp, color = VoltColors.TextTertiary)
        }
    } else {
        benchmarks.forEach { b ->
            val gColor = gradeColor(b.gradeLabel)
            val gradeWord = gradeMeaning(b.gradeLabel)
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
                            Text("${b.profileName} · $gradeWord", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = VoltColors.TextPrimary)
                            Text(
                                "Avg ${"%.1f".format(b.sustainedAvgWatts)} W · Top ${"%.1f".format(b.peakWatts)} W · Score ${b.score}/100",
                                style = TabularMono.copy(fontSize = 11.sp, color = gColor)
                            )
                            Text(
                                "Drop ±${"%.0f".format(b.voltageSagStdDevMv)}mV · Wobble ${"%.1f".format(b.currentRippleIndex)}% · Heat +${"%.1f".format(b.thermalRiseDegPerMin)}°C/min",
                                style = TabularMono.copy(fontSize = 9.sp, color = VoltColors.TextTertiary)
                            )
                        }
                    }
                    Icon(
                        VoltIcons.Trash,
                        contentDescription = "Delete test",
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
    val meaning = gradeMeaning(r.grade.label)
    GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = gColor) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("TEST RESULT", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = gColor))
            Text("${r.grade.label} · $meaning (${r.score}/100)", style = TabularMono.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = gColor))
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BenchStat("TOP", "${"%.1f".format(r.peakWatts)} W", "Best speed", VoltColors.ElectricEmerald)
            BenchStat("AVERAGE", "${"%.1f".format(r.sustainedAvgWatts)} W", "Steady", VoltColors.LaserCyan)
            BenchStat("DROP", "±${"%.0f".format(r.voltageSagStdDevMv)}", "Lower=better", VoltColors.TextPrimary)
            BenchStat("WOBBLE", "${"%.1f".format(r.currentRippleIndex)}%", "Lower=better", VoltColors.ThermalAmber)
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

    // Step-by-step plain-English instructions
    GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = VoltColors.LaserCyan.copy(alpha = 0.45f), padding = 12.dp) {
        Text("Find out which feature drains your battery", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = VoltColors.TextPrimary)
        Text(
            "Step 1: Hold phone still (unplugged) and tap \"Save Starting Point\".\n" +
                "Step 2: Turn ONE thing ON or OFF below (brightness, 120 Hz, torch, Wi-Fi).\n" +
                "Step 3: Wait 3–5 seconds and read how much extra power it uses.",
            fontSize = 11.sp,
            color = VoltColors.TextSecondary,
            lineHeight = 16.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentBorder = if (baseMw != null) VoltColors.LaserCyan else null
    ) {
        Text("LIVE POWER COMPARISON", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary))
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column {
                Text("POWER NOW", style = TabularMono.copy(fontSize = 9.sp, color = VoltColors.TextTertiary))
                Text(
                    "${"%.0f".format(abs(sample.powerMw))} mW",
                    style = TabularMono.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold, color = VoltColors.TextPrimary)
                )
                Text("${"%.0f".format(abs(sample.currentMa))} mA · ${sample.voltageMv} mV", style = TabularMono.copy(fontSize = 11.sp, color = VoltColors.TextSecondary))
            }
            if (deltaMw != null && deltaMa != null) {
                val dc = if (deltaMw > 40) VoltColors.AlertCrimson else if (deltaMw < -40) VoltColors.ElectricEmerald else VoltColors.LaserCyan
                Column(horizontalAlignment = Alignment.End) {
                    Text("CHANGE VS START", style = TabularMono.copy(fontSize = 9.sp, color = dc))
                    Text(
                        "${if (deltaMw >= 0) "+" else ""}${"%.0f".format(deltaMw)} mW",
                        style = TabularMono.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = dc)
                    )
                    Text(
                        "${if (deltaMa >= 0) "+" else ""}${"%.0f".format(deltaMa)} mA" +
                            (deltaPct?.let { " (${if (it >= 0) "+" else ""}${"%.0f".format(it)}%)" } ?: ""),
                        style = TabularMono.copy(fontSize = 10.sp, color = dc)
                    )
                }
            }
        }

        if (deltaMw != null) {
            val sentence = when {
                deltaMw > 50 -> "Using ${"%.0f".format(deltaMw)} mW MORE power" +
                    (estLifeImpactHours?.let { if (it < -0.1) " (about ${"%.1f".format(abs(it))} fewer hours of battery)." else "." } ?: ".")
                deltaMw < -50 -> "Saving ${"%.0f".format(abs(deltaMw))} mW of power" +
                    (estLifeImpactHours?.let { if (it > 0.1) " (about ${"%.1f".format(it)} extra hours of battery)." else "." } ?: ".")
                else -> "About the same as your starting point. Try toggling a feature below."
            }
            Text(
                sentence,
                fontSize = 11.sp,
                color = VoltColors.TextPrimary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onTare,
                colors = ButtonDefaults.buttonColors(containerColor = VoltColors.LaserCyan, contentColor = VoltColors.OledBlack),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(if (baseMw == null) "Save Starting Point" else "Reset Starting Point", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            if (baseMw != null) {
                TextButton(onClick = onClearTare) {
                    Text("Clear", color = VoltColors.TextSecondary)
                }
            }
        }
        if (baseMw != null) {
            Text(
                "Saved start: ${"%.0f".format(abs(baseMa ?: 0.0))} mA / ${"%.0f".format(abs(baseMw))} mW.",
                fontSize = 10.sp,
                color = VoltColors.TextTertiary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }

    // In-app interactive hardware controls
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("TRY TURNING THINGS ON OR OFF", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.6.sp, color = VoltColors.TextSecondary))
        Spacer(Modifier.height(8.dp))

        val bVal = if (drainState.brightnessFraction < 0f) 0.5f else drainState.brightnessFraction
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Screen Brightness (this screen)", fontSize = 12.sp, color = VoltColors.TextPrimary)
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
        Text("Screen Smoothness (higher = smoother, more drain)", fontSize = 12.sp, color = VoltColors.TextPrimary)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ToggleChip("Auto", drainState.preferredRefreshHz == 0f, Modifier.weight(1f)) { onSetRefreshRate(0f) }
            ToggleChip("60 Hz", drainState.preferredRefreshHz == 60f, Modifier.weight(1f)) { onSetRefreshRate(60f) }
            ToggleChip("120 Hz", drainState.preferredRefreshHz == 120f, Modifier.weight(1f)) { onSetRefreshRate(120f) }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ToggleChip(
                label = if (drainState.torchEnabled) "Flashlight ON" else "Flashlight OFF",
                active = drainState.torchEnabled,
                enabled = hasTorch,
                modifier = Modifier.weight(1f),
                onClick = onToggleTorch
            )
            ToggleChip(
                label = if (drainState.speakerEnabled) "Sound Test ON" else "Sound Test OFF",
                active = drainState.speakerEnabled,
                modifier = Modifier.weight(1f),
                onClick = onToggleSpeaker
            )
        }
        Text(
            "Flashlight, sound, brightness & refresh reset automatically when you leave this app.",
            fontSize = 10.sp,
            color = VoltColors.TextTertiary,
            modifier = Modifier.padding(top = 6.dp)
        )
    }

    // Radio quick panels
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("WIRELESS SETTINGS (TOGGLE & COME BACK)", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.6.sp, color = VoltColors.TextSecondary))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ToggleChip("Wi-Fi", false, Modifier.weight(1f), onClick = onOpenWifi)
            ToggleChip("5G / Data", false, Modifier.weight(1f), onClick = onOpenCellular)
            ToggleChip("Bluetooth", false, Modifier.weight(1f), onClick = onOpenBluetooth)
        }
    }
}

private fun gradeMeaning(gradeLabel: String): String = when (gradeLabel) {
    "S" -> "Excellent"
    "A" -> "Great"
    "B" -> "Good"
    "C" -> "Fair"
    else -> "Replace"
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
                fontSize = 12.sp,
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
private fun BenchStat(label: String, value: String, hint: String, color: Color) {
    Column {
        Text(label, style = TabularMono.copy(fontSize = 9.sp, color = VoltColors.TextTertiary))
        Text(value, style = TabularMono.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = color))
        Text(hint, fontSize = 9.sp, color = VoltColors.TextTertiary)
    }
}

@Composable
private fun AddCableProfileDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var spec by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VoltColors.SlateSurface,
        title = { Text("Name Your Cable / Charger", color = VoltColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Give it a name you'll recognize when comparing results.", fontSize = 12.sp, color = VoltColors.TextSecondary)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("e.g., Original 67W + Box Cable") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = spec,
                    onValueChange = { spec = it },
                    label = { Text("Notes (e.g., Bedside / 2m / Car)") },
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
