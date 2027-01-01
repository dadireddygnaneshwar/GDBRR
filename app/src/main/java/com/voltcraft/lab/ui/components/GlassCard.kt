package com.voltcraft.lab.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voltcraft.lab.ui.theme.VoltColors

/**
 * Crisp OLED slate card with a static top-lit metallic hairline border.
 * Uses zero per-frame RenderEffect blur so GPU draw cost stays near zero.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    padding: Dp = 14.dp,
    accentBorder: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val borderBrush = remember(accentBorder) {
        val top = accentBorder?.copy(alpha = 0.65f) ?: VoltColors.MetallicTopLit
        val bottom = accentBorder?.copy(alpha = 0.16f) ?: VoltColors.MetallicBorder.copy(alpha = 0.55f)
        Brush.verticalGradient(listOf(top, VoltColors.MetallicBorder, bottom))
    }
    val fillBrush = remember {
        Brush.verticalGradient(
            listOf(
                VoltColors.SlateElevated.copy(alpha = 0.92f),
                VoltColors.SlateSurface.copy(alpha = 0.96f)
            )
        )
    }

    val clickableMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        modifier = modifier
            .clip(shape)
            .background(fillBrush, shape)
            .border(1.dp, borderBrush, shape)
            .then(clickableMod)
    ) {
        Column(
            modifier = Modifier.padding(padding),
            content = content
        )
    }
}
