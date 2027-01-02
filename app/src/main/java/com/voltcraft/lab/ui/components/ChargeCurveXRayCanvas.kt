package com.voltcraft.lab.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltcraft.lab.core.ChargeSessionPoint
import com.voltcraft.lab.core.DiagnosticMarker
import com.voltcraft.lab.core.DiagnosticMarkerType
import com.voltcraft.lab.ui.theme.TabularMono
import com.voltcraft.lab.ui.theme.VoltColors

/**
 * Interactive dual-axis Charge Curve X-Ray graph overlaying Wattage (W) and Temperature (°C)
 * with smooth touch-drag crosshair and auto-pinned diagnostic markers.
 * Uses preallocated Paths/Strokes inside onDraw for zero per-frame allocations.
 */
@Composable
fun ChargeCurveXRayCanvas(
    points: List<ChargeSessionPoint>,
    markers: List<DiagnosticMarker>,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) {
        GlassCard(modifier = modifier.fillMaxWidth()) {
            Text(
                text = "Not enough samples recorded to plot charge curve.",
                style = TabularMono.copy(fontSize = 12.sp, color = VoltColors.TextSecondary)
            )
        }
        return
    }

    var selectedIdx by remember(points) { mutableIntStateOf(points.lastIndex) }

    val stats = remember(points) {
        val t0 = points.first().elapsedSec
        val tMax = (points.last().elapsedSec - t0).coerceAtLeast(1L)
        val maxW = points.maxOf { it.powerWatts.coerceAtLeast(0.0) }.coerceAtLeast(5.0) * 1.1
        val minT = (points.minOf { it.tempC } - 1.5).coerceAtLeast(0.0)
        val maxT = (points.maxOf { it.tempC } + 1.5).coerceAtLeast(minT + 4.0)
        CurveStats(t0, tMax, maxW, minT, maxT)
    }

    val wattPath = remember { Path() }
    val fillPath = remember { Path() }
    val tempPath = remember { Path() }
    val wattStroke = remember { Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val tempStroke = remember { Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }
    val fillBrush = remember {
        Brush.verticalGradient(
            listOf(VoltColors.LaserCyan.copy(alpha = 0.30f), Color.Transparent)
        )
    }

    val sel = points[selectedIdx.coerceIn(points.indices)]

    Column(modifier = modifier.fillMaxWidth()) {
        // Crosshair live readout bar (zero Paint alloc inside Canvas)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VoltColors.SlateElevated, RoundedCornerShape(12.dp))
                .border(1.dp, VoltColors.MetallicBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReadoutCell("TIME", "${sel.elapsedSec / 60}m ${sel.elapsedSec % 60}s", VoltColors.TextPrimary)
            ReadoutCell("LEVEL", "${"%.0f".format(sel.levelPercent)}%", VoltColors.ElectricEmerald)
            ReadoutCell("SPEED", "${"%.1f".format(sel.powerWatts)}W", VoltColors.LaserCyan)
            ReadoutCell("FLOW", "${"%.0f".format(sel.currentMa)}mA", VoltColors.TextSecondary)
            ReadoutCell("VOLT", "${sel.voltageMv}mV", VoltColors.TextSecondary)
            ReadoutCell("TEMP", "${"%.1f".format(sel.tempC)}°C", VoltColors.ThermalAmber)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .background(VoltColors.SlateSurface, RoundedCornerShape(16.dp))
                .border(1.dp, VoltColors.MetallicBorder, RoundedCornerShape(16.dp))
                .padding(10.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            selectedIdx = nearestIndex(points, stats, frac)
                        }
                    }
                    .pointerInput(points) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            selectedIdx = nearestIndex(points, stats, frac)
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                val padTop = 18f
                val padBottom = 14f
                val usableH = (h - padTop - padBottom).coerceAtLeast(10f)

                // Horizontal grid lines
                for (g in 0..3) {
                    val gy = padTop + (usableH * g) / 3f
                    drawLine(
                        color = VoltColors.MetallicBorder.copy(alpha = 0.45f),
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = 1f
                    )
                }

                wattPath.reset()
                fillPath.reset()
                tempPath.reset()

                for (i in points.indices) {
                    val p = points[i]
                    val x = ((p.elapsedSec - stats.t0).toFloat() / stats.tSpan.toFloat()) * w
                    val wy = padTop + (1f - (p.powerWatts.coerceAtLeast(0.0) / stats.maxW).toFloat().coerceIn(0f, 1f)) * usableH
                    val ty = padTop + (1f - ((p.tempC - stats.minT) / (stats.maxT - stats.minT)).toFloat().coerceIn(0f, 1f)) * usableH
                    if (i == 0) {
                        wattPath.moveTo(x, wy)
                        fillPath.moveTo(x, padTop + usableH)
                        fillPath.lineTo(x, wy)
                        tempPath.moveTo(x, ty)
                    } else {
                        wattPath.lineTo(x, wy)
                        fillPath.lineTo(x, wy)
                        tempPath.lineTo(x, ty)
                    }
                }
                val lastX = ((points.last().elapsedSec - stats.t0).toFloat() / stats.tSpan.toFloat()) * w
                fillPath.lineTo(lastX, padTop + usableH)
                fillPath.close()

                drawPath(fillPath, brush = fillBrush)
                drawPath(wattPath, color = VoltColors.LaserCyan, style = wattStroke)
                drawPath(tempPath, color = VoltColors.ThermalAmber, style = tempStroke)

                // Auto-pinned diagnostic marker dots
                for (m in markers) {
                    val mx = ((m.elapsedSec - stats.t0).toFloat() / stats.tSpan.toFloat()).coerceIn(0f, 1f) * w
                    val my = padTop + (1f - (m.powerWatts.coerceAtLeast(0.0) / stats.maxW).toFloat().coerceIn(0f, 1f)) * usableH
                    val mc = markerColor(m.type)
                    drawCircle(color = VoltColors.OledBlack, radius = 9f, center = Offset(mx, my))
                    drawCircle(color = mc, radius = 6f, center = Offset(mx, my))
                }

                // Active crosshair line & dots
                val selX = ((sel.elapsedSec - stats.t0).toFloat() / stats.tSpan.toFloat()).coerceIn(0f, 1f) * w
                val selWy = padTop + (1f - (sel.powerWatts.coerceAtLeast(0.0) / stats.maxW).toFloat().coerceIn(0f, 1f)) * usableH
                val selTy = padTop + (1f - ((sel.tempC - stats.minT) / (stats.maxT - stats.minT)).toFloat().coerceIn(0f, 1f)) * usableH
                drawLine(
                    color = VoltColors.TextPrimary.copy(alpha = 0.45f),
                    start = Offset(selX, padTop),
                    end = Offset(selX, padTop + usableH),
                    strokeWidth = 2f,
                    pathEffect = dashEffect
                )
                drawCircle(VoltColors.LaserCyan, radius = 7f, center = Offset(selX, selWy))
                drawCircle(VoltColors.ThermalAmber, radius = 6f, center = Offset(selX, selTy))
            }
        }

        // Axis legend row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SPEED (0–${"%.0f".format(stats.maxW)} W)",
                style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.LaserCyan)
            )
            Text(
                text = "SLIDE TO INSPECT",
                style = TabularMono.copy(fontSize = 9.sp, color = VoltColors.TextTertiary)
            )
            Text(
                text = "TEMP (${"%.0f".format(stats.minT)}–${"%.0f".format(stats.maxT)}°C)",
                style = TabularMono.copy(fontSize = 10.sp, color = VoltColors.ThermalAmber)
            )
        }
    }
}

