package com.aex.noctis.ui.camera.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Samsung One UI 7 / Leica inspired Interactive Zoom Control:
 * - Tap `0.6x..10x` for instant optical stop snap (`48x48dp` targets).
 * - Long-press or drag horizontally anywhere on the zoom bar to smoothly expand into a 1-handed
 *   logarithmic Precision Tick-Mark Zoom Ruler (`minZoom..maxZoom`) with micro-haptic detents.
 * - Single persistent outer drag container ensures continuous zoom tracking without dropping pointer
 *   events when transitioning between pills and ruler.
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
    onZoomRatioChange: (Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var isRulerExpanded by remember { mutableStateOf(false) }
    var isDraggingRuler by remember { mutableStateOf(false) }
    var rulerActivitySeq by remember { mutableIntStateOf(0) }
    var lastDetentBucket by remember { mutableIntStateOf((currentZoomRatio * 2f).roundToInt()) }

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
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(52.dp)
            .pointerInput(safeMin, safeMax) {
                val slopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var totalDx = 0f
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
                        val dx = active.position.x - active.previousPosition.x
                        totalDx += dx
                        if (!isDragging && abs(totalDx) > slopPx) {
                            isDragging = true
                            isRulerExpanded = true
                            isDraggingRuler = true
                            lastDetentBucket = (latestZoom * 2f).roundToInt()
                        }
                        if (isDragging && dx != 0f) {
                            active.consume()
                            val trackWidthPx = size.width.coerceAtLeast(180).toFloat()
                            val curLog = ln(latestZoom.coerceIn(safeMin, safeMax).toDouble()).toFloat()
                            val nextLog = (curLog + (dx / trackWidthPx) * logSpan).coerceIn(logMin, logMax)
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
            label = "zoom_ruler_mode"
        ) { expanded ->
            if (expanded) {
                PrecisionZoomRulerVisual(
                    lenses = lenses,
                    currentZoomRatio = currentZoomRatio,
                    safeMin = safeMin,
                    safeMax = safeMax,
                    logMin = logMin,
                    logSpan = logSpan
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = NoctisColors.SurfacePill
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        lenses.forEach { lens ->
                            val isSelected = lens == activeLens
                            val showCustomZoom = isSelected && abs(currentZoomRatio - lens.nominalZoom) >= 0.15f
                            val displayLabel = if (showCustomZoom) {
                                String.format(Locale.US, "%.1fx", currentZoomRatio)
                            } else {
                                lens.pillLabel
                            }

                            Box(
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = NoctisDimens.MinTouchTarget,
                                        minHeight = NoctisDimens.MinTouchTarget
                                    )
                                    .clip(CircleShape)
                                    .combinedClickable(
                                        role = Role.Tab,
                                        onClick = { onSelectLens(lens) },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            isRulerExpanded = true
                                            rulerActivitySeq++
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 38.dp, minHeight = 36.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) NoctisColors.BackgroundPure else Color.Transparent)
                                        .border(
                                            width = if (isSelected) 1.2.dp else 0.dp,
                                            color = if (isSelected) NoctisColors.AccentAmber else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = displayLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrecisionZoomRulerVisual(
    lenses: List<LensType>,
    currentZoomRatio: Float,
    safeMin: Float,
    safeMax: Float,
    logMin: Float,
    logSpan: Float
) {
    val fraction = ((ln(currentZoomRatio.coerceIn(safeMin, safeMax).toDouble()).toFloat() - logMin) / logSpan)
        .coerceIn(0f, 1f)

    // Constant 52dp layout footprint; floating zoom readout sits above via offset so ZERO vertical shift occurs
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 24.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(NoctisDimens.PillCorner),
            color = NoctisColors.BackgroundPure.copy(alpha = 0.88f),
            border = BorderStroke(0.75.dp, NoctisColors.AccentAmber.copy(alpha = 0.7f)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .wrapContentSize(unbounded = true)
                .offset(y = (-34).dp)
        ) {
            Text(
                text = String.format(Locale.US, "%.1f×", currentZoomRatio),
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.AccentAmber,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = NoctisColors.SurfacePill,
            border = BorderStroke(0.75.dp, NoctisColors.DividerSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .height(NoctisDimens.MinTouchTarget)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(NoctisDimens.MinTouchTarget)
                    .padding(horizontal = 18.dp)
            ) {
                val tickCount = 32
                val centerY = size.height / 2f
                val stepX = size.width / tickCount

                for (i in 0..tickCount) {
                    val x = i * stepX
                    val isMajor = i % 4 == 0
                    val halfH = if (isMajor) 8.dp.toPx() else 4.dp.toPx()
                    drawLine(
                        color = if (isMajor) {
                            NoctisColors.TextPrimary.copy(alpha = 0.65f)
                        } else {
                            NoctisColors.TextSecondary.copy(alpha = 0.35f)
                        },
                        start = Offset(x, centerY - halfH),
                        end = Offset(x, centerY + halfH),
                        strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
                    )
                }

                // Optical stop dots (0.6x, 1x, 2x, 3x, 5x, 10x)
                lenses.forEach { lens ->
                    val stopFrac = ((ln(lens.nominalZoom.coerceIn(safeMin, safeMax).toDouble()).toFloat() - logMin) / logSpan)
                        .coerceIn(0f, 1f)
                    drawCircle(
                        color = NoctisColors.AccentAmber.copy(alpha = 0.8f),
                        radius = 2.dp.toPx(),
                        center = Offset(stopFrac * size.width, size.height - 7.dp.toPx())
                    )
                }

                // Active Warm Amber center indicator needle
                val needleX = fraction * size.width
                drawLine(
                    color = NoctisColors.AccentAmber,
                    start = Offset(needleX, 7.dp.toPx()),
                    end = Offset(needleX, size.height - 7.dp.toPx()),
                    strokeWidth = 2.5.dp.toPx()
                )
            }
        }
    }
}
