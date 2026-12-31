package com.aex.gekka.ui.camera.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.domain.model.GekkaConstants.OpticalFx
import com.aex.gekka.ui.theme.GekkaHudFontFamily

/**
 * Lightweight WYSIWYG live viewfinder overlay previewing the retro 90s/2000s amber-orange
 * date stamp (`'YY MM DD`) aligned to the upright bottom-right corner for both portrait and
 * landscape orientations (`0`, `90`, `180`, `270` degrees).
 * Swaps measured layout width/height on `90°`/`270°` so rotated landscape text never clips.
 */
@Composable
fun DateStampOverlayPreview(
    dateStampText: String,
    deviceRotationDegrees: Int,
    modifier: Modifier = Modifier,
    bottomInsetDp: Dp = 0.dp
) {
    val normalized = ((deviceRotationDegrees % 360) + 360) % 360
    val isLandscape = normalized == 90 || normalized == 270
    val alignment = when (normalized) {
        90 -> Alignment.TopEnd
        180 -> Alignment.TopStart
        270 -> Alignment.BottomStart
        else -> Alignment.BottomEnd
    }
    val rotationZ = when (normalized) {
        90 -> -90f
        180 -> 180f
        270 -> 90f
        else -> 0f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = 14.dp + bottomInsetDp
            ),
        contentAlignment = alignment
    ) {
        val rotationModifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (isLandscape) {
                    layout(placeable.height, placeable.width) {
                        placeable.place(
                            x = (placeable.height - placeable.width) / 2,
                            y = (placeable.width - placeable.height) / 2
                        )
                    }
                } else {
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                }
            }
            .graphicsLayer {
                this.rotationZ = rotationZ
            }

        Box(modifier = rotationModifier) {
            Text(
                text = dateStampText,
                style = TextStyle(
                    fontFamily = GekkaHudFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    letterSpacing = 1.4.sp,
                    fontFeatureSettings = "tnum",
                    color = Color(OpticalFx.DATE_STAMP_COLOR_ARGB),
                    shadow = Shadow(
                        color = Color(OpticalFx.DATE_STAMP_GLOW_ARGB),
                        offset = Offset.Zero,
                        blurRadius = 14f
                    )
                )
            )
            Text(
                text = dateStampText,
                style = TextStyle(
                    fontFamily = GekkaHudFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    letterSpacing = 1.4.sp,
                    fontFeatureSettings = "tnum",
                    color = Color(OpticalFx.DATE_STAMP_CORE_ARGB).copy(alpha = 0.84f)
                )
            )
        }
    }
}
