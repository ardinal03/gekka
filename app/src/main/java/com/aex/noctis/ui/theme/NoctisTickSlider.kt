package com.aex.noctis.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Luxury Leica/Apple-style Precision Tick-Mark Slider (`0f..1f`):
 * - 41 hairline ticks (major every 10%) progressively lighting up in Warm Amber.
 * - Sleek vertical indicator needle with subtle drag lift, tabular `%` readout,
 *   and crisp mechanical micro-haptic detents on every 10% major tick.
 */
@Composable
fun NoctisTickSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val clamped = value.coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticBucket by remember { mutableIntStateOf((clamped * 10f).roundToInt()) }

    val activeLift by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "tick_slider_lift"
    )
    val readoutScale by animateFloatAsState(
        targetValue = if (isDragging) 1.08f else 1.0f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 520f),
        label = "tick_readout_scale"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(NoctisDimens.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(NoctisDimens.MinTouchTarget)
                .pointerInput(Unit) {
                    val edgeInsetPx = 6.dp.toPx()
                    fun xToValue(xPx: Float): Float {
                        val usable = (size.width - edgeInsetPx * 2f).coerceAtLeast(1f)
                        return ((xPx - edgeInsetPx) / usable).coerceIn(0f, 1f)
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
                }
        ) {
            val edgeInset = 6.dp.toPx()
            val trackStart = edgeInset
            val trackWidth = (size.width - edgeInset * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val totalTicks = 40
            val needleX = trackStart + clamped * trackWidth

            for (i in 0..totalTicks) {
                val tickFrac = i / totalTicks.toFloat()
                val x = trackStart + tickFrac * trackWidth
                val isMajor = i % 4 == 0
                val isLit = tickFrac <= clamped + 0.002f
                val halfH = if (isMajor) 6.5.dp.toPx() else 3.5.dp.toPx()
                val stroke = if (isMajor) 1.5.dp.toPx() else 1.0.dp.toPx()

                val tickColor = when {
                    isLit && isMajor -> NoctisColors.AccentAmber.copy(alpha = 0.95f)
                    isLit -> NoctisColors.AccentAmber.copy(alpha = 0.52f)
                    isMajor -> Color.White.copy(alpha = 0.34f)
                    else -> Color.White.copy(alpha = 0.16f)
                }

                drawLine(
                    color = tickColor,
                    start = Offset(x, centerY - halfH),
                    end = Offset(x, centerY + halfH),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }

            // Soft glow halo when dragging + crisp Warm Amber indicator needle
            if (activeLift > 0.02f) {
                drawLine(
                    color = NoctisColors.AccentAmber.copy(alpha = 0.24f * activeLift),
                    start = Offset(needleX, centerY - 12.dp.toPx()),
                    end = Offset(needleX, centerY + 12.dp.toPx()),
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            val needleHalfH = (9.5f + 2.5f * activeLift).dp.toPx()
            drawLine(
                color = NoctisColors.AccentAmber,
                start = Offset(needleX, centerY - needleHalfH),
                end = Offset(needleX, centerY + needleHalfH),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = "${(clamped * 100f).roundToInt()}%",
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = if (isDragging) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.90f),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier
                .width(42.dp)
                .graphicsLayer {
                    scaleX = readoutScale
                    scaleY = readoutScale
                }
        )
    }
}
