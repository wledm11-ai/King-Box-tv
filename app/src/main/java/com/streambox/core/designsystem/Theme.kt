package com.streambox.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.streambox.ui.R

/** Michroma display font used for the logo and headings. */
val DisplayFontFamily = FontFamily(Font(R.font.michroma_regular))

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun StreamBoxTheme(content: @Composable () -> Unit) {
    val colorScheme = darkColorScheme(
        primary = StreamColors.NeonCyan,
        onPrimary = StreamColors.TextOnAccent,
        secondary = StreamColors.NeonViolet,
        onSecondary = Color.White,
        tertiary = StreamColors.NeonMagenta,
        background = StreamColors.BgBase,
        onBackground = StreamColors.TextPrimary,
        surface = StreamColors.SurfaceCard,
        onSurface = StreamColors.TextPrimary,
        surfaceVariant = StreamColors.SurfaceDark,
        onSurfaceVariant = StreamColors.TextSecondary,
        border = StreamColors.BorderSoft
    )
    MaterialTheme(colorScheme = colorScheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(StreamBrushes.Background)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StreamBrushes.BackgroundHaze)
            )
            content()
        }
    }
}
