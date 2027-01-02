package com.aex.gekka.ui.camera.components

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
import androidx.compose.foundation.systemGestureExclusion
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
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aex.gekka.R
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaHudFontFamily
import com.aex.gekka.ui.theme.rememberGekkaHaptics
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * 100% Background-Free Editorial Right-Center Vertical Zoom Rail:
 * - Zero background scrim on focal numbers (`10x..0.6x`), vertical tick ruler, and `3.4×` readout.
 * - Crisp multi-pass dark drop shadows on text, ticks, stop dots, and needle guarantee sharp
 *   daylight legibility over bright skies/walls without any translucent box or dark veil.
 * - Spring-animated tick expansion, scale lift, and smooth needle tracking with micro-haptic detents.
 */
@Composable
fun AdaptiveLensPills(
    lenses: ImmutableList<LensType>,
    activeLens: LensType,
    currentZoomRatio: Float,
    minZoomRatio: Float,
    maxZoomRatio: Float,
    onSelectLens: (LensType) -> Unit,
    onZoomRatioChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val gekkaHaptics = rememberGekkaHaptics()
    var isRulerExpanded by remember { mutableStateOf(false) }
    var isDraggingRuler by remember { mutableStateOf(false) }
    var rulerActivitySeq by remember { mutableIntStateOf(0) }
    var lastDetentBucket by remember { mutableIntStateOf((currentZoomRatio * 2f).roundToInt()) }

    val orderedLenses = remember(lenses) { lenses.sortedByDescending { it.nominalZoom } }
    val rowHeight = 48.dp
    val railHeight = (rowHeight * orderedLenses.size.coerceAtLeast(1)).coerceAtLeast(220.dp)
    val latestZoom by rememberUpdatedState(currentZoomRatio)
    val latestOnZoomRatioChange by rememberUpdatedState(onZoomRatioChange)
    val safeMin = minZoomRatio.coerceAtLeast(0.5f)
    val safeMax = maxZoomRatio.coerceAtLeast(safeMin + 0.1f)
    val logMin = ln(safeMin.toDouble()).toFloat()
    val logMax = ln(safeMax.toDouble()).toFloat()
    val logSpan = (logMax - logMin).coerceAtLeast(0.01f)

    LaunchedEffect(isRulerExpanded, isDraggingRuler, rulerActivitySeq) {
        if (isRulerExpanded && !isDraggingRuler) {
            delay(1_800L.milliseconds)
            isRulerExpanded = false
        }
    }

    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = modifier
            .padding(end = 4.dp)
            .width(64.dp)
            .height(railHeight)
            .systemGestureExclusion()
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
                                gekkaHaptics.dialTick()
                            }
                            rulerActivitySeq++
                            latestOnZoomRatioChange(nextZoom)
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
                                GekkaColors.AccentAmber
                            } else {
                                GekkaColors.TextPrimary.copy(alpha = 0.84f)
                            },
                            animationSpec = tween(180),
                            label = "zoom_label_color"
                        )
                        val tickColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                GekkaColors.AccentAmber
                            } else {
                                GekkaColors.TextPrimary.copy(alpha = 0.42f)
                            },
                            animationSpec = tween(180),
                            label = "zoom_tick_color"
                        )

                        val zoomCd = stringResource(R.string.cd_zoom_stop, displayLabel)
                        Row(
                            modifier = Modifier
                                .width(64.dp)
                                .height(rowHeight)
                                .clip(RoundedCornerShape(10.dp))
                                .semantics(mergeDescendants = true) {
                                    selected = isSelected
                                    contentDescription = zoomCd
                                }
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(
                                        bounded = true,
                                        color = GekkaColors.AccentAmber.copy(alpha = 0.28f)
                                    ),
                                    role = Role.Tab,
                                    onClick = {
                                        gekkaHaptics.presetDetent()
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
                                    fontFamily = GekkaHudFontFamily,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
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

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.CenterEnd
    ) {
        // 0% background live Warm Amber zoom readout floating cleanly LEFT of the ruler
        Text(
            text = String.format(Locale.US, "%.1f×", currentZoomRatio),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = GekkaHudFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                shadow = readoutShadow
            ),
            color = GekkaColors.AccentAmber,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .wrapContentSize(align = Alignment.CenterEnd, unbounded = true)
                .offset(x = (-10).dp)
        )

        Canvas(
            modifier = Modifier
                .fillMaxHeight()
                .width(42.dp)
                .padding(vertical = 18.dp, horizontal = 8.dp)
                .drawWithCache {
                    val tickCount = 32
                    val rightX = size.width
                    val stepY = size.height / tickCount
                    val shadowOffset = 1.dp.toPx()
                    val shadowColor = Color.Black.copy(alpha = 0.62f)
                    val majorColor = GekkaColors.TextPrimary.copy(alpha = 0.88f)
                    val minorColor = GekkaColors.TextPrimary.copy(alpha = 0.52f)
                    val majorLen = 14.dp.toPx()
                    val minorLen = 7.dp.toPx()
                    val majorStroke = 1.6.dp.toPx()
                    val minorStroke = 1.1.dp.toPx()
                    val shadowPad = 1.dp.toPx()
                    val stopX = 3.dp.toPx()
                    val stopShadowR = 3.dp.toPx()
                    val stopR = 2.1.dp.toPx()
                    val stopYs = lenses.map { lens ->
                        val stopFrac = ((ln(lens.nominalZoom.coerceIn(safeMin, safeMax).toDouble()).toFloat() - logMin) / logSpan)
                            .coerceIn(0f, 1f)
                        size.height * (1f - stopFrac)
                    }
                    onDrawBehind {
                        for (i in 0..tickCount) {
                            val y = i * stepY
                            val isMajor = i % 4 == 0
                            val tickLen = if (isMajor) majorLen else minorLen
                            val strokePx = if (isMajor) majorStroke else minorStroke
                            drawLine(
                                color = shadowColor,
                                start = Offset(rightX - tickLen, y + shadowOffset),
                                end = Offset(rightX, y + shadowOffset),
                                strokeWidth = strokePx + shadowPad,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = if (isMajor) majorColor else minorColor,
                                start = Offset(rightX - tickLen, y),
                                end = Offset(rightX, y),
                                strokeWidth = strokePx,
                                cap = StrokeCap.Round
                            )
                        }
                        stopYs.forEach { stopY ->
                            drawCircle(
                                color = shadowColor,
                                radius = stopShadowR,
                                center = Offset(stopX, stopY + shadowOffset * 0.5f)
                            )
                            drawCircle(
                                color = GekkaColors.AccentAmber,
                                radius = stopR,
                                center = Offset(stopX, stopY)
                            )
                        }
                    }
                }
        ) {
            val rightX = size.width
            val shadowOffset = 1.dp.toPx()
            val needleY = size.height * (1f - smoothFraction)
            drawLine(
                color = RULER_NEEDLE_SHADOW,
                start = Offset(0f, needleY + shadowOffset),
                end = Offset(rightX, needleY + shadowOffset),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = GekkaColors.AccentAmber,
                start = Offset(0f, needleY),
                end = Offset(rightX, needleY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

private val RULER_NEEDLE_SHADOW = Color.Black.copy(alpha = 0.75f)
