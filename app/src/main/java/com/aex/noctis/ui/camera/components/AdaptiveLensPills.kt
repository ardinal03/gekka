package com.aex.noctis.ui.camera.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * 100% Background-Free Editorial Right-Center Vertical Zoom Rail:
 * - Zero background scrim on focal numbers (`10x..0.6x`), vertical tick ruler, and `3.4×` readout.
 * - Crisp multi-pass dark drop shadows on text, ticks, stop dots, and needle guarantee sharp
 *   daylight legibility over bright skies/walls without any translucent box or dark veil.
 * - Spring-animated tick expansion, scale lift, and smooth needle tracking with micro-haptic detents.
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
    var showFriendlyReadout by remember { mutableStateOf(false) }
    var friendlyReadoutSeq by remember { mutableIntStateOf(0) }
    var lastDetentBucket by remember { mutableIntStateOf((currentZoomRatio * 2f).roundToInt()) }

    val orderedLenses = remember(lenses) { lenses.sortedByDescending { it.nominalZoom } }
    val rowHeight = 44.dp
    val railHeight = (rowHeight * orderedLenses.size.coerceAtLeast(1)).coerceAtLeast(220.dp)
    val activeIndex = orderedLenses.indexOf(activeLens).coerceAtLeast(0)
    val activeRowY by animateDpAsState(
        targetValue = rowHeight * activeIndex,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "zoom_readout_row_y"
    )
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

    LaunchedEffect(friendlyReadoutSeq) {
        if (friendlyReadoutSeq > 0) {
            showFriendlyReadout = true
            delay(1_600L)
            showFriendlyReadout = false
        }
    }

    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = modifier
            .width(64.dp)
            .height(railHeight)
            .pointerInput(safeMin, safeMax) {
                val slopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var totalDy = 0f
                    var isDragging = false
                    var dragLogZoom = ln(latestZoom.coerceIn(safeMin, safeMax).toDouble()).toFloat()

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
                            dragLogZoom = ln(latestZoom.coerceIn(safeMin, safeMax).toDouble()).toFloat()
                            lastDetentBucket = (latestZoom * 2f).roundToInt()
                        }
                        if (isDragging && dy != 0f) {
                            active.consume()
                            val trackHeightPx = size.height.coerceAtLeast(180).toFloat()
                            dragLogZoom = (dragLogZoom + (-dy / trackHeightPx) * logSpan).coerceIn(logMin, logMax)
                            val nextZoom = exp(dragLogZoom.toDouble()).toFloat()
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
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)))
                    .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.94f, animationSpec = tween(120)))
            },
            label = "vertical_zoom_ruler_mode"
        ) { expanded ->
            if (expanded) {
                VerticalPrecisionZoomRuler(
                    lenses = orderedLenses,
                    activeLens = activeLens,
                    currentZoomRatio = currentZoomRatio,
                    safeMin = safeMin,
                    safeMax = safeMax,
                    logMin = logMin,
                    logSpan = logSpan
                )
            } else {
                val textShadow = remember {
                    Shadow(
                        color = Color.Black.copy(alpha = 0.92f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 8f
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

                        val labelScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.12f else 1.0f,
                            animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
                            label = "zoom_label_scale"
                        )
                        val tickWidth by animateDpAsState(
                            targetValue = if (isSelected) 12.dp else 4.dp,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
                            label = "zoom_tick_width"
                        )
                        val labelColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                NoctisColors.AccentAmber
                            } else {
                                NoctisColors.TextPrimary.copy(alpha = 0.84f)
                            },
                            animationSpec = tween(180),
                            label = "zoom_label_color"
                        )
                        val tickColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                NoctisColors.AccentAmber
                            } else {
                                NoctisColors.TextPrimary.copy(alpha = 0.42f)
                            },
                            animationSpec = tween(180),
                            label = "zoom_tick_color"
                        )

                        Row(
                            modifier = Modifier
                                .width(64.dp)
                                .height(rowHeight)
                                .clip(RoundedCornerShape(10.dp))
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(
                                        bounded = true,
                                        color = NoctisColors.AccentAmber.copy(alpha = 0.28f)
                                    ),
                                    role = Role.Tab,
                                    onClick = {
                                        friendlyReadoutSeq++
                                        onSelectLens(lens)
                                    },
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
                                color = labelColor,
                                maxLines = 1,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = labelScale
                                    scaleY = labelScale
                                }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            // Shadowed tick line with zero background
                            Canvas(
                                modifier = Modifier
                                    .width(tickWidth)
                                    .height(4.dp)
                            ) {
                                val cy = size.height / 2f
                                val strokePx = if (isSelected) 2.2.dp.toPx() else 1.2.dp.toPx()
                                val shadowOff = 1.dp.toPx()
                                drawLine(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    start = Offset(0f, cy + shadowOff),
                                    end = Offset(size.width, cy + shadowOff),
                                    strokeWidth = strokePx + 1.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = tickColor,
                                    start = Offset(0f, cy),
                                    end = Offset(size.width, cy),
                                    strokeWidth = strokePx,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }
        }

        // Beginner-friendly floating readout aligned pixel-for-pixel beside the active lens row
        if (!isRulerExpanded && showFriendlyReadout) {
            val friendlyName = stringResource(NoctisStringMapper.lensFriendlyRes(activeLens))
            val readoutShadow = remember {
                Shadow(
                    color = Color.Black.copy(alpha = 0.94f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 10f
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .height(rowHeight)
                    .offset { IntOffset((-8).dp.roundToPx(), activeRowY.roundToPx()) }
                    .wrapContentSize(align = Alignment.CenterEnd, unbounded = true),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = friendlyName,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        shadow = readoutShadow
                    ),
                    color = NoctisColors.AccentAmber,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun VerticalPrecisionZoomRuler(
    lenses: List<LensType>,
    activeLens: LensType,
    currentZoomRatio: Float,
    safeMin: Float,
    safeMax: Float,
    logMin: Float,
    logSpan: Float
) {
    val rawFraction = ((ln(currentZoomRatio.coerceIn(safeMin, safeMax).toDouble()).toFloat() - logMin) / logSpan)
        .coerceIn(0f, 1f)
    val smoothFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 780f),
        label = "zoom_needle_frac"
    )
    val readoutShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.94f),
            offset = Offset(0f, 2f),
            blurRadius = 10f
        )
    }
    val friendlyName = stringResource(NoctisStringMapper.lensFriendlyRes(activeLens))

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.CenterEnd
    ) {
        // 0% background live Warm Amber beginner-friendly readout floating cleanly LEFT of the ruler
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .wrapContentSize(align = Alignment.CenterEnd, unbounded = true)
                .offset(x = (-10).dp)
        ) {
            Text(
                text = String.format(Locale.US, "%.1f×", currentZoomRatio),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    shadow = readoutShadow
                ),
                color = NoctisColors.AccentAmber,
                maxLines = 1
            )
            Text(
                text = friendlyName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                    shadow = readoutShadow
                ),
                color = NoctisColors.TextPrimary.copy(alpha = 0.9f),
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
            val shadowOffset = 1.dp.toPx()
            val shadowColor = Color.Black.copy(alpha = 0.62f)

            for (i in 0..tickCount) {
                val y = i * stepY
                val isMajor = i % 4 == 0
                val tickLen = if (isMajor) 14.dp.toPx() else 7.dp.toPx()
                val strokePx = if (isMajor) 1.6.dp.toPx() else 1.1.dp.toPx()

                // Dark shadow pass for daylight contrast over white walls/sky
                drawLine(
                    color = shadowColor,
                    start = Offset(rightX - tickLen, y + shadowOffset),
                    end = Offset(rightX, y + shadowOffset),
                    strokeWidth = strokePx + 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = if (isMajor) {
                        NoctisColors.TextPrimary.copy(alpha = 0.88f)
                    } else {
                        NoctisColors.TextPrimary.copy(alpha = 0.52f)
                    },
                    start = Offset(rightX - tickLen, y),
                    end = Offset(rightX, y),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }

            // Optical stop markers with crisp shadow ring
            lenses.forEach { lens ->
                val stopFrac = ((ln(lens.nominalZoom.coerceIn(safeMin, safeMax).toDouble()).toFloat() - logMin) / logSpan)
                    .coerceIn(0f, 1f)
                val stopY = size.height * (1f - stopFrac)
                drawCircle(
                    color = shadowColor,
                    radius = 3.dp.toPx(),
                    center = Offset(3.dp.toPx(), stopY + shadowOffset * 0.5f)
                )
                drawCircle(
                    color = NoctisColors.AccentAmber,
                    radius = 2.1.dp.toPx(),
                    center = Offset(3.dp.toPx(), stopY)
                )
            }

            // Active Warm Amber horizontal needle with crisp dark drop shadow
            val needleY = size.height * (1f - smoothFraction)
            drawLine(
                color = Color.Black.copy(alpha = 0.75f),
                start = Offset(0f, needleY + shadowOffset),
                end = Offset(rightX, needleY + shadowOffset),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )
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
