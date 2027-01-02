package com.voltcraft.lab

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.voltcraft.lab.core.CellArchitecture
import com.voltcraft.lab.ui.VoltCraftViewModel
import com.voltcraft.lab.ui.screens.GuideSheet
import com.voltcraft.lab.ui.screens.HealthScreen
import com.voltcraft.lab.ui.screens.HistoryXRayScreen
import com.voltcraft.lab.ui.screens.LabScreen
import com.voltcraft.lab.ui.screens.PulseScreen
import com.voltcraft.lab.ui.screens.SettingsSheet
import com.voltcraft.lab.ui.theme.TabularMono
import com.voltcraft.lab.ui.theme.VoltColors
import com.voltcraft.lab.ui.theme.VoltCraftTheme
import com.voltcraft.lab.ui.theme.VoltIcons
import kotlinx.coroutines.launch

private enum class VoltTab(val label: String, val icon: ImageVector) {
    PULSE("Live", VoltIcons.Pulse),
    LAB("Test", VoltIcons.Lab),
    HEALTH("Health", VoltIcons.Health),
    HISTORY("History", VoltIcons.History)
}

class MainActivity : ComponentActivity() {

    private val viewModel: VoltCraftViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Strict zero-drain guarantee: live polling stops automatically whenever app leaves STARTED
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.runForegroundTelemetryLoop()
            }
        }

        setContent {
            VoltCraftTheme {
                VoltCraftRoot(activity = this, viewModel = viewModel)
            }
        }
    }

    override fun onStop() {
        viewModel.releaseLabSubsystems(this)
        super.onStop()
    }
}

