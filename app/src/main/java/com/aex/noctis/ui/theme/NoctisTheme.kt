package com.aex.noctis.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object NoctisColors {
    val BackgroundPure = Color(0xFF000000)
    val SurfaceElevated = Color(0xFF121214)
    val SurfacePill = Color(0xCC1F1F24)
    val AccentAmber = Color(0xFFE5A93B)
    val AccentShutterRed = Color(0xFFE53935)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFF9A9AA3)
    val DividerSubtle = Color(0xFF26262C)
}

private val NoctisDarkColorScheme = darkColorScheme(
    primary = NoctisColors.AccentAmber,
    onPrimary = NoctisColors.BackgroundPure,
    secondary = NoctisColors.TextPrimary,
    onSecondary = NoctisColors.BackgroundPure,
    background = NoctisColors.BackgroundPure,
    onBackground = NoctisColors.TextPrimary,
    surface = NoctisColors.SurfaceElevated,
    onSurface = NoctisColors.TextPrimary,
    surfaceVariant = NoctisColors.SurfacePill,
    onSurfaceVariant = NoctisColors.TextSecondary,
    outline = NoctisColors.DividerSubtle,
    error = NoctisColors.AccentShutterRed
)

val NoctisTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 0.6.sp,
        color = NoctisColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        letterSpacing = 0.4.sp,
        color = NoctisColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = NoctisColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.5.sp,
        color = NoctisColors.TextPrimary
    )
)

@Composable
fun NoctisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NoctisDarkColorScheme,
        typography = NoctisTypography,
        content = content
    )
}
