package com.aex.noctis.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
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

    val SwatchNatural = listOf(Color(0xFF2B2E34), Color(0xFF56606B))
    val SwatchPortrait = listOf(Color(0xFF4F342A), Color(0xFFC48B6B))
    val SwatchFilm = listOf(Color(0xFF543C26), Color(0xFFD6A461))
    val SwatchNight = listOf(Color(0xFF0E1B33), Color(0xFF3E4A7D), AccentAmber)
    val SwatchTravelFood = listOf(Color(0xFF6B3E26), Color(0xFFDF8D41))
    val SwatchVideo = listOf(Color(0xFF0E3A47), Color(0xFF1F6B75), Color(0xFFD98A3C))
    val SwatchBw = listOf(Color(0xFF0F0F10), Color(0xFF7A7A80), Color(0xFFE5E5EA))
    val SwatchCustom = listOf(Color(0xFF2A2317), AccentAmber)
}

object NoctisDimens {
    val SpaceXs = 6.dp
    val SpaceSm = 8.dp
    val SpaceMd = 16.dp
    val SpaceLg = 20.dp
    val SpaceXl = 24.dp
    val MinTouchTarget = 48.dp
    val PillCorner = 20.dp
    val SheetCorner = 24.dp
    val ShutterOuterSize = 78.dp
    val ShutterInnerSize = 64.dp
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

val NoctisUiFontFamily: FontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold)
)

val NoctisHudFontFamily: FontFamily = FontFamily(
    Font(R.font.jetbrains_mono_medium, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_semibold, FontWeight.Bold)
)

val NoctisTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = NoctisHudFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 56.sp,
        lineHeight = 64.sp,
        fontFeatureSettings = "tnum",
        color = NoctisColors.TextPrimary
    ),
    displayMedium = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 40.sp,
        lineHeight = 48.sp,
        color = NoctisColors.TextPrimary
    ),
    displaySmall = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        color = NoctisColors.TextPrimary
    ),
    headlineLarge = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        color = NoctisColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        color = NoctisColors.TextPrimary
    ),
    headlineSmall = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        color = NoctisColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 0.2.sp,
        color = NoctisColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        letterSpacing = 0.15.sp,
        color = NoctisColors.TextPrimary
    ),
    titleSmall = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp,
        letterSpacing = 0.1.sp,
        color = NoctisColors.TextPrimary
    ),
    bodyLarge = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = NoctisColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = NoctisColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        color = NoctisColors.TextSecondary
    ),
    labelLarge = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        letterSpacing = 0.2.sp,
        color = NoctisColors.TextPrimary
    ),
    labelMedium = TextStyle(
        fontFamily = NoctisUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.3.sp,
        color = NoctisColors.TextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = NoctisHudFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
        color = NoctisColors.TextSecondary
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
