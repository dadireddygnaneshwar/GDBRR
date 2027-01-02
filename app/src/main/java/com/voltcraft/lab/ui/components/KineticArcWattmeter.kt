package com.voltcraft.lab.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltcraft.lab.ui.theme.TabularMono
import com.voltcraft.lab.ui.theme.VoltColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val START_ANGLE = 135f
private const val SWEEP_TOTAL = 270f
private const val TICK_COUNT = 54

/**
 * Zero-allocation kinetic radial hardware wattmeter.
 * Precomputes tick unit vectors once and reuses Stroke / Offset instances across frames.
 */
@Composable
fun KineticArcWattmeter(
    powerWatts: Double,
    currentMa: Double,
    voltageMv: Int,
    tempC: Double,
    levelPercent: Float,
    maxScaleWatts: Float,
    accentColor: Color,
    isCharging: Boolean,
    statusLabel: String,
    thermalHeadroom: Float,
    modifier: Modifier = Modifier
) {
    val absWatts = abs(powerWatts).toFloat()
    val targetSweep = (absWatts / maxScaleWatts.coerceAtLeast(10f)).coerceIn(0f, 1f) * SWEEP_TOTAL
    val animatedSweep by animateFloatAsState(
        targetValue = targetSweep,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.85f),
        label = "watt_sweep"
    )
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 450),
        label = "watt_accent"
    )

    // Precompute trig vectors once (zero allocations in onDraw)
    val cosTable = remember {
        FloatArray(TICK_COUNT + 1) { i ->
            val deg = START_ANGLE + (SWEEP_TOTAL * i) / TICK_COUNT
            cos(deg * PI / 180.0).toFloat()
        }
    }
    val sinTable = remember {
        FloatArray(TICK_COUNT + 1) { i ->
            val deg = START_ANGLE + (SWEEP_TOTAL * i) / TICK_COUNT
            sin(deg * PI / 180.0).toFloat()
        }
    }
    val trackStroke = remember { Stroke(width = 14f, cap = StrokeCap.Round) }
    val glowStroke = remember { Stroke(width = 30f, cap = StrokeCap.Round) }
    val activeStroke = remember { Stroke(width = 14f, cap = StrokeCap.Round) }
    val innerRingStroke = remember { Stroke(width = 3.5f, cap = StrokeCap.Round) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.12f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val minDim = size.minDimension
            val radius = minDim * 0.43f
            val cx = size.width * 0.5f
            val cy = size.height * 0.53f
            val arcTopLeft = Offset(cx - radius, cy - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            // Outer ambient glow halo (cheap alpha stroke, zero blur filter)
            if (animatedSweep > 1f) {
                drawArc(
                    color = animatedAccent.copy(alpha = 0.14f),
                    startAngle = START_ANGLE,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = glowStroke
                )
            }

            // Track background arc
            drawArc(
                color = VoltColors.MetallicBorder.copy(alpha = 0.65f),
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_TOTAL,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = trackStroke
            )

            // Active wattage arc
            if (animatedSweep > 0.5f) {
                drawArc(
                    color = animatedAccent,
                    startAngle = START_ANGLE,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = activeStroke
                )
            }

            // Inner SoC battery ring
            val socRadius = radius * 0.80f
            val socTopLeft = Offset(cx - socRadius, cy - socRadius)
            val socSize = Size(socRadius * 2f, socRadius * 2f)
            drawArc(
                color = VoltColors.SlateElevated,
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_TOTAL,
                useCenter = false,
                topLeft = socTopLeft,
                size = socSize,
                style = innerRingStroke
            )
            val socSweep = (levelPercent.coerceIn(0f, 100f) / 100f) * SWEEP_TOTAL
            if (socSweep > 0.5f) {
                drawArc(
                    color = VoltColors.TextSecondary.copy(alpha = 0.55f),
                    startAngle = START_ANGLE,
                    sweepAngle = socSweep,
                    useCenter = false,
                    topLeft = socTopLeft,
                    size = socSize,
                    style = innerRingStroke
                )
            }

            // Segmented instrument ticks
            val activeTickLimit = ((animatedSweep / SWEEP_TOTAL) * TICK_COUNT).toInt()
            val outerTickR = radius * 1.12f
            for (i in 0..TICK_COUNT) {
                val isMajor = i % 9 == 0
                val innerTickR = if (isMajor) radius * 1.03f else radius * 1.065f
                val dx = cosTable[i]
                val dy = sinTable[i]
                val tickColor = if (i <= activeTickLimit && animatedSweep > 1f) {
                    animatedAccent.copy(alpha = if (isMajor) 0.95f else 0.55f)
                } else {
                    VoltColors.MetallicTopLit.copy(alpha = if (isMajor) 0.6f else 0.25f)
                }
                drawLine(
                    color = tickColor,
                    start = Offset(cx + dx * innerTickR, cy + dy * innerTickR),
                    end = Offset(cx + dx * outerTickR, cy + dy * outerTickR),
                    strokeWidth = if (isMajor) 3f else 1.5f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Center instrument readout (composed text, zero Paint allocations)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Text(
                text = statusLabel.uppercase(),
                style = TabularMono.copy(
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = animatedAccent
                )
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                val sign = if (isCharging) "+" else if (powerWatts < -0.05) "-" else ""
                Text(
                    text = "$sign${"%.1f".format(abs(powerWatts))}",
                    style = TabularMono.copy(
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.5).sp,
                        color = VoltColors.TextPrimary
                    )
                )
                Text(
                    text = " W",
                    style = TabularMono.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VoltColors.TextSecondary
                    ),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Spacer(Modifier.height(6.dp))

            // Sub-strip: mA / mV / °C with friendly captions
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                MiniMetric(
                    value = "${if (currentMa >= 0) "+" else ""}${"%.0f".format(currentMa)}",
                    unit = "mA",
                    caption = "FLOW",
                    color = animatedAccent
                )
                MiniMetric(
                    value = "$voltageMv",
                    unit = "mV",
                    caption = "VOLT",
                    color = VoltColors.TextPrimary
                )
                MiniMetric(
                    value = "%.1f".format(tempC),
                    unit = "°C",
                    caption = "TEMP",
                    color = when {
                        tempC >= 40.0 -> VoltColors.AlertCrimson
                        tempC >= 37.5 -> VoltColors.ThermalAmber
                        else -> VoltColors.ElectricEmerald
                    }
                )
            }

            Spacer(Modifier.height(8.dp))

            val headroomSuffix = if (thermalHeadroom.isFinite() && thermalHeadroom > 0f) {
                " · Heat ${"%.0f".format((thermalHeadroom * 100f).coerceIn(0f, 150f))}%"
            } else {
                ""
            }
            Text(
                text = "Battery ${"%.0f".format(levelPercent)}%$headroomSuffix",
                style = TabularMono.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = VoltColors.TextSecondary
                )
            )
        }
    }
}

