package com.streambox.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * D-pad focus treatment from the original NeonFocusBorder: scale up,
 * neon gradient ring (cyan -> violet -> magenta) and a soft glow shadow.
 */
fun Modifier.tvFocus(
    scale: Float = 1.05f,
    corner: Dp = 16.dp,
    onFocus: (Boolean) -> Unit = {}
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val animatedScale by animateFloatAsState(
        targetValue = if (focused) scale else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "focusScale"
    )
    val shape = RoundedCornerShape(corner)
    this
        .scale(animatedScale)
        .onFocusChanged { state ->
            focused = state.isFocused
            onFocus(state.isFocused)
        }
        .shadow(
            elevation = if (focused) 22.dp else 8.dp,
            shape = shape,
            ambientColor = StreamColors.NeonCyan.copy(alpha = if (focused) 0.42f else 0f),
            spotColor = StreamColors.NeonMagenta.copy(alpha = if (focused) 0.32f else 0f)
        )
        .border(
            width = if (focused) StreamDimens.FocusRing else 1.dp,
            brush = if (focused) {
                StreamBrushes.FocusRing
            } else {
                Brush.linearGradient(
                    listOf(StreamColors.BorderSoft, StreamColors.BorderSoft)
                )
            },
            shape = shape
        )
        .clip(shape)
}
