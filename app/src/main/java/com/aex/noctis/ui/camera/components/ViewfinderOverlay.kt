package com.aex.noctis.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aex.noctis.ui.theme.NoctisColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Smart directional gesture arbitrator for the live viewfinder:
 * - 2 fingers: smooth pinch-to-zoom (`onPinchZoom`) with zero tap/swipe false triggers.
 * - 1-finger tap: tap-to-focus & metering (`onTapFocus`).
 * - 1-finger vertical drag while focus reticle is active: live exposure EV adjustment (`onEvDragDeltaPx`).
 * - 1-finger vertical swipe (>64dp) when focus reticle is idle: flip Front/Back camera (`onVerticalSwipeFlip`).
 * - 1-finger horizontal swipe (>64dp, horizontal dominance): fast preset cycling (`onHorizontalSwipe`).
 */
internal suspend fun PointerInputScope.detectViewfinderGestures(
    isFocusReticleActive: () -> Boolean,
    onTapFocus: (Offset, IntSize) -> Unit,
    onPinchStart: () -> Unit,
    onPinchZoom: (Float) -> Unit,
    onPinchEnd: () -> Unit,
    onEvDragDeltaPx: (Float) -> Unit,
    onHorizontalSwipe: (Int) -> Unit,
    onVerticalSwipeFlip: () -> Unit
) {
    val swipeThresholdPx = 64.dp.toPx()
    val slopPx = viewConfiguration.touchSlop

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        val downPos = down.position
        var totalDx = 0f
        var totalDy = 0f
        var isPinching = false
        var isEvDragging = false
        var hasFiredSwipe = false
        var movedBeyondSlop = false

        while (true) {
            val event = awaitPointerEvent()
            val pressedChanges = event.changes.filter { it.pressed }

            if (pressedChanges.isEmpty()) {
                val consumedByChild = event.changes.any { it.isConsumed }
                if (isPinching) {
                    onPinchEnd()
                } else if (!consumedByChild && !movedBeyondSlop && !hasFiredSwipe && !isEvDragging) {
                    onTapFocus(downPos, size)
                }
                break
            }

            if (pressedChanges.size >= 2) {
                if (!isPinching) {
                    isPinching = true
                    movedBeyondSlop = true
                    onPinchStart()
                }
                val zoomChange = event.calculateZoom()
                if (zoomChange.isFinite() && abs(zoomChange - 1f) > 0.002f) {
                    onPinchZoom(zoomChange)
                }
                event.changes.forEach { if (it.positionChanged()) it.consume() }
                continue
            }

            if (isPinching) {
                event.changes.forEach { if (it.positionChanged()) it.consume() }
                continue
            }

            val change = pressedChanges.first()
            val delta = change.position - change.previousPosition
            totalDx += delta.x
            totalDy += delta.y

            if (!movedBeyondSlop && (abs(totalDx) > slopPx || abs(totalDy) > slopPx)) {
                movedBeyondSlop = true
            }

            if (movedBeyondSlop && !hasFiredSwipe) {
                val verticalDominant = abs(totalDy) > abs(totalDx) * 1.4f
                val horizontalDominant = abs(totalDx) > abs(totalDy) * 1.6f

                if (!isEvDragging && verticalDominant && isFocusReticleActive()) {
                    isEvDragging = true
                }

                if (isEvDragging) {
                    onEvDragDeltaPx(delta.y)
                    change.consume()
                } else if (horizontalDominant && abs(totalDx) >= swipeThresholdPx) {
                    hasFiredSwipe = true
                    onHorizontalSwipe(if (totalDx < 0f) 1 else -1)
                    change.consume()
                } else if (verticalDominant && abs(totalDy) >= swipeThresholdPx) {
                    hasFiredSwipe = true
                    onVerticalSwipeFlip()
                    change.consume()
                }
            }
        }
    }
}

/**
 * Seamless Zero-Pill framing aids & gesture HUD overlays inside the viewfinder container:
 * - Subtle 3x3 Rule-of-Thirds grid + live Horizon Level waterpass (optional).
 * - Focus reticle with side EV Sun readout when tapping or dragging exposure.
 * - Borderless live zoom readout (`2.4×`) during pinch gestures.
 * - Borderless editorial Look name flash on horizontal preset swipe.
 */
