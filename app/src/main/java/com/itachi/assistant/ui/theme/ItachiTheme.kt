package com.itachi.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ItachiColors {
    val Obsidian = Color(0xFF060608)
    val VoidSurface = Color(0xFF0E0E13)
    val CardSurface = Color(0xFF15151D)
    val CardBorder = Color(0xFF28181D)
    val Crimson = Color(0xFFDC143C)
    val BloodRed = Color(0xFF8B0000)
    val Ember = Color(0xFFFF2A42)
    val TextPrimary = Color(0xFFF4F4F6)
    val TextMuted = Color(0xFF8F92A0)
    val ActiveEmerald = Color(0xFF10B981)
    val WarningAmber = Color(0xFFF59E0B)
    val PausedSlate = Color(0xFF6B7280)
    val InfoBlue = Color(0xFF38BDF8)
}

private val ItachiDarkColorScheme = darkColorScheme(
    primary = ItachiColors.Crimson,
    onPrimary = ItachiColors.TextPrimary,
    primaryContainer = ItachiColors.BloodRed,
    onPrimaryContainer = ItachiColors.TextPrimary,
    secondary = ItachiColors.Ember,
    onSecondary = ItachiColors.Obsidian,
    background = ItachiColors.Obsidian,
    onBackground = ItachiColors.TextPrimary,
    surface = ItachiColors.VoidSurface,
    onSurface = ItachiColors.TextPrimary,
    surfaceVariant = ItachiColors.CardSurface,
    onSurfaceVariant = ItachiColors.TextMuted,
    outline = ItachiColors.CardBorder,
    error = ItachiColors.WarningAmber,
    onError = ItachiColors.Obsidian
)

private val ItachiTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        letterSpacing = 3.sp,
        color = ItachiColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 1.sp,
        color = ItachiColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 0.4.sp,
        color = ItachiColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = ItachiColors.TextPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        color = ItachiColors.TextMuted
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 1.1.sp,
        color = ItachiColors.TextPrimary
    )
)

@Composable
fun ItachiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ItachiDarkColorScheme,
        typography = ItachiTypography,
        content = content
    )
}