@Composable
private fun VoltCraftRoot(activity: Activity, viewModel: VoltCraftViewModel) {
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(VoltTab.PULSE) }
    var showSettings by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }

    val sample by viewModel.liveSample.collectAsStateWithLifecycle()
    val eta by viewModel.eta.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val estimatedCap by viewModel.estimatedCapacityMah.collectAsStateWithLifecycle()
    val sparkVersion by viewModel.sparklineVersion.collectAsStateWithLifecycle()
    val fgsFallback by viewModel.fgsFallbackActive.collectAsStateWithLifecycle()

    val benchmarkState by viewModel.benchmarkState.collectAsStateWithLifecycle()
    val cableProfiles by viewModel.cableProfiles.collectAsStateWithLifecycle()
    val benchmarks by viewModel.benchmarks.collectAsStateWithLifecycle()
    val drainState by viewModel.drainDetective.collectAsStateWithLifecycle()

    val chargeSessions by viewModel.chargeSessions.collectAsStateWithLifecycle()
    val sleepSessions by viewModel.sleepSessions.collectAsStateWithLifecycle()
    val screenSessions by viewModel.screenSessions.collectAsStateWithLifecycle()
    val appDrains by viewModel.appDrains.collectAsStateWithLifecycle()
    val selectedXRay by viewModel.selectedXRay.collectAsStateWithLifecycle()

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val csvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = viewModel.generateCsvExport()
                runCatching {
                    activity.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray()) }
                    Toast.makeText(activity, "CSV exported successfully", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(activity, "Export failed", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = viewModel.generateJsonExport()
                runCatching {
                    activity.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray()) }
                    Toast.makeText(activity, "JSON exported successfully", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(activity, "Export failed", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val tonePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                res.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                res.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (uri != null) viewModel.setAlarmToneUri(uri.toString())
        }
    }

    fun requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun toggleFloatingHud(desired: Boolean) {
        if (desired && !Settings.canDrawOverlays(activity)) {
            Toast.makeText(activity, "Grant 'Display over other apps' for the live pill", Toast.LENGTH_SHORT).show()
            runCatching {
                activity.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}"))
                )
            }
            return
        }
        viewModel.setFloatingHudEnabled(desired)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VoltColors.OledBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Minimal precision top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(VoltColors.SlateElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, VoltColors.LaserCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(VoltIcons.Bolt, null, tint = VoltColors.ElectricEmerald, modifier = Modifier.size(16.dp))
                }
                Text(
                    "VOLTCRAFT",
                    style = TabularMono.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp,
                        color = VoltColors.TextPrimary
                    )
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val archTag = when (settings.cellArchitecture) {
                    CellArchitecture.DUAL_CELL_2S -> "2-Cell"
                    CellArchitecture.CUSTOM -> "${"%.1f".format(settings.customMultiplier)}×"
                    else -> "1-Cell"
                }
                Text(
                    text = "$archTag · Offline",
                    style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.LaserCyan, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(VoltColors.SlateElevated)
                        .border(1.dp, VoltColors.MetallicBorder, RoundedCornerShape(8.dp))
                        .clickable { showSettings = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                Icon(
                    VoltIcons.Help,
                    contentDescription = "How to use VoltCraft",
                    tint = VoltColors.LaserCyan,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable { showGuide = true }
                )
                Icon(
                    VoltIcons.Settings,
                    contentDescription = "Settings",
                    tint = VoltColors.TextSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable { showSettings = true }
                )
            }
        }

        // Main screen slot
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Crossfade(targetState = activeTab, label = "tab_fade") { tab ->
                when (tab) {
                    VoltTab.PULSE -> PulseScreen(
                        sample = sample,
                        eta = eta,
                        settings = settings,
                        estimatedCapacityMah = estimatedCap,
                        sparklineWatts = viewModel.sparklineWattsBuffer,
                        sparklineTemps = viewModel.sparklineTempBuffer,
                        sparklineCount = viewModel.sparklineCount,
                        sparklineVersion = sparkVersion,
                        fgsFallbackActive = fgsFallback,
                        onToggleChargeLimit = {
                            requestNotifPermissionIfNeeded()
                            viewModel.setChargeLimit(!settings.chargeLimitEnabled)
                        },
                        onToggleOverheat = {
                            requestNotifPermissionIfNeeded()
                            viewModel.setOverheatAlert(!settings.overheatAlertEnabled)
                        },
                        onToggleFloatingHud = { toggleFloatingHud(!settings.floatingHudEnabled) },
                        onEnable2S = { viewModel.setCellArchitecture(CellArchitecture.DUAL_CELL_2S, 2.0) },
                        onDismissCalibrationHint = { viewModel.dismissCalibrationWizard() },
                        onDismissWelcomeGuide = { viewModel.dismissWelcomeGuide() },
                        onOpenGuide = { showGuide = true },
                        onOpenSettings = { showSettings = true }
                    )

                    VoltTab.LAB -> LabScreen(
                        activity = activity,
                        sample = sample,
                        benchmarkState = benchmarkState,
                        cableProfiles = cableProfiles,
                        activeCableId = settings.activeCableProfileId,
                        benchmarks = benchmarks,
                        drainState = drainState,
                        capacityMah = estimatedCap ?: settings.designCapacityMah.toDouble(),
                        subsystemToggler = viewModel.subsystemToggler,
                        onSetHighSpeed = viewModel::setHighSpeedLabActive,
                        onStartBenchmark = viewModel::startBenchmark,
                        onCancelBenchmark = { viewModel.cancelBenchmark() },
                        onAddCableProfile = viewModel::addCableProfile,
                        onSelectCableProfile = viewModel::selectActiveCable,
                        onDeleteBenchmark = viewModel::deleteBenchmark,
                        onTareBaseline = viewModel::tareBaseline,
                        onClearTare = viewModel::clearTare,
                        onToggleTorch = viewModel::toggleTorch,
                        onToggleSpeaker = viewModel::toggleSpeakerTone,
                        onSetBrightness = { viewModel.setBrightnessOverride(activity, it) },
                        onSetRefreshRate = { viewModel.setRefreshRateOverride(activity, it) },
                        onReleaseLab = { viewModel.releaseLabSubsystems(activity) }
                    )

                    VoltTab.HEALTH -> HealthScreen(
                        sample = sample,
                        settings = settings,
                        estimatedCapacityMah = estimatedCap,
                        capacitySampleCount = chargeSessions.count { it.estimatedCapacityMah != null && !it.wasInterrupted },
                        sleepSessions = sleepSessions,
                        screenSessions = screenSessions,
                        appDrains = appDrains,
                        healthStatusText = viewModel.healthStatusText(sample.healthCode)
                    )

                    VoltTab.HISTORY -> HistoryXRayScreen(
                        sessions = chargeSessions,
                        selectedXRay = selectedXRay,
                        onSelectSession = viewModel::openSessionXRay,
                        onCloseXRay = viewModel::closeSessionXRay,
                        onDeleteSession = viewModel::deleteSession,
                        onExportCsv = { csvExportLauncher.launch("voltcraft_report.csv") },
                        onExportJson = { jsonExportLauncher.launch("voltcraft_report.json") },
                        onOpenSettings = { showSettings = true }
                    )
                }
            }
        }

        // Sleek 4-tab OLED bottom navigation bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VoltColors.SlateSurface)
                .border(1.dp, VoltColors.MetallicBorder)
                .padding(vertical = 8.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            VoltTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val tint = if (selected) VoltColors.LaserCyan else VoltColors.TextTertiary
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) VoltColors.LaserCyan.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable {
                            activeTab = tab
                            if (tab != VoltTab.HISTORY) viewModel.closeSessionXRay()
                        }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(tab.icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(2.dp))
                    Text(
                        tab.label,
                        style = TabularMono.copy(
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tint
                        )
                    )
                }
            }
        }
    }

    if (showSettings) {
        SettingsSheet(
            settings = settings,
            onDismiss = { showSettings = false },
            onSetCellArch = viewModel::setCellArchitecture,
            onSetDesignCapacity = viewModel::setDesignCapacity,
            onSetChargeLimit = { en, pct ->
                if (en) requestNotifPermissionIfNeeded()
                viewModel.setChargeLimit(en, pct)
            },
            onSetTrueSaturation = {
                if (it) requestNotifPermissionIfNeeded()
                viewModel.setTrueSaturationAlert(it)
            },
            onSetOverheat = { en, t ->
                if (en) requestNotifPermissionIfNeeded()
                viewModel.setOverheatAlert(en, t)
            },
            onSetSuddenUnplug = viewModel::setSuddenUnplugAlert,
            onSetLowBattery = { en, p -> viewModel.setLowBatteryAlert(en, p) },
            onSetProgressiveVolume = viewModel::setProgressiveVolume,
            onPickAlarmTone = {
                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                }
                tonePickerLauncher.launch(intent)
            },
            onToggleFloatingHud = ::toggleFloatingHud,
            onExportCsv = { csvExportLauncher.launch("voltcraft_report.csv") },
            onExportJson = { jsonExportLauncher.launch("voltcraft_report.json") }
        )
    }

    if (showGuide) {
        GuideSheet(onDismiss = { showGuide = false })
    }
}
