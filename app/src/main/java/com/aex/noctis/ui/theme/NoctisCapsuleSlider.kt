package com.aex.noctis.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Luxury iOS / Samsung One UI 7 Capsule Fill Slider (`0f..1f`):
 * - Symmetrical full-width matte capsule (`28dp` idle -> `32dp` tactile bloom on drag) inside a
 *   `48dp` minimum touch container.
 * - Smooth Warm Amber gradient fill from left to right with a subtle inner grip bar and crisp
 *   contrast-adaptive tabular `%` readout nested cleanly inside the right edge.
 * - Mechanical micro-haptic detents every 10% and at 0%/100% stops.
 */
@Composable
fun NoctisCapsuleSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val clamped = value.coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticBucket by remember { mutableIntStateOf((clamped * 10f).roundToInt()) }

    val capsuleHeight by animateDpAsState(
        targetValue = if (isDragging) 32.dp else 28.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
        label = "capsule_slider_height"
    )
    val readoutColor by animateColorAsState(
        targetValue = if (clamped >= 0.80f) {
            Color(0xFF14110B)
        } else {
            NoctisColors.TextPrimary.copy(alpha = 0.92f)
        },
        animationSpec = tween(140),
        label = "capsule_readout_color"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(NoctisDimens.MinTouchTarget)
            .pointerInput(Unit) {
                fun xToValue(xPx: Float): Float {
                    val w = size.width.coerceAtLeast(1).toFloat()
                    return (xPx / w).coerceIn(0f, 1f)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    down.consume()
                    isDragging = true
                    val initial = xToValue(down.position.x)
                    val initialBucket = (initial * 10f).roundToInt()
                    if (initialBucket != lastHapticBucket) {
                        lastHapticBucket = initialBucket
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    latestOnChange(initial)

                    while (true) {
                        val event = awaitPointerEvent()
                        val active = event.changes.firstOrNull { it.pressed }
                        if (active == null) {
                            isDragging = false
                            break
                        }
                        active.consume()
                        val next = xToValue(active.position.x)
                        val bucket = (next * 10f).roundToInt()
                        if (bucket != lastHapticBucket) {
                            lastHapticBucket = bucket
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        latestOnChange(next)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(capsuleHeight)
                .clip(CircleShape),
            contentAlignment = Alignment.CenterEnd
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.height / 2f
                val corner = CornerRadius(radius, radius)

                // Dark matte capsule base
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.11f),
                    cornerRadius = corner
                )

                // Progressive Warm Amber gradient fill
                val fillWidth = (size.width * clamped).coerceIn(0f, size.width)
                if (fillWidth > 0.5f) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFC58724),
                                NoctisColors.AccentAmber
                            ),
                            startX = 0f,
                            endX = size.width
                        ),
                        size = Size(fillWidth, size.height)
                    )

                    // Subtle tactile grip notch near leading edge (hidden when overlapping right readout)
                    if (clamped in 0.10f..0.76f) {
                        val barW = 2.5.dp.toPx()
                        val barH = size.height * 0.42f
                        val barX = (fillWidth - 9.dp.toPx()).coerceAtLeast(6.dp.toPx())
                        drawRoundRect(
                            color = Color(0xFF14110B).copy(alpha = 0.45f),
                            topLeft = Offset(barX, (size.height - barH) / 2f),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }

                // Crisp hairline glass rim
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.09f),
                    cornerRadius = corner,
                    style = Stroke(width = 0.75.dp.toPx())
                )
            }

            Text(
                text = "${(clamped * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = readoutColor,
                maxLines = 1,
                modifier = Modifier.padding(end = 12.dp)
            )
        }
    }
}
