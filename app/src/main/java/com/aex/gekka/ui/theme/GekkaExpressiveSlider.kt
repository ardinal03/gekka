package com.aex.gekka.ui.theme

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Material 3 Expressive Split-Track Vertical-Bar Slider (supports both unipolar `0f..1f` and
 * bipolar `-1f..1f` ranges):
 * - `16dp` split track (`8dp` outer semicircular caps, `2dp` inner cut corners separated by a
 *   crisp `6dp` gap around the vertical Amber handle) + 5 subtle stop dots.
 * - In bipolar mode, Warm Amber highlights outward from the neutral `0` center with a gentle
 *   magnetic snap-to-zero (`±0.035`) and mechanical micro-haptic detents.
 * - Clean right-aligned tabular readout.
 */
@Composable
fun GekkaExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    formatValue: (Float) -> String = { "${(it * 100f).roundToInt()}%" },
    showValueLabel: Boolean = true,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val isBipolar = valueRange.start < 0f && valueRange.endInclusive > 0f
    val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val fraction = ((clamped - valueRange.start) / span).coerceIn(0f, 1f)
    val zeroFraction = if (isBipolar) ((0f - valueRange.start) / span).coerceIn(0f, 1f) else 0f

    val latestOnChange by rememberUpdatedState(onValueChange)
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticBucket by remember { mutableIntStateOf((fraction * 4f).roundToInt()) }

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

    val leftPath = remember { Path() }
    val rightPath = remember { Path() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(GekkaDimens.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(GekkaDimens.MinTouchTarget)
                .semantics(mergeDescendants = true) {
                    progressBarRangeInfo = ProgressBarRangeInfo(clamped, valueRange)
                    if (enabled) {
                        setProgress { target ->
                            val next = target.coerceIn(valueRange.start, valueRange.endInclusive)
                            latestOnChange(next)
                            true
                        }
                    }
                }
                .pointerInput(valueRange.start, valueRange.endInclusive, enabled) {
                    if (!enabled) return@pointerInput
                    val insetPx = 8.dp.toPx()
                    fun xToMappedValue(xPx: Float): Pair<Float, Float> {
                        val usable = (size.width - insetPx * 2f).coerceAtLeast(1f)
                        val frac = ((xPx - insetPx) / usable).coerceIn(0f, 1f)
                        var mapped = valueRange.start + frac * span
                        if (isBipolar && abs(mapped) < span * 0.018f) {
                            mapped = 0f
                        }
                        val snappedFrac = ((mapped - valueRange.start) / span).coerceIn(0f, 1f)
                        return mapped to snappedFrac
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        down.consume()
                        isDragging = true
                        val (initial, initialFrac) = xToMappedValue(down.position.x)
                        val initialBucket = (initialFrac * 4f).roundToInt()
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
                            val (next, nextFrac) = xToMappedValue(active.position.x)
                            val bucket = (nextFrac * 4f).roundToInt()
                            if (bucket != lastHapticBucket) {
                                lastHapticBucket = bucket
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnChange(next)
                        }
                    }
                }
        ) {
            val trackH = 16.dp.toPx()
            val outerR = CornerRadius(trackH / 2f, trackH / 2f)
            val innerR = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            val trackTop = (size.height - trackH) / 2f
            val trackBottom = trackTop + trackH
            val centerY = size.height / 2f

            val inset = trackH / 2f
            val usableW = (size.width - inset * 2f).coerceAtLeast(1f)
            val handleX = inset + fraction * usableW
            val zeroX = inset + zeroFraction * usableW
            val hW = handleWidth.toPx()
            val hH = handleHeight.toPx()
            val gap = 6.dp.toPx()
            val halfClearance = hW / 2f + gap
            val matteTrackColor = Color.White.copy(alpha = if (enabled) 0.14f else 0.08f)
            val activeAccentColor = if (enabled) {
                GekkaColors.AccentAmber
            } else {
                Color.White.copy(alpha = 0.24f)
            }

            // 1. Left split segment (`0..leftEnd`)
            val leftEnd = (handleX - halfClearance).coerceIn(0f, size.width)
            if (leftEnd > 2.dp.toPx()) {
                leftPath.reset()
                leftPath.addRoundRect(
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
                if (!isBipolar) {
                    drawPath(path = leftPath, color = activeAccentColor)
                } else {
                    drawPath(path = leftPath, color = matteTrackColor)
                    if (clamped > 0f && leftEnd > zeroX) {
                        clipPath(leftPath) {
                            drawRect(
                                color = activeAccentColor,
                                topLeft = Offset(zeroX, trackTop),
                                size = Size(leftEnd - zeroX, trackH)
                            )
                        }
                    }
                }
            }

            // 2. Right split segment (`rightStart..size.width`)
            val rightStart = (handleX + halfClearance).coerceIn(0f, size.width)
            if (size.width - rightStart > 2.dp.toPx()) {
                rightPath.reset()
                rightPath.addRoundRect(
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
                drawPath(path = rightPath, color = matteTrackColor)
                if (isBipolar && clamped < 0f && zeroX > rightStart) {
                    clipPath(rightPath) {
                        drawRect(
                            color = activeAccentColor,
                            topLeft = Offset(rightStart, trackTop),
                            size = Size(zeroX - rightStart, trackH)
                        )
                    }
                }
            }

            // 3. Five subtle stop dots (`0%, 25%, 50%, 75%, 100%`)
            val dotRadius = 2.dp.toPx()
            val dotClearance = halfClearance + 3.dp.toPx()
            for (step in 0..4) {
                val frac = step / 4f
                val dotX = inset + frac * usableW
                if (abs(dotX - handleX) > dotClearance) {
                    val isOnActive = if (!isBipolar) {
                        dotX < handleX
                    } else {
                        (clamped > 0f && dotX in zeroX..leftEnd) ||
                            (clamped < 0f && dotX in rightStart..zeroX)
                    }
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

            // 4. Vertical pill handle (Warm Amber when enabled, muted graphite when disabled)
            drawRoundRect(
                color = activeAccentColor,
                topLeft = Offset(handleX - hW / 2f, centerY - hH / 2f),
                size = Size(hW, hH),
                cornerRadius = CornerRadius(hW / 2f, hW / 2f)
            )
        }

        if (showValueLabel) {
            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = formatValue(clamped),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = when {
                    !enabled -> GekkaColors.TextPrimary.copy(alpha = 0.36f)
                    isDragging || (isBipolar && abs(clamped) > 0.005f) -> GekkaColors.AccentAmber
                    else -> GekkaColors.TextPrimary.copy(alpha = 0.90f)
                },
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.widthIn(min = 44.dp)
            )
        }
    }
}
