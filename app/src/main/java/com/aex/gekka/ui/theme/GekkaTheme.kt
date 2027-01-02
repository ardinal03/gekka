package com.aex.gekka.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.GekkaPalette

@Immutable
object GekkaColors {
    val BackgroundPure = Color(GekkaPalette.BACKGROUND_PURE)
    val SurfaceElevated = Color(GekkaPalette.SURFACE_ELEVATED)
    val SurfacePill = Color(GekkaPalette.SURFACE_PILL)
    val AccentAmber = Color(GekkaPalette.ACCENT_AMBER)
    val AccentShutterRed = Color(GekkaPalette.ACCENT_SHUTTER_RED)
    val TextPrimary = Color(GekkaPalette.TEXT_PRIMARY)
    val TextSecondary = Color(GekkaPalette.TEXT_SECONDARY)
    val DividerSubtle = Color(GekkaPalette.DIVIDER_SUBTLE)
}

@Immutable
object GekkaDimens {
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

private val GekkaDarkColorScheme = darkColorScheme(
    primary = GekkaColors.AccentAmber,
    onPrimary = GekkaColors.BackgroundPure,
    secondary = GekkaColors.TextPrimary,
    onSecondary = GekkaColors.BackgroundPure,
    background = GekkaColors.BackgroundPure,
    onBackground = GekkaColors.TextPrimary,
    surface = GekkaColors.SurfaceElevated,
    onSurface = GekkaColors.TextPrimary,
    surfaceVariant = GekkaColors.SurfacePill,
    onSurfaceVariant = GekkaColors.TextSecondary,
    outline = GekkaColors.DividerSubtle,
    error = GekkaColors.AccentShutterRed
)

val GekkaUiFontFamily: FontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold)
)

val GekkaHudFontFamily: FontFamily = FontFamily(
    Font(R.font.jetbrains_mono_medium, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_semibold, FontWeight.Bold)
)

val GekkaTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = GekkaHudFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 56.sp,
        lineHeight = 64.sp,
        fontFeatureSettings = "tnum"
    ),
    displayMedium = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 40.sp,
        lineHeight = 48.sp
    ),
    displaySmall = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 0.2.sp
    ),
    titleMedium = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodySmall = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = GekkaUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.3.sp
    ),
    labelSmall = TextStyle(
        fontFamily = GekkaHudFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun GekkaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GekkaDarkColorScheme,
        typography = GekkaTypography,
        content = content
    )
}
