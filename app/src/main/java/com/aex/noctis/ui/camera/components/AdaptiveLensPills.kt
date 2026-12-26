package com.aex.noctis.ui.camera.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.ui.theme.NoctisColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Editorial Leica / Hasselblad Right-Center Vertical Zoom Rail (Zero-Pill):
 * - Anchored on the right edge (`10x` top -> `0.6x` bottom) over a seamless horizontal gradient scrim.
 * - Bare focal typography with Warm Amber `#E5A93B` highlight + crisp horizontal tick indicator on
 *   the active stop (zero capsule outlines, zero circular rings).
 * - Vertical drag or long-press expands smoothly in-place into a logarithmic Vertical Precision
 *   Tick-Mark Zoom Ruler (`minZoom..maxZoom`) with micro-haptic detents and live `2.8×` readout
 *   floating to the LEFT of the thumb so it is never occluded while dragging.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdaptiveLensPills(
    lenses: List<LensType>,
    activeLens: LensType,
    currentZoomRatio: Float,
    minZoomRatio: Float,
    maxZoomRatio: Float,
    onSelectLens: (LensType) -> Unit,
    onZoomRatioChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var isRulerExpanded by remember { mutableStateOf(false) }
    var isDraggingRuler by remember { mutableStateOf(false) }
    var rulerActivitySeq by remember { mutableIntStateOf(0) }
    var lastDetentBucket by remember { mutableIntStateOf((currentZoomRatio * 2f).roundToInt()) }

    val orderedLenses = remember(lenses) { lenses.sortedByDescending { it.nominalZoom } }
    val latestZoom by rememberUpdatedState(currentZoomRatio)
    val safeMin = minZoomRatio.coerceAtLeast(0.5f)
    val safeMax = maxZoomRatio.coerceAtLeast(safeMin + 0.1f)
    val logMin = ln(safeMin.toDouble()).toFloat()
    val logMax = ln(safeMax.toDouble()).toFloat()
    val logSpan = (logMax - logMin).coerceAtLeast(0.01f)

    LaunchedEffect(isRulerExpanded, isDraggingRuler, rulerActivitySeq) {
        if (isRulerExpanded && !isDraggingRuler) {
            delay(1_800L)
            isRulerExpanded = false
        }
    }

    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = modifier
            .width(64.dp)
            .height(260.dp)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.48f),
                            0.55f to Color.Black.copy(alpha = 0.22f),
                            1.0f to Color.Transparent
                        ),
                        center = Offset(size.width, size.height * 0.5f),
                        radius = size.height * 0.52f
                    )
                )
            }
            .pointerInput(safeMin, safeMax) {
                val slopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var totalDy = 0f
                    var isDragging = false

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val active = event.changes.firstOrNull { it.pressed }
                        if (active == null) {
                            if (isDragging) {
                                isDraggingRuler = false
                                rulerActivitySeq++
                            }
                            break
                        }
                        val dy = active.position.y - active.previousPosition.y
                        totalDy += dy
                        if (!isDragging && abs(totalDy) > slopPx) {
                            isDragging = true
                            isRulerExpanded = true
                            isDraggingRuler = true
                            lastDetentBucket = (latestZoom * 2f).roundToInt()
                        }
                        if (isDragging && dy != 0f) {
                            active.consume()
                            val trackHeightPx = size.height.coerceAtLeast(180).toFloat()
                            val curLog = ln(latestZoom.coerceIn(safeMin, safeMax).toDouble()).toFloat()
                            // Dragging UP (negative dy) zooms IN toward maxZoom; DOWN zooms OUT toward minZoom
                            val nextLog = (curLog + (-dy / trackHeightPx) * logSpan).coerceIn(logMin, logMax)
                            val nextZoom = exp(nextLog.toDouble()).toFloat()
                            val bucket = (nextZoom * 2f).roundToInt()
                            if (bucket != lastDetentBucket) {
                                lastDetentBucket = bucket
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            rulerActivitySeq++
                            onZoomRatioChange(nextZoom)
                        }
                    }
                }
            }
    ) {
        AnimatedContent(
            targetState = isRulerExpanded,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "vertical_zoom_ruler_mode"
        ) { expanded ->
            if (expanded) {
                VerticalPrecisionZoomRuler(
                    lenses = orderedLenses,
                    currentZoomRatio = currentZoomRatio,
                    safeMin = safeMin,
                    safeMax = safeMax,
                    logMin = logMin,
                    logSpan = logSpan
                )
            } else {
                val textShadow = remember {
                    Shadow(
                        color = Color.Black.copy(alpha = 0.78f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 6f
                    )
                }
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.End
                ) {
                    orderedLenses.forEach { lens ->
                        val isSelected = lens == activeLens
                        val showCustomZoom = isSelected && abs(currentZoomRatio - lens.nominalZoom) >= 0.15f
                        val displayLabel = if (showCustomZoom) {
                            String.format(Locale.US, "%.1fx", currentZoomRatio)
                        } else {
                            lens.pillLabel
                        }

                        Row(
                            modifier = Modifier
                                .width(56.dp)
                                .defaultMinSize(minHeight = 38.dp)
                                .combinedClickable(
                                    role = Role.Tab,
                                    onClick = { onSelectLens(lens) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        isRulerExpanded = true
                                        rulerActivitySeq++
                                    }
                                )
                                .padding(end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = displayLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    shadow = textShadow
                                ),
                                color = if (isSelected) {
                                    NoctisColors.AccentAmber
                                } else {
                                    NoctisColors.TextPrimary.copy(alpha = 0.76f)
                                },
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (isSelected) 10.dp else 4.dp)
                                    .height(if (isSelected) 2.dp else 1.dp)
                                    .background(
                                        if (isSelected) {
                                            NoctisColors.AccentAmber
                                        } else {
                                            NoctisColors.TextPrimary.copy(alpha = 0.28f)
                                        }
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalPrecisionZoomRuler(
    lenses: List<LensType>,
    currentZoomRatio: Float,
    safeMin: Float,
    safeMax: Float,
    logMin: Float,
    logSpan: Float
) {
    // 0f = minZoom (bottom), 1f = maxZoom (top)
    val fraction = ((ln(currentZoomRatio.coerceIn(safeMin, safeMax).toDouble()).toFloat() - logMin) / logSpan)
        .coerceIn(0f, 1f)
    val readoutShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.90f),
            offset = Offset(0f, 2f),
            blurRadius = 10f
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.CenterEnd
    ) {
        // Borderless Warm Amber live readout floating to the LEFT of the right thumb (never occluded)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .wrapContentSize(unbounded = true)
                .offset(x = (-48).dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.55f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = String.format(Locale.US, "%.1f×", currentZoomRatio),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    shadow = readoutShadow
                ),
                color = NoctisColors.AccentAmber,
                maxLines = 1
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxHeight()
                .width(42.dp)
                .padding(vertical = 18.dp, horizontal = 8.dp)
        ) {
            val tickCount = 32
            val rightX = size.width
            val stepY = size.height / tickCount

            for (i in 0..tickCount) {
                val y = i * stepY
                val isMajor = i % 4 == 0
                val tickLen = if (isMajor) 13.dp.toPx() else 7.dp.toPx()
                drawLine(
                    color = if (isMajor) {
                        NoctisColors.TextPrimary.copy(alpha = 0.70f)
                    } else {
                        NoctisColors.TextSecondary.copy(alpha = 0.38f)
                    },
                    start = Offset(rightX - tickLen, y),
                    end = Offset(rightX, y),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Optical stop markers (`10x` near top, `0.6x` near bottom)
            lenses.forEach { lens ->
                val stopFrac = ((ln(lens.nominalZoom.coerceIn(safeMin, safeMax).toDouble()).toFloat() - logMin) / logSpan)
                    .coerceIn(0f, 1f)
                val stopY = size.height * (1f - stopFrac)
                drawCircle(
                    color = NoctisColors.AccentAmber.copy(alpha = 0.85f),
                    radius = 2.dp.toPx(),
                    center = Offset(3.dp.toPx(), stopY)
                )
            }

            // Active Warm Amber horizontal needle
            val needleY = size.height * (1f - fraction)
            drawLine(
                color = NoctisColors.AccentAmber,
                start = Offset(0f, needleY),
                end = Offset(rightX, needleY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
