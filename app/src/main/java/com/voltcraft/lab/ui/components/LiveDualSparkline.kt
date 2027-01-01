package com.voltcraft.lab.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.voltcraft.lab.ui.theme.VoltColors
import kotlin.math.abs

/**
 * Zero-allocation 60-second rolling dual sparkline (Wattage + Temperature).
 * Reuses preallocated [Path] and [Stroke] instances across every draw pass.
 */
@Composable
fun LiveDualSparkline(
    wattsSamples: FloatArray,
    tempSamples: FloatArray,
    sampleCount: Int,
    version: Int,
    wattColor: Color,
    modifier: Modifier = Modifier
) {
    val wattPath = remember { Path() }
    val fillPath = remember { Path() }
    val tempPath = remember { Path() }
    val wattStroke = remember { Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val tempStroke = remember { Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(78.dp)
    ) {
        if (version < 0) return@Canvas
        val w = size.width
        val h = size.height
        val padY = 8f

        // Subtle horizontal datum lines
        drawLine(
            color = VoltColors.MetallicBorder.copy(alpha = 0.4f),
            start = Offset(0f, h * 0.5f),
            end = Offset(w, h * 0.5f),
            strokeWidth = 1f
        )
        drawLine(
            color = VoltColors.MetallicBorder.copy(alpha = 0.28f),
            start = Offset(0f, h - padY),
            end = Offset(w, h - padY),
            strokeWidth = 1f
        )

        if (sampleCount < 2) return@Canvas

        var maxAbsW = 2f
        var minT = tempSamples[0]
        var maxT = tempSamples[0]
        for (i in 0 until sampleCount) {
            val aw = abs(wattsSamples[i])
            if (aw > maxAbsW) maxAbsW = aw
            val t = tempSamples[i]
            if (t < minT) minT = t
            if (t > maxT) maxT = t
        }
        val tSpan = (maxT - minT).coerceAtLeast(3f)
        val stepX = w / (sampleCount - 1).coerceAtLeast(1)

        wattPath.reset()
        fillPath.reset()
        tempPath.reset()

        for (i in 0 until sampleCount) {
            val x = i * stepX
            val wNorm = (abs(wattsSamples[i]) / maxAbsW).coerceIn(0f, 1f)
            val wy = (h - padY) - wNorm * (h - padY * 2f)

            val tNorm = ((tempSamples[i] - minT) / tSpan).coerceIn(0f, 1f)
            val ty = (h - padY) - tNorm * (h - padY * 2f)

            if (i == 0) {
                wattPath.moveTo(x, wy)
                fillPath.moveTo(x, h - padY)
                fillPath.lineTo(x, wy)
                tempPath.moveTo(x, ty)
            } else {
                wattPath.lineTo(x, wy)
                fillPath.lineTo(x, wy)
                tempPath.lineTo(x, ty)
            }
        }
        fillPath.lineTo((sampleCount - 1) * stepX, h - padY)
        fillPath.close()

        drawPath(fillPath, color = wattColor.copy(alpha = 0.14f))
        drawPath(wattPath, color = wattColor, style = wattStroke)
        drawPath(tempPath, color = VoltColors.ThermalAmber.copy(alpha = 0.9f), style = tempStroke)

        // Live endpoint dots
        val lastIdx = sampleCount - 1
        val lastX = lastIdx * stepX
        val lastWy = (h - padY) - (abs(wattsSamples[lastIdx]) / maxAbsW).coerceIn(0f, 1f) * (h - padY * 2f)
        val lastTy = (h - padY) - ((tempSamples[lastIdx] - minT) / tSpan).coerceIn(0f, 1f) * (h - padY * 2f)
        drawCircle(wattColor, radius = 5f, center = Offset(lastX, lastWy))
        drawCircle(VoltColors.ThermalAmber, radius = 4f, center = Offset(lastX, lastTy))
    }
}
