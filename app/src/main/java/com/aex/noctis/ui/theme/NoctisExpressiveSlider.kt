package com.aex.noctis.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Material 3 Expressive Split-Track Vertical-Bar Slider (`0f..1f`):
 * - Symmetrical full-width `16dp` split track (`8dp` outer semicircular caps, `2dp` inner cut
 *   corners separated by a crisp `6dp` gap around the vertical Amber handle).
 * - Tactile vertical handle (`4dp×32dp` idle -> `3dp×36dp` squeeze-bloom while dragging).
 * - 5 subtle stop dots (`0/25/50/75/100%`) with micro-haptic detents and floating `%` readout
 *   shown cleanly while dragging so the idle bar remains 100% symmetrical.
 */
@Composable
fun NoctisExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val clamped = value.coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)
    var isDragging by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    var lastHapticBucket by remember { mutableIntStateOf((clamped * 4f).roundToInt()) }

    val handleWidth by animateDpAsState(
        targetValue = if (isDragging) 3.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 520f),
        label = "expr_handle_w"
    )
    val handleHeight by animateDpAsState(
        targetValue = if (isDragging) 36.dp else 32.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
        label = "expr_handle_h"
    )

    val activePath = remember { Path() }
    val inactivePath = remember { Path() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(NoctisDimens.MinTouchTarget)
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .pointerInput(Unit) {
                val insetPx = 8.dp.toPx()
                fun xToValue(xPx: Float): Float {
                    val usable = (size.width - insetPx * 2f).coerceAtLeast(1f)
                    return ((xPx - insetPx) / usable).coerceIn(0f, 1f)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    down.consume()
                    isDragging = true
                    val initial = xToValue(down.position.x)
                    val initialBucket = (initial * 4f).roundToInt()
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
                        val bucket = (next * 4f).roundToInt()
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
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(NoctisDimens.MinTouchTarget)
        ) {
            val trackH = 16.dp.toPx()
            val outerR = CornerRadius(trackH / 2f, trackH / 2f)
            val innerR = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            val trackTop = (size.height - trackH) / 2f
            val trackBottom = trackTop + trackH
            val centerY = size.height / 2f

            val inset = trackH / 2f
            val usableW = (size.width - inset * 2f).coerceAtLeast(1f)
            val handleX = inset + clamped * usableW
            val hW = handleWidth.toPx()
            val hH = handleHeight.toPx()
            val gap = 6.dp.toPx()
            val halfClearance = hW / 2f + gap

            // 1. Active left split segment (Warm Amber)
            val leftEnd = (handleX - halfClearance).coerceIn(0f, size.width)
            if (leftEnd > 2.dp.toPx()) {
                activePath.reset()
                activePath.addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = trackTop,
                        right = leftEnd,
                        bottom = trackBottom,
                        topLeftCornerRadius = outerR,
                        bottomLeftCornerRadius = outerR,
                        topRightCornerRadius = innerR,
                        bottomRightCornerRadius = innerR
                    )
                )
                drawPath(path = activePath, color = NoctisColors.AccentAmber)
            }

            // 2. Inactive right split segment (Matte dark track)
            val rightStart = (handleX + halfClearance).coerceIn(0f, size.width)
            if (size.width - rightStart > 2.dp.toPx()) {
                inactivePath.reset()
                inactivePath.addRoundRect(
                    RoundRect(
                        left = rightStart,
                        top = trackTop,
                        right = size.width,
                        bottom = trackBottom,
                        topLeftCornerRadius = innerR,
                        bottomLeftCornerRadius = innerR,
                        topRightCornerRadius = outerR,
                        bottomRightCornerRadius = outerR
                    )
                )
                drawPath(path = inactivePath, color = Color.White.copy(alpha = 0.14f))
            }

            // 3. Five subtle stop dots (0%, 25%, 50%, 75%, 100%)
            val dotRadius = 2.dp.toPx()
            val dotClearance = halfClearance + 3.dp.toPx()
            for (step in 0..4) {
                val frac = step / 4f
                val dotX = inset + frac * usableW
                if (abs(dotX - handleX) > dotClearance) {
                    val isOnActive = dotX < handleX
                    drawCircle(
                        color = if (isOnActive) {
                            Color(0xFF14110B).copy(alpha = 0.72f)
                        } else {
                            Color.White.copy(alpha = 0.42f)
                        },
                        radius = dotRadius,
                        center = Offset(dotX, centerY)
                    )
                }
            }

            // 4. Vertical pill handle (Warm Amber)
            drawRoundRect(
                color = NoctisColors.AccentAmber,
                topLeft = Offset(handleX - hW / 2f, centerY - hH / 2f),
                size = Size(hW, hH),
                cornerRadius = CornerRadius(hW / 2f, hW / 2f)
            )
        }

        // Crisp `%` readout floats gently above the vertical bar ONLY while dragging
        val insetPx = with(density) { 8.dp.toPx() }
        val usablePx = (trackWidthPx - insetPx * 2f).coerceAtLeast(1f)
        val rawCenterX = insetPx + clamped * usablePx
        val maxShift = (trackWidthPx / 2f - 22f).coerceAtLeast(0f)
        val clampedBadgeOffsetX = (rawCenterX - trackWidthPx / 2f).coerceIn(-maxShift, maxShift)
        val liftY = with(density) { (-30).dp.roundToPx() }

        AnimatedVisibility(
            visible = isDragging,
            enter = fadeIn(tween(110)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.Center)
                .offset { IntOffset(clampedBadgeOffsetX.roundToInt(), liftY) }
        ) {
            Text(
                text = "${(clamped * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = NoctisColors.AccentAmber,
                maxLines = 1
            )
        }
    }
}
