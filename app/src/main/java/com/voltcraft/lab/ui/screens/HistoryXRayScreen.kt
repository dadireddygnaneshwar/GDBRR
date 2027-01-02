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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltcraft.lab.core.DiagnosticMarkerType
import com.voltcraft.lab.data.db.ChargeSessionEntity
import com.voltcraft.lab.ui.SelectedSessionXRay
import com.voltcraft.lab.ui.components.ChargeCurveXRayCanvas
import com.voltcraft.lab.ui.components.GlassCard
import com.voltcraft.lab.ui.components.markerColor
import com.voltcraft.lab.ui.theme.TabularMono
import com.voltcraft.lab.ui.theme.VoltColors
import com.voltcraft.lab.ui.theme.VoltIcons
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryXRayScreen(
    sessions: List<ChargeSessionEntity>,
    selectedXRay: SelectedSessionXRay?,
    onSelectSession: (ChargeSessionEntity) -> Unit,
    onCloseXRay: () -> Unit,
    onDeleteSession: (Long) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()) }

    if (selectedXRay != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.clickable(onClick = onCloseXRay),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(VoltIcons.Back, contentDescription = "Back", tint = VoltColors.LaserCyan, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Charging Speed & Heat Chart", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = VoltColors.TextPrimary)
                }
                Icon(
                    VoltIcons.Trash,
                    contentDescription = "Delete session",
                    tint = VoltColors.TextTertiary,
                    modifier = Modifier.size(18.dp).clickable { onDeleteSession(selectedXRay.session.id) }
                )
            }

            val s = selectedXRay.session
            GlassCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(dateFmt.format(Date(s.startWallMs)), style = TabularMono.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VoltColors.TextPrimary))
                        Text("${s.cableProfileName} · ${s.pluggedSource}", fontSize = 11.sp, color = VoltColors.TextSecondary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${"%.0f".format(s.startLevel)}% → ${"%.0f".format(s.endLevel)}%", style = TabularMono.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = VoltColors.ElectricEmerald))
                        Text("Top ${"%.1f".format(s.peakWatts)} W · Max ${"%.1f".format(s.maxTempC)}°C", style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.TextSecondary))
                    }
                }
            }

            Text(
                "Slide your finger left or right across the chart to inspect charging speed and battery temperature at any minute.",
                fontSize = 11.sp,
                color = VoltColors.TextSecondary
            )

            ChargeCurveXRayCanvas(
                points = selectedXRay.points,
                markers = selectedXRay.markers
            )

            // Diagnostic markers in plain English
            Text(
                "KEY MOMENTS FOUND (${selectedXRay.markers.size})",
                style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary)
            )
            if (selectedXRay.markers.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Text("Smooth charge — no overheating slowdowns detected.", fontSize = 12.sp, color = VoltColors.TextTertiary)
                }
            } else {
                selectedXRay.markers.forEach { m ->
                    val mc = markerColor(m.type)
                    val friendlyTitle = when (m.type) {
                        DiagnosticMarkerType.PEAK_POWER -> "Fastest Speed"
                        DiagnosticMarkerType.THERMAL_THROTTLE_CLIFF -> "Slowed Down (Too Warm)"
                        DiagnosticMarkerType.CC_CV_KNEE -> "Normal Slowdown Near Full"
                        DiagnosticMarkerType.TRUE_SATURATION -> "Actually 100% Full"
                    }
                    val helper = when (m.type) {
                        DiagnosticMarkerType.PEAK_POWER -> "Highest charging power during this charge."
                        DiagnosticMarkerType.THERMAL_THROTTLE_CLIFF -> "Phone reduced speed to keep the battery cool."
                        DiagnosticMarkerType.CC_CV_KNEE -> "Healthy slow-down above ~70–85% to protect battery life."
                        DiagnosticMarkerType.TRUE_SATURATION -> "Power slowed below 60 mA — truly full."
                    }
                    GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = mc.copy(alpha = 0.55f), padding = 12.dp) {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(modifier = Modifier.padding(top = 4.dp).size(10.dp).background(mc, RoundedCornerShape(50)))
                            Column {
                                Text(friendlyTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = mc)
                                Text(m.detail, style = TabularMono.copy(fontSize = 11.sp, color = VoltColors.TextPrimary))
                                Text(helper, fontSize = 10.sp, color = VoltColors.TextTertiary, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Export & Settings quick strip
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionStripButton("Save CSV", VoltIcons.Download, VoltColors.LaserCyan, onExportCsv, Modifier.weight(1f))
            ActionStripButton("Save JSON", VoltIcons.Download, VoltColors.ElectricEmerald, onExportJson, Modifier.weight(1f))
            ActionStripButton("Settings", VoltIcons.Settings, VoltColors.TextSecondary, onOpenSettings, Modifier.weight(1f))
        }

        Column(modifier = Modifier.padding(top = 4.dp)) {
            Text(
                "PAST CHARGING SESSIONS (${sessions.size})",
                style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, color = VoltColors.TextSecondary)
            )
            Text(
                "Tap any session below to see its speed & temperature chart.",
                fontSize = 11.sp,
                color = VoltColors.TextTertiary
            )
        }

        if (sessions.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "No charging sessions saved yet.\n\nNext time you plug in your phone, VoltCraft automatically records the speed and heat chart, then stops the moment you unplug.",
                    fontSize = 12.sp,
                    color = VoltColors.TextSecondary,
                    lineHeight = 18.sp
                )
            }
        } else {
            sessions.forEach { s ->
                val durMin = ((s.endWallMs - s.startWallMs) / 60_000L).coerceAtLeast(1L)
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    padding = 12.dp,
                    onClick = { onSelectSession(s) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    dateFmt.format(Date(s.startWallMs)),
                                    style = TabularMono.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VoltColors.TextPrimary)
                                )
                                if (s.isTrueSaturated) {
                                    Text(
                                        "100% FULL",
                                        style = TabularMono.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold, color = VoltColors.ElectricEmerald),
                                        modifier = Modifier
                                            .background(VoltColors.ElectricEmerald.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                "${s.cableProfileName} · ${durMin} min · ${s.pluggedSource}",
                                fontSize = 11.sp,
                                color = VoltColors.TextSecondary
                            )
                            Text(
                                "Top ${"%.1f".format(s.peakWatts)} W · Avg ${"%.1f".format(s.avgWatts)} W · Max ${"%.1f".format(s.maxTempC)}°C" +
                                    (s.estimatedCapacityMah?.let { " · Est ${"%.0f".format(it)} mAh" } ?: ""),
                                style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.TextTertiary),
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${"%.0f".format(s.startLevel)}→${"%.0f".format(s.endLevel)}%",
                                style = TabularMono.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = VoltColors.LaserCyan)
                            )
                            Icon(VoltIcons.ChevronRight, null, tint = VoltColors.TextTertiary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ActionStripButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(VoltColors.SlateSurface, RoundedCornerShape(12.dp))
            .border(1.dp, VoltColors.MetallicBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = TabularMono.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = color), maxLines = 1)
    }
}
