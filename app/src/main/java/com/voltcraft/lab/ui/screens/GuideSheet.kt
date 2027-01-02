package com.voltcraft.lab.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltcraft.lab.ui.components.GlassCard
import com.voltcraft.lab.ui.theme.TabularMono
import com.voltcraft.lab.ui.theme.VoltColors
import com.voltcraft.lab.ui.theme.VoltIcons

/**
 * Plain-English in-app user guide and glossary opened from the top-bar "?" button
 * or the first-launch welcome card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("How VoltCraft Works", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = VoltColors.TextPrimary)
                    Text("Simple guide to every screen and number", fontSize = 12.sp, color = VoltColors.TextSecondary)
                }
                Icon(
                    VoltIcons.Close,
                    contentDescription = "Close guide",
                    tint = VoltColors.TextSecondary,
                    modifier = Modifier.size(22.dp).clickable(onClick = onDismiss)
                )
            }

            // What each tab does
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = VoltColors.LaserCyan.copy(alpha = 0.5f)) {
                Text("THE 4 TABS", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.LaserCyan))
                Spacer(Modifier.height(8.dp))
                GuideRow("Live", "See how fast your phone is charging or draining right now, temperature, and time left to 80% / 100%.", VoltColors.ElectricEmerald)
                GuideRow("Test", "Check if a USB-C cable or charger is healthy (60-second test), or find which phone feature drains the most battery.", VoltColors.LaserCyan)
                GuideRow("Health", "Track real battery capacity vs new, test how stopping at 80% slows aging, and check overnight standby drain.", VoltColors.PrecisionIndigo)
                GuideRow("History", "View saved charging sessions. Tap any session to drag across its speed & temperature chart.", VoltColors.ThermalAmber)
            }

            // Common words explained simply
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("SIMPLE WORD GUIDE", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.TextSecondary))
                Spacer(Modifier.height(8.dp))
                TermRow("Watts (W)", "Charging or drain speed. Bigger number = faster charging (or faster battery drain).")
                TermRow("mA (Flow)", "Power flowing into (+) or out of (-) your battery. Zero means resting.")
                TermRow("mV (Voltage)", "Electrical pressure. A normal phone battery sits around 3700–4400 mV (3.7–4.4 V).")
                TermRow("Time to 80% vs 100%", "Charging slows down above 80% to protect the battery, so the last 20% takes much longer.")
                TermRow("True Full", "When power slows below 60 mA at 100% — meaning the battery is actually full, not just the icon.")
                TermRow("Deep Sleep", "Time your phone truly rested with the screen off. Higher % is better (85%+ is great).")
                TermRow("Kept Awake (Wakelock)", "Time apps kept your phone busy while the screen was locked, wasting battery.")
                TermRow("Power Wobble / Jitter", "In cable tests, lower values mean a clean, tight cable. High values mean a loose or cheap cable.")
                TermRow("2-Cell Mode (2×)", "Only for 65W–150W super-fast phones (OnePlus/Oppo/Realme/Xiaomi) that report half their real speed.")
            }

            // Privacy & zero-drain note
            GlassCard(modifier = Modifier.fillMaxWidth(), accentBorder = VoltColors.ElectricEmerald.copy(alpha = 0.4f)) {
                Text("SAFE, PRIVATE & LOW BATTERY USE", style = TabularMono.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = VoltColors.ElectricEmerald))
                Spacer(Modifier.height(4.dp))
                Text(
                    "• 100% offline — VoltCraft does not even have Internet permission.\n" +
                        "• Zero background drain when unplugged and locked (only reads checkpoints when your screen turns off and back on).\n" +
                        "• Only runs its live charging recorder while plugged in, and stops the instant you unplug.",
                    fontSize = 12.sp,
                    color = VoltColors.TextSecondary,
                    lineHeight = 18.sp
                )
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun GuideRow(tabName: String, description: String, accent: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = tabName,
            style = TabularMono.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent),
            modifier = Modifier.padding(top = 1.dp)
        )
        Text(
            text = description,
            fontSize = 12.sp,
            color = VoltColors.TextPrimary,
            modifier = Modifier.weight(1f),
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun TermRow(term: String, explanation: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(term, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = VoltColors.TextPrimary)
        Text(explanation, fontSize = 11.sp, color = VoltColors.TextSecondary, lineHeight = 15.sp)
    }
}