@Composable
private fun MiniMetric(value: String, unit: String, caption: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = TabularMono.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = color
                )
            )
            Text(
                text = unit,
                style = TabularMono.copy(
                    fontSize = 9.sp,
                    color = VoltColors.TextTertiary
                ),
                modifier = Modifier.padding(start = 2.dp, bottom = 1.dp)
            )
        }
        Text(
            text = caption,
            style = TabularMono.copy(
                fontSize = 8.sp,
                letterSpacing = 0.6.sp,
                color = VoltColors.TextTertiary
            )
        )
    }
}

/**
 * Zero-allocation circular capacity health ring used on the Health screen.
 */
@Composable
fun HealthRingGauge(
    healthPercent: Double,
    estimatedMah: Double?,
    designCapacityMah: Int,
    modifier: Modifier = Modifier
) {
    val pct = (healthPercent / 100.0).toFloat().coerceIn(0f, 1f)
    val animatedPct by animateFloatAsState(
        targetValue = pct,
        animationSpec = tween(700),
        label = "health_ring"
    )
    val accent = when {
        healthPercent <= 0.0 -> VoltColors.PrecisionIndigo
        healthPercent >= 90.0 -> VoltColors.ElectricEmerald
        healthPercent >= 80.0 -> VoltColors.LaserCyan
        healthPercent >= 70.0 -> VoltColors.ThermalAmber
        else -> VoltColors.AlertCrimson
    }
    val trackStroke = remember { Stroke(width = 18f, cap = StrokeCap.Round) }
    val fillStroke = remember { Stroke(width = 18f, cap = StrokeCap.Round) }
    val sweepBrush = remember(accent) {
        Brush.sweepGradient(listOf(accent.copy(alpha = 0.7f), accent, VoltColors.LaserCyan))
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val d = size.minDimension
            val tl = Offset((size.width - d) / 2f, (size.height - d) / 2f)
            val sz = Size(d, d)
            drawArc(
                color = VoltColors.MetallicBorder,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = tl,
                size = sz,
                style = trackStroke
            )
            if (animatedPct > 0.005f) {
                drawArc(
                    brush = sweepBrush,
                    startAngle = 140f,
                    sweepAngle = animatedPct * 260f,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = fillStroke
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (estimatedMah != null) "${"%.1f".format(healthPercent)}%" else "--%",
                style = TabularMono.copy(
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = VoltColors.TextPrimary
                )
            )
            Text(
                text = if (estimatedMah != null) {
                    "${"%.0f".format(estimatedMah)} of $designCapacityMah mAh"
                } else {
                    "Needs 1 charge · New: $designCapacityMah mAh"
                },
                style = TabularMono.copy(
                    fontSize = 10.sp,
                    color = VoltColors.TextSecondary
                )
            )
        }
    }
}
