package com.aex.noctis.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Sleek Leica/Halide-inspired Warm-Amber slider built on Material 3's modern [SliderState] API.
 * Replaces the thick default Material 3 bar with a precision 3dp track, optional center zero-tick
 * for bipolar ranges, and a clean circular Amber thumb.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoctisSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier
) {
    val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val state = remember(valueRange) {
        SliderState(clamped, 0, valueRange)
    }
    LaunchedEffect(clamped, state, isDragged) {
        // Never fight the user's finger mid-drag; sync external resets only when idle
        if (!isDragged && abs(state.value - clamped) > 1e-4f) {
            state.value = clamped
        }
    }

    val isBipolar = valueRange.start < 0f && valueRange.endInclusive > 0f
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-5f)

    Slider(
        state = state,
        onValueChange = { next ->
            state.value = next
            onValueChange(next)
        },
        modifier = modifier.heightIn(min = NoctisDimens.MinTouchTarget),
        interactionSource = interactionSource,
        thumb = {
            // 20dp sleek Amber thumb with comfortable vertical 48dp hitbox via Slider heightIn
            Box(
                modifier = Modifier.size(width = 20.dp, height = NoctisDimens.MinTouchTarget),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(NoctisColors.AccentAmber)
                        .border(2.dp, NoctisColors.BackgroundPure, CircleShape)
                )
            }
        },
        track = { sliderState ->
            val fraction = ((sliderState.value - valueRange.start) / span).coerceIn(0f, 1f)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
            ) {
                val trackHeight = 3.5.dp.toPx()
                val centerY = size.height / 2f
                val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                // Full inactive track
                drawRoundRect(
                    color = NoctisColors.DividerSubtle,
                    topLeft = Offset(0f, centerY - trackHeight / 2f),
                    size = Size(size.width, trackHeight),
                    cornerRadius = corner
                )

                // Active fill (from center for bipolar sliders, from left for unipolar)
                if (isBipolar) {
                    val zeroFraction = ((0f - valueRange.start) / span).coerceIn(0f, 1f)
                    val startX = minOf(zeroFraction, fraction) * size.width
                    val endX = maxOf(zeroFraction, fraction) * size.width
                    if (endX - startX > 0.5f) {
                        drawRoundRect(
                            color = NoctisColors.AccentAmber,
                            topLeft = Offset(startX, centerY - trackHeight / 2f),
                            size = Size(endX - startX, trackHeight),
                            cornerRadius = corner
                        )
                    }
                    // Subtle center zero tick mark
                    val zeroX = zeroFraction * size.width
                    val tickHalf = 4.dp.toPx()
                    drawLine(
                        color = NoctisColors.TextSecondary.copy(alpha = 0.7f),
                        start = Offset(zeroX, centerY - tickHalf),
                        end = Offset(zeroX, centerY + tickHalf),
                        strokeWidth = 1.5.dp.toPx()
                    )
                } else {
                    val activeW = fraction * size.width
                    if (activeW > 0.5f) {
                        drawRoundRect(
                            color = NoctisColors.AccentAmber,
                            topLeft = Offset(0f, centerY - trackHeight / 2f),
                            size = Size(activeW, trackHeight),
                            cornerRadius = corner
                        )
                    }
                }
            }
        }
    )
}
