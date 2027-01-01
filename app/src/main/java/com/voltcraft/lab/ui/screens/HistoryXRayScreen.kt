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
                    Text("Charge Curve X-Ray", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = VoltColors.TextPrimary)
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
                        Text("Peak ${"%.1f".format(s.peakWatts)}W · Max ${"%.1f".format(s.maxTempC)}°C", style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.TextSecondary))
                    }
                }
            }

            ChargeCurveXRayCanvas(
                points = selectedXRay.points,
                markers = selectedXRay.markers
            )

            // Diagnostic markers list
            Text(
                "SMART DIAGNOSTIC MARKERS (${selectedXRay.markers.size})",
                style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary)
            )
            if (selectedXRay.markers.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Text("No thermal cliffs or taper knees detected in this window.", fontSize = 12.sp, color = VoltColors.TextTertiary)
                }
            } else {
                selectedXRay.markers.forEach { m ->
                    val mc = markerColor(m.type)
                    GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = mc.copy(alpha = 0.55f), padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(modifier = Modifier.size(10.dp).background(mc, RoundedCornerShape(50)))
                            Column {
                                Text(m.type.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = mc)
                                Text(m.detail, style = TabularMono.copy(fontSize = 11.sp, color = VoltColors.TextPrimary))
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
            ActionStripButton("Export CSV", VoltIcons.Download, VoltColors.LaserCyan, onExportCsv, Modifier.weight(1f))
            ActionStripButton("Export JSON", VoltIcons.Download, VoltColors.ElectricEmerald, onExportJson, Modifier.weight(1f))
            ActionStripButton("Settings", VoltIcons.Settings, VoltColors.TextSecondary, onOpenSettings, Modifier.weight(1f))
        }

        Text(
            "CHARGE SESSION HISTORY (${sessions.size})",
            style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary),
            modifier = Modifier.padding(top = 4.dp)
        )

        if (sessions.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "No charge sessions recorded yet. Plug in your phone — VoltCraft automatically logs the CC/CV curve, thermal throttle cliffs, and capacity estimates while charging, then shuts down immediately on unplug.",
                    fontSize = 12.sp,
                    color = VoltColors.TextTertiary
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
                                        "SATURATED",
                                        style = TabularMono.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold, color = VoltColors.ElectricEmerald),
                                        modifier = Modifier
                                            .background(VoltColors.ElectricEmerald.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                "${s.cableProfileName} · ${durMin}m · ${s.pluggedSource}",
                                fontSize = 11.sp,
                                color = VoltColors.TextSecondary
                            )
                            Text(
                                "Peak ${"%.1f".format(s.peakWatts)}W · Avg ${"%.1f".format(s.avgWatts)}W · Max ${"%.1f".format(s.maxTempC)}°C" +
                                    (s.estimatedCapacityMah?.let { " · Est ${"%.0f".format(it)}mAh" } ?: ""),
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
