package com.streambox.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object StreamBrushes {
    val Background: Brush = Brush.linearGradient(
        colors = listOf(StreamColors.BgDeep, StreamColors.BgMid)
    )
    val BackgroundHaze: Brush = Brush.radialGradient(
        colors = listOf(StreamColors.BgHaze.copy(alpha = 0.52f), Color.Transparent),
        center = Offset(0f, Float.POSITIVE_INFINITY),
        radius = 1100f
    )
    val PrimaryButton: Brush = Brush.horizontalGradient(
        colors = listOf(StreamColors.CyanBright, StreamColors.ButtonBlueEnd)
    )
    val Progress: Brush = Brush.horizontalGradient(
        colors = listOf(StreamColors.NeonCyan, StreamColors.NeonMagenta)
    )
    val FocusRing: Brush = Brush.linearGradient(
        colors = listOf(
            StreamColors.NeonCyan, StreamColors.NeonViolet, StreamColors.NeonMagenta
        )
    )
    val CardScrim: Brush = Brush.verticalGradient(
        colors = listOf(Color.Transparent, Color(0xD90A0819))
    )
    val HeroFadeHorizontal: Brush = Brush.horizontalGradient(
        colors = listOf(StreamColors.BgBase, Color.Transparent)
    )
    val HeroFadeVertical: Brush = Brush.verticalGradient(
        colors = listOf(Color.Transparent, StreamColors.BgBase)
    )
}
