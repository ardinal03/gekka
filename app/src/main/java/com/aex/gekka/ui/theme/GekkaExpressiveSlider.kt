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
import androidx.compose.foundation.systemGestureExclusion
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ultra-Minimal Leica/Halide Precision Hairline Slider (supports both unipolar `0f..1f` and
 * bipolar `-1f..1f` ranges):
 * - Sleek `2.5dp` hairline track with Warm Amber active fill and crisp neutral center tick in
 *   bipolar mode (zero chunky blocks or visual dot clutter).
 * - Compact `12dp` precision circular thumb (`15dp` on drag) with pure-black separation ring,
 *   magnetic snap-to-zero (`±0.018 * span`), and mechanical micro-haptic detents.
 * - Quiet right-aligned tabular monospace readout.
 */
@Composable
fun GekkaExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    formatValue: (Float) -> String = { "${(it * 100f).roundToInt()}%" },
    showValueLabel: Boolean = true,
    enabled: Boolean = true,
    onDraggingChanged: (Boolean) -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val isBipolar = valueRange.start < 0f && valueRange.endInclusive > 0f
    val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val fraction = ((clamped - valueRange.start) / span).coerceIn(0f, 1f)
    val zeroFraction = if (isBipolar) ((0f - valueRange.start) / span).coerceIn(0f, 1f) else 0f

    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnDraggingChanged by rememberUpdatedState(onDraggingChanged)
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticBucket by remember { mutableIntStateOf((fraction * 4f).roundToInt()) }

    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 7.5.dp else 6.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
        label = "leica_slider_thumb_r"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(GekkaDimens.MinTouchTarget)
            .systemGestureExclusion(),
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
                        latestOnDraggingChanged(true)
                        try {
                            val (initial, initialFrac) = xToMappedValue(down.position.x)
                            var lastEmitted = initial
                            val initialBucket = (initialFrac * 4f).roundToInt()
                            if (initialBucket != lastHapticBucket) {
                                lastHapticBucket = initialBucket
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnChange(initial)

                            while (true) {
                                val event = awaitPointerEvent()
                                val active = event.changes.firstOrNull { it.id == down.id && it.pressed }
                                if (active == null) break
                                active.consume()
                                val (next, nextFrac) = xToMappedValue(active.position.x)
                                val changedSignificantly = abs(next - lastEmitted) > span * 0.0005f ||
                                    (next == 0f && lastEmitted != 0f) ||
                                    (next == valueRange.start && lastEmitted != valueRange.start) ||
                                    (next == valueRange.endInclusive && lastEmitted != valueRange.endInclusive)
                                if (!changedSignificantly) continue
                                lastEmitted = next
                                val bucket = (nextFrac * 4f).roundToInt()
                                if (bucket != lastHapticBucket) {
                                    lastHapticBucket = bucket
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                latestOnChange(next)
                            }
                        } finally {
                            isDragging = false
                            latestOnDraggingChanged(false)
                        }
                    }
                }
        ) {
            val inset = 8.dp.toPx()
            val trackH = 2.5.dp.toPx()
            val centerY = size.height / 2f
            val usableW = (size.width - inset * 2f).coerceAtLeast(1f)
            val thumbX = inset + fraction * usableW
            val zeroX = inset + zeroFraction * usableW

            val inactiveColor = Color.White.copy(alpha = if (enabled) 0.16f else 0.08f)
            val activeColor = if (enabled) {
                GekkaColors.AccentAmber
            } else {
                Color.White.copy(alpha = 0.24f)
            }

            // 1. Hairline inactive track
            drawLine(
                color = inactiveColor,
                start = Offset(inset, centerY),
                end = Offset(size.width - inset, centerY),
                strokeWidth = trackH,
                cap = StrokeCap.Round
            )

            // 2. Active Warm Amber hairline segment
            val activeStartX = if (isBipolar) minOf(zeroX, thumbX) else inset
            val activeEndX = if (isBipolar) maxOf(zeroX, thumbX) else thumbX
            if (activeEndX - activeStartX > 0.5f) {
                drawLine(
                    color = activeColor,
                    start = Offset(activeStartX, centerY),
                    end = Offset(activeEndX, centerY),
                    strokeWidth = trackH,
                    cap = StrokeCap.Round
                )
            }

            // 3. Crisp center zero-tick (bipolar only, zero extra stop dots)
            if (isBipolar) {
                val tickW = 1.5.dp.toPx()
                val tickH = 8.dp.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = if (enabled) 0.42f else 0.18f),
                    topLeft = Offset(zeroX - tickW / 2f, centerY - tickH / 2f),
                    size = Size(tickW, tickH),
                    cornerRadius = CornerRadius(tickW / 2f, tickW / 2f)
                )
            }

            // 4. Precision circular thumb with subtle dark separation halo
            val r = thumbRadius.toPx()
            if (isDragging && enabled) {
                drawCircle(
                    color = GekkaColors.AccentAmber.copy(alpha = 0.18f),
                    radius = r + 5.dp.toPx(),
                    center = Offset(thumbX, centerY)
                )
            }
            drawCircle(
                color = Color.Black.copy(alpha = 0.82f),
                radius = r + 1.5.dp.toPx(),
                center = Offset(thumbX, centerY)
            )
            drawCircle(
                color = activeColor,
                radius = r,
                center = Offset(thumbX, centerY)
            )
        }

        if (showValueLabel) {
            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = formatValue(clamped),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = when {
                    !enabled -> GekkaColors.TextPrimary.copy(alpha = 0.34f)
                    isDragging || (isBipolar && abs(clamped) > 0.005f) -> GekkaColors.AccentAmber
                    else -> GekkaColors.TextPrimary.copy(alpha = 0.74f)
                },
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.widthIn(min = 38.dp)
            )
        }
    }
}