@Composable
fun ViewfinderHudOverlays(
    gridEnabled: Boolean,
    horizonTiltDegrees: Float?,
    focusIndicatorOffset: Offset?,
    exposureOffset: Int,
    evRange: IntRange,
    isPinchingZoom: Boolean,
    currentZoomRatio: Float,
    presetSwipeBannerName: String?,
    countdownSeconds: Int
) {
    val hudShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.88f),
            offset = Offset(0f, 2f),
            blurRadius = 10f
        )
    }
    val softVeil = remember {
        Brush.horizontalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.52f), Color.Transparent)
        )
    }

    if (gridEnabled) {
        RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
        if (horizonTiltDegrees != null) {
            HorizonLevelIndicator(
                tiltDeviationDegrees = horizonTiltDegrees,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    focusIndicatorOffset?.let { pt ->
        FocusEvReticle(
            point = pt,
            exposureOffset = exposureOffset,
            evRange = evRange
        )
    }

    AnimatedVisibility(
        visible = presetSwipeBannerName != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 24.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            presetSwipeBannerName?.let { name ->
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        shadow = hudShadow
                    ),
                    color = NoctisColors.AccentAmber,
                    modifier = Modifier
                        .background(softVeil)
                        .padding(horizontal = 24.dp, vertical = 6.dp)
                )
            }
        }
    }

    AnimatedVisibility(
        visible = isPinchingZoom,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 32.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Text(
                text = String.format(Locale.US, "%.1f×", currentZoomRatio),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    shadow = hudShadow
                ),
                color = NoctisColors.AccentAmber,
                modifier = Modifier
                    .background(softVeil)
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }
    }

    if (countdownSeconds > 0) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = countdownSeconds.toString(),
                style = MaterialTheme.typography.displayLarge.copy(shadow = hudShadow),
                color = NoctisColors.AccentAmber
            )
        }
    }
}

@Composable
private fun RuleOfThirdsGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 0.75.dp.toPx()
        val lineColor = Color.White.copy(alpha = 0.24f)
        val thirdW = size.width / 3f
        val thirdH = size.height / 3f

        drawLine(lineColor, Offset(thirdW, 0f), Offset(thirdW, size.height), stroke)
        drawLine(lineColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), stroke)
        drawLine(lineColor, Offset(0f, thirdH), Offset(size.width, thirdH), stroke)
        drawLine(lineColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), stroke)
    }
}

@Composable
private fun HorizonLevelIndicator(
    tiltDeviationDegrees: Float,
    modifier: Modifier = Modifier
) {
    val isLevel = abs(tiltDeviationDegrees) <= 1.2f
    val displayAngle = if (isLevel) 0f else -tiltDeviationDegrees

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val refGap = 36.dp.toPx()
        val refLen = 12.dp.toPx()
        val refStroke = 1.25.dp.toPx()
        val refColor = if (isLevel) NoctisColors.AccentAmber else Color.White.copy(alpha = 0.55f)

        drawLine(
            color = refColor,
            start = Offset(cx - refGap - refLen, cy),
            end = Offset(cx - refGap, cy),
            strokeWidth = refStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = refColor,
            start = Offset(cx + refGap, cy),
            end = Offset(cx + refGap + refLen, cy),
            strokeWidth = refStroke,
            cap = StrokeCap.Round
        )

        val barHalf = 28.dp.toPx()
        val barColor = if (isLevel) NoctisColors.AccentAmber else Color.White.copy(alpha = 0.85f)
        val barStroke = if (isLevel) 2.2.dp.toPx() else 1.5.dp.toPx()
        rotate(degrees = displayAngle, pivot = Offset(cx, cy)) {
            drawLine(
                color = barColor,
                start = Offset(cx - barHalf, cy),
                end = Offset(cx + barHalf, cy),
                strokeWidth = barStroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun FocusEvReticle(
    point: Offset,
    exposureOffset: Int,
    evRange: IntRange
) {
    val span = (evRange.last - evRange.first).coerceAtLeast(1)
    val evFraction = ((exposureOffset - evRange.first).toFloat() / span).coerceIn(0f, 1f)
    val evLabel = when {
        exposureOffset > 0 -> "+$exposureOffset"
        else -> exposureOffset.toString()
    }

    Row(
        modifier = Modifier.offset {
            val halfPx = 34.dp.toPx()
            IntOffset((point.x - halfPx).roundToInt(), (point.y - halfPx).roundToInt())
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .border(1.5.dp, NoctisColors.AccentAmber, CircleShape)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.WbSunny,
                contentDescription = null,
                tint = NoctisColors.AccentAmber,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Canvas(
                modifier = Modifier
                    .width(6.dp)
                    .height(42.dp)
            ) {
                val cx = size.width / 2f
                drawLine(
                    color = Color.White.copy(alpha = 0.4f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, size.height),
                    strokeWidth = 1.dp.toPx()
                )
                val dotY = size.height * (1f - evFraction)
                drawCircle(
                    color = NoctisColors.AccentAmber,
                    radius = 3.dp.toPx(),
                    center = Offset(cx, dotY)
                )
            }
            if (exposureOffset != 0) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = evLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = NoctisColors.AccentAmber
                )
            }
        }
    }
}