@Composable
private fun ReadoutCell(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = TabularMono.copy(fontSize = 8.sp, color = VoltColors.TextTertiary))
        Text(value, style = TabularMono.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color))
    }
}

private data class CurveStats(
    val t0: Long,
    val tSpan: Long,
    val maxW: Double,
    val minT: Double,
    val maxT: Double
)

private fun nearestIndex(points: List<ChargeSessionPoint>, stats: CurveStats, frac: Float): Int {
    val targetT = stats.t0 + (stats.tSpan * frac).toLong()
    var bestIdx = 0
    var bestDist = Long.MAX_VALUE
    for (i in points.indices) {
        val d = kotlin.math.abs(points[i].elapsedSec - targetT)
        if (d < bestDist) {
            bestDist = d
            bestIdx = i
        }
    }
    return bestIdx
}

fun markerColor(type: DiagnosticMarkerType): Color = when (type) {
    DiagnosticMarkerType.PEAK_POWER -> VoltColors.ElectricEmerald
    DiagnosticMarkerType.THERMAL_THROTTLE_CLIFF -> VoltColors.AlertCrimson
    DiagnosticMarkerType.CC_CV_KNEE -> VoltColors.PrecisionIndigo
    DiagnosticMarkerType.TRUE_SATURATION -> VoltColors.LaserCyan
}
