package com.luminastudio.matter.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object LuminaColors {
    val ObsidianCanvas = Color(0xFF0B0D12)
    val StudioSurface = Color(0xFF141821)
    val ElevatedSurface = Color(0xFF1C222E)
    val HairlineBorder = Color(0x14FFFFFF)
    val HairlineStrong = Color(0x24FFFFFF)
    val StudioAmber = Color(0xFFF5A623)
    val InkPrimary = Color(0xFFF4F6FA)
    val InkSecondary = Color(0xFF94A0B8)
    val InkMuted = Color(0xFF636E83)
    val StatusReachable = Color(0xFF34D399)
    val StatusOffline = Color(0xFFF87171)
}

private val LuminaDarkColorScheme = darkColorScheme(
    primary = LuminaColors.StudioAmber,
    onPrimary = LuminaColors.ObsidianCanvas,
    secondary = Color(0xFF60A5FA),
    onSecondary = LuminaColors.ObsidianCanvas,
    background = LuminaColors.ObsidianCanvas,
    onBackground = LuminaColors.InkPrimary,
    surface = LuminaColors.StudioSurface,
    onSurface = LuminaColors.InkPrimary,
    surfaceVariant = LuminaColors.ElevatedSurface,
    onSurfaceVariant = LuminaColors.InkSecondary,
    outline = LuminaColors.HairlineBorder,
    error = LuminaColors.StatusOffline
)

val LuminaTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp,
        color = LuminaColors.InkPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        color = LuminaColors.InkPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = LuminaColors.InkSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = LuminaColors.InkSecondary
    )
)

val MonoTabularReadout = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
    color = LuminaColors.InkPrimary
)

@Composable
fun LuminaStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LuminaDarkColorScheme,
        typography = LuminaTypography,
        content = content
    )
}
