package com.voltcraft.lab.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object VoltColors {
    val OledBlack = Color(0xFF05070A)
    val SlateSurface = Color(0xFF0E131B)
    val SlateElevated = Color(0xFF131A24)
    val SlatePressed = Color(0xFF192230)
    val MetallicBorder = Color(0xFF1F2A3A)
    val MetallicTopLit = Color(0xFF33465F)

    val ElectricEmerald = Color(0xFF00E676)
    val LaserCyan = Color(0xFF00E5FF)
    val PrecisionIndigo = Color(0xFF536DFE)
    val ThermalAmber = Color(0xFFFFB300)
    val AlertCrimson = Color(0xFFFF3D57)

    val TextPrimary = Color(0xFFE8EEF6)
    val TextSecondary = Color(0xFF8B9BB2)
    val TextTertiary = Color(0xFF5A6A82)
}

private val VoltColorScheme = darkColorScheme(
    primary = VoltColors.LaserCyan,
    onPrimary = VoltColors.OledBlack,
    secondary = VoltColors.ElectricEmerald,
    onSecondary = VoltColors.OledBlack,
    tertiary = VoltColors.PrecisionIndigo,
    background = VoltColors.OledBlack,
    onBackground = VoltColors.TextPrimary,
    surface = VoltColors.SlateSurface,
    onSurface = VoltColors.TextPrimary,
    surfaceVariant = VoltColors.SlateElevated,
    onSurfaceVariant = VoltColors.TextSecondary,
    outline = VoltColors.MetallicBorder,
    error = VoltColors.AlertCrimson
)

val TabularMono = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum"
)

private val VoltTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        letterSpacing = (-1).sp,
        fontFeatureSettings = "tnum",
        color = VoltColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        letterSpacing = (-0.2).sp,
        color = VoltColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = VoltColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        color = VoltColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum",
        color = VoltColors.TextSecondary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp,
        fontFeatureSettings = "tnum",
        color = VoltColors.TextTertiary
    )
)

@Composable
fun VoltCraftTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VoltColorScheme,
        typography = VoltTypography,
        content = content
    )
}

fun accentForTelemetry(watts: Double, tempC: Double, isCharging: Boolean): Color = when {
    tempC >= 41.0 -> VoltColors.AlertCrimson
    tempC >= 38.0 -> VoltColors.ThermalAmber
    isCharging && watts >= 18.0 -> VoltColors.ElectricEmerald
    isCharging -> VoltColors.LaserCyan
    watts <= -6.0 -> VoltColors.AlertCrimson
    watts <= -3.5 -> VoltColors.ThermalAmber
    else -> VoltColors.PrecisionIndigo
}

fun gradeColor(gradeLabel: String): Color = when (gradeLabel) {
    "S" -> VoltColors.ElectricEmerald
    "A" -> VoltColors.LaserCyan
    "B" -> VoltColors.PrecisionIndigo
    "C" -> VoltColors.ThermalAmber
    else -> VoltColors.AlertCrimson
}
