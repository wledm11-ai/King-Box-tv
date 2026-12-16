package com.streambox.core.designsystem

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

object StreamTypography {
    val Display = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 88.sp,
        fontWeight = FontWeight.Bold, letterSpacing = 0.04.em
    )
    val Logo = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 40.sp,
        fontWeight = FontWeight.Medium, letterSpacing = (-0.02).sp
    )
    val RowTitle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 28.sp,
        fontWeight = FontWeight.SemiBold
    )
    val NavActive = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 28.sp,
        fontWeight = FontWeight.Medium
    )
    val NavInactive = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 28.sp,
        fontWeight = FontWeight.Normal
    )
    val ButtonLabel = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 28.sp,
        fontWeight = FontWeight.SemiBold
    )
    val CardTitle = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 22.sp,
        fontWeight = FontWeight.Medium
    )
    val Body = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 18.sp,
        fontWeight = FontWeight.Normal, lineHeight = 24.3.sp
    )
    val Meta = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 18.sp,
        fontWeight = FontWeight.Normal
    )
    val Caption = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 18.sp,
        fontWeight = FontWeight.Normal
    )
    val Badge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSize = 14.sp,
        fontWeight = FontWeight.Bold, letterSpacing = 0.04.em
    )
}
