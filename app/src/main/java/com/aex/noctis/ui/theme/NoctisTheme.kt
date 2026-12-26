package com.aex.noctis.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.domain.model.NoctisPalette

object NoctisColors {
    val BackgroundPure = Color(NoctisPalette.BACKGROUND_PURE)
    val SurfaceElevated = Color(NoctisPalette.SURFACE_ELEVATED)
    val SurfacePill = Color(NoctisPalette.SURFACE_PILL)
    val AccentAmber = Color(NoctisPalette.ACCENT_AMBER)
    val AccentShutterRed = Color(NoctisPalette.ACCENT_SHUTTER_RED)
    val TextPrimary = Color(NoctisPalette.TEXT_PRIMARY)
    val TextSecondary = Color(NoctisPalette.TEXT_SECONDARY)
    val DividerSubtle = Color(NoctisPalette.DIVIDER_SUBTLE)
}

object NoctisDimens {
    val SpaceXs = 6.dp
    val SpaceSm = 8.dp
    val SpaceMd = 16.dp
    val SpaceLg = 20.dp
    val SpaceXl = 24.dp
    val PillCorner = 20.dp
    val SheetCorner = 24.dp
    val ShutterOuterSize = 76.dp
    val ShutterInnerSize = 62.dp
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
