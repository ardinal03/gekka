package com.aex.gekka.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.ui.camera.DeviceTiltTracker
import com.aex.gekka.R
import com.aex.gekka.ui.resources.GekkaStringMapper
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaHudFontFamily
import com.aex.gekka.ui.theme.rememberGekkaHaptics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Smart directional gesture arbitrator for the live viewfinder:
 * - 2 fingers: smooth pinch-to-zoom (`onPinchZoom`) with zero tap/swipe false triggers.
 * - 1-finger tap: tap-to-focus & metering (`onTapFocus`).
 * - 1-finger vertical drag while focus reticle is active: continuous 1:1 EV adjustment (`onEvDragDeltaPx`).
 * - 1-finger vertical swipe (>64dp) when focus reticle is idle: flip Front/Back camera (`onVerticalSwipeFlip`).
 * - 1-finger horizontal swipe (>64dp, horizontal dominance): fast preset cycling (`onHorizontalSwipe`).
 */
internal suspend fun PointerInputScope.detectViewfinderGestures(
    isFocusReticleActive: () -> Boolean,
    isOverlayOpen: () -> Boolean = { false },
    onSwipeDownDismissOverlay: () -> Unit = {},
    onTapFocus: (Offset, IntSize) -> Unit,
    onLongPressLock: (Offset, IntSize) -> Unit = { _, _ -> },
    onPinchStart: () -> Unit,
    onPinchZoom: (Float) -> Unit,
    onPinchEnd: () -> Unit,
    onEvDragStart: () -> Unit,
    onEvDragDeltaPx: (Float) -> Unit,
    onEvDragEnd: () -> Unit,
    onHorizontalSwipe: (Int) -> Unit,
    onVerticalSwipeFlip: () -> Unit
) {
    val swipeThresholdPx = 64.dp.toPx()
    val slopPx = viewConfiguration.touchSlop

    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val downPos = down.position
            var totalDx = 0f
            var totalDy = 0f
            var isPinching = false
            var isEvDragging = false
            var hasFiredSwipe = false
            var hasFiredLongPress = false
            var movedBeyondSlop = false
            var pointerReleased = false

            val longPressJob: Job = launch {
                delay(450L)
                if (!pointerReleased && !movedBeyondSlop && !isPinching && !isEvDragging && !hasFiredSwipe) {
                    hasFiredLongPress = true
                    onLongPressLock(downPos, size)
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val pressedChanges = event.changes.filter { it.pressed }

                    if (pressedChanges.isEmpty()) {
                        pointerReleased = true
                        longPressJob.cancel()
                        val consumedByChild = event.changes.any { it.isConsumed }
                        if (isPinching) {
                            onPinchEnd()
                        } else if (isEvDragging) {
                            onEvDragEnd()
                        } else if (!consumedByChild && !movedBeyondSlop && !hasFiredSwipe && !hasFiredLongPress) {
                            onTapFocus(downPos, size)
                        }
                        break
                    }

                    if (pressedChanges.size >= 2) {
                        longPressJob.cancel()
                        if (isOverlayOpen()) {
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        }
                        if (isEvDragging) {
                            isEvDragging = false
                            onEvDragEnd()
                        }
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
                        longPressJob.cancel()
                    }

                    if (movedBeyondSlop && !hasFiredSwipe) {
                        val verticalDominant = abs(totalDy) > abs(totalDx) * 1.35f
                        val horizontalDominant = abs(totalDx) > abs(totalDy) * 1.6f

                        if (isOverlayOpen()) {
                            if (verticalDominant && totalDy >= swipeThresholdPx) {
                                hasFiredSwipe = true
                                onSwipeDownDismissOverlay()
                                change.consume()
                            }
                            continue
                        }

                        if (!isEvDragging && verticalDominant && isFocusReticleActive()) {
                            isEvDragging = true
                            onEvDragStart()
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
            } finally {
                longPressJob.cancel()
            }
        }
    }
}

/**
 * 100% Background-Free Floating Viewfinder HUDs:
 * - Subtle 3x3 Rule-of-Thirds grid + live Horizon Level waterpass (optional).
 * - Critically-damped (zero-bounce) Leica focus reticle + continuous 1:1 vertical EV rail with
 *   smart left/right edge-flip and rotating Sun thumb.
 * - Pure floating Warm Amber pinch zoom (`2.4×`) & horizontal preset swipe banner with soft shadows.
 */
@Composable
fun ViewfinderHudOverlays(
    gridEnabled: Boolean,
    isHostResumed: Boolean,
    focusIndicatorOffset: Offset?,
    focusTapSeq: Long,
    isAeAfLocked: Boolean = false,
    isDraggingEv: Boolean,
    continuousEvFraction: Float?,
    exposureOffset: Int,
    baselineExposureOffset: Int,
    evRange: IntRange,
    isPinchingZoom: Boolean,
    currentZoomRatio: Float,
    presetSwipeBannerName: String?,
    presetSwipeTagline: String,
    topBannerInsetDp: androidx.compose.ui.unit.Dp,
    bottomHudInsetDp: androidx.compose.ui.unit.Dp = 0.dp,
    countdownSeconds: Int
) {
    val hudShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.94f),
            offset = Offset(0f, 2f),
            blurRadius = 11f
        )
    }

    AnimatedVisibility(
        visible = gridEnabled,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(180)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
            HorizonLevelHost(
                isHostResumed = isHostResumed,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    // Preserve last point during graceful 260ms fade-out
    var lastFocusPoint by remember { mutableStateOf<Offset?>(null) }
    if (focusIndicatorOffset != null) {
        lastFocusPoint = focusIndicatorOffset
    }

    AnimatedVisibility(
        visible = focusIndicatorOffset != null,
        enter = fadeIn(tween(110)),
        exit = fadeOut(tween(260)),
        modifier = Modifier.fillMaxSize()
    ) {
        lastFocusPoint?.let { pt ->
            FocusEvReticle(
                point = pt,
                focusTapSeq = focusTapSeq,
                isAeAfLocked = isAeAfLocked,
                isDraggingEv = isDraggingEv,
                continuousEvFraction = continuousEvFraction,
                exposureOffset = exposureOffset,
                baselineExposureOffset = baselineExposureOffset,
                evRange = evRange,
                textShadow = hudShadow
            )
        }
    }

    AnimatedVisibility(
        visible = presetSwipeBannerName != null,
        enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f)),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topBannerInsetDp, start = 36.dp, end = 36.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            presetSwipeBannerName?.let { name ->
                val (swipeTitle, swipeSub) = GekkaStringMapper.splitTagline(presetSwipeTagline)
                val swipeDesc = swipeSub.ifEmpty { swipeTitle }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            shadow = hudShadow
                        ),
                        color = GekkaColors.AccentAmber,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (swipeDesc.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = swipeDesc,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                shadow = hudShadow
                            ),
                            color = GekkaColors.TextPrimary.copy(alpha = 0.88f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = isPinchingZoom,
        enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.75f, stiffness = 500f)),
        exit = fadeOut(tween(140)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomHudInsetDp + 24.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = String.format(Locale.US, "%.1f×", currentZoomRatio),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = GekkaHudFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        shadow = hudShadow
                    ),
                    color = GekkaColors.AccentAmber,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                )
                Text(
                    text = stringResource(GekkaStringMapper.zoomRoleRes(currentZoomRatio)),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        shadow = hudShadow
                    ),
                    color = GekkaColors.TextPrimary.copy(alpha = 0.88f),
                    maxLines = 1
                )
            }
        }
    }

    if (countdownSeconds > 0) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = countdownSeconds.toString(),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontFeatureSettings = "tnum",
                    shadow = hudShadow
                ),
                color = GekkaColors.AccentAmber
            )
        }
    }
}

@Composable
private fun RuleOfThirdsGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val backingStroke = 1.3.dp.toPx()
        val lineStroke = 0.6.dp.toPx()
        val backingColor = Color.Black.copy(alpha = 0.16f)
        val lineColor = Color.White.copy(alpha = 0.34f)
        val thirdW = size.width / 3f
        val thirdH = size.height / 3f

        fun drawDualLine(start: Offset, end: Offset) {
            drawLine(backingColor, start, end, backingStroke)
            drawLine(lineColor, start, end, lineStroke)
        }

        drawDualLine(Offset(thirdW, 0f), Offset(thirdW, size.height))
        drawDualLine(Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height))
        drawDualLine(Offset(0f, thirdH), Offset(size.width, thirdH))
        drawDualLine(Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f))
    }
}

@Composable
private fun HorizonLevelHost(
    isHostResumed: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val gekkaHaptics = rememberGekkaHaptics()
    var horizonTiltDegrees by remember { mutableStateOf<Float?>(null) }
    var wasHorizonLevel by remember { mutableStateOf(false) }

    DisposableEffect(context, isHostResumed) {
        if (!isHostResumed) {
            horizonTiltDegrees = null
            wasHorizonLevel = false
            return@DisposableEffect onDispose { }
        }
        val tiltTracker = DeviceTiltTracker(context) { deg ->
            horizonTiltDegrees = deg
            val absDeg = deg?.let { abs(it) }
            val nowLevel = when {
                absDeg == null -> false
                wasHorizonLevel -> absDeg <= 1.4f
                else -> absDeg <= 1.0f
            }
            if (nowLevel && !wasHorizonLevel) {
                gekkaHaptics.horizonSnap()
            }
            wasHorizonLevel = nowLevel
        }
        tiltTracker.start()
        onDispose { tiltTracker.stop() }
    }

    val tilt = horizonTiltDegrees
    val showInstrument = tilt != null && abs(tilt) <= 22f
    var lastValidTilt by remember { mutableFloatStateOf(0f) }
    if (tilt != null) {
        lastValidTilt = tilt
    }

    AnimatedVisibility(
        visible = showInstrument,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(220)),
        modifier = modifier
    ) {
        HorizonLevelIndicator(
            tiltDeviationDegrees = lastValidTilt,
            isLevelLocked = wasHorizonLevel,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Leica SL3 / Hasselblad X2D Open-Center Optical Virtual Horizon:
 * - Leaves the central `48dp` optical aperture unobstructed so the horizon never cuts across
 *   the subject's face or focal point.
 * - Twin oil-damped `1dp` razor arms pivot smoothly around center between fixed outer index ticks,
 *   locking flush in Warm Amber (`#E5A93B`) when level and fading cleanly away past `±22°`.
 */
@Composable
private fun HorizonLevelIndicator(
    tiltDeviationDegrees: Float,
    isLevelLocked: Boolean,
    modifier: Modifier = Modifier
) {
    val targetAngle = if (isLevelLocked) 0f else -tiltDeviationDegrees
    val smoothAngle by animateFloatAsState(
        targetValue = targetAngle,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 240f),
        label = "optical_horizon_angle"
    )
    val armColor by animateColorAsState(
        targetValue = if (isLevelLocked) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.88f),
        animationSpec = tween(160),
        label = "optical_horizon_arm_color"
    )
    val indexColor by animateColorAsState(
        targetValue = if (isLevelLocked) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.56f),
        animationSpec = tween(160),
        label = "optical_horizon_index_color"
    )
    val armStrokeDp by animateDpAsState(
        targetValue = if (isLevelLocked) 1.5.dp else 1.1.dp,
        animationSpec = tween(160),
        label = "optical_horizon_stroke"
    )

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val centerApertureHalf = 24.dp.toPx()
        val armOuter = 72.dp.toPx()
        val indexInner = 78.dp.toPx()
        val indexOuter = 88.dp.toPx()
        val armStroke = armStrokeDp.toPx()
        val indexStroke = 1.0.dp.toPx()
        val shadowColor = Color.Black.copy(alpha = 0.36f)
        val shadowPad = 1.1.dp.toPx()

        fun drawOpticalSegment(start: Offset, end: Offset, color: Color, strokeWidth: Float) {
            drawLine(
                color = shadowColor,
                start = start,
                end = end,
                strokeWidth = strokeWidth + shadowPad,
                cap = StrokeCap.Butt
            )
            drawLine(
                color = color,
                start = start,
                end = end,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Butt
            )
        }

        // Fixed outer horizontal reference index ticks (`—` on far left & right)
        drawOpticalSegment(
            start = Offset(cx - indexOuter, cy),
            end = Offset(cx - indexInner, cy),
            color = indexColor,
            strokeWidth = indexStroke
        )
        drawOpticalSegment(
            start = Offset(cx + indexInner, cy),
            end = Offset(cx + indexOuter, cy),
            color = indexColor,
            strokeWidth = indexStroke
        )

        // Oil-damped rotating left & right horizon arms flanking the open 48dp center aperture
        rotate(degrees = smoothAngle, pivot = Offset(cx, cy)) {
            drawOpticalSegment(
                start = Offset(cx - armOuter, cy),
                end = Offset(cx - centerApertureHalf, cy),
                color = armColor,
                strokeWidth = armStroke
            )
            drawOpticalSegment(
                start = Offset(cx + centerApertureHalf, cy),
                end = Offset(cx + armOuter, cy),
                color = armColor,
                strokeWidth = armStroke
            )
        }
    }
}

@Composable
private fun FocusEvReticle(
    point: Offset,
    focusTapSeq: Long,
    isAeAfLocked: Boolean,
    isDraggingEv: Boolean,
    continuousEvFraction: Float?,
    exposureOffset: Int,
    baselineExposureOffset: Int,
    evRange: IntRange,
    textShadow: Shadow
) {
    // Crisp zero-bounce optical focus settle (ONLY fires on new tap-to-focus, NEVER on EV drag!)
    val lockScale = remember { Animatable(1.0f) }
    LaunchedEffect(focusTapSeq) {
        if (focusTapSeq > 0L) {
            lockScale.snapTo(1.22f)
            lockScale.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
            )
        }
    }

    val relativeEv = exposureOffset - baselineExposureOffset
    val ringAlpha by animateFloatAsState(
        targetValue = if (isDraggingEv) 0.58f else 1.0f,
        animationSpec = tween(140),
        label = "focus_ring_alpha"
    )
    val trackAlpha by animateFloatAsState(
        targetValue = if (isDraggingEv || relativeEv != 0) 0.95f else 0.55f,
        animationSpec = tween(140),
        label = "ev_track_alpha"
    )

    val span = (evRange.last - evRange.first).coerceAtLeast(1)
    val discreteFraction = ((exposureOffset - evRange.first).toFloat() / span).coerceIn(0f, 1f)
    val evFraction = (continuousEvFraction ?: discreteFraction).coerceIn(0f, 1f)
    val zeroFraction = ((baselineExposureOffset - evRange.first).toFloat() / span).coerceIn(0f, 1f)
    val evLabel = if (relativeEv > 0) "+$relativeEv" else relativeEv.toString()

    val density = LocalDensity.current
    val ringSizeDp = 64.dp
    val evColWidthDp = 36.dp
    val gapDp = 10.dp

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxWpx = with(density) { maxWidth.toPx() }
        val maxHpx = with(density) { maxHeight.toPx() }
        val ringSizePx = with(density) { ringSizeDp.toPx() }
        val ringHalfPx = ringSizePx / 2f
        val evColWidthPx = with(density) { evColWidthDp.toPx() }
        val gapPx = with(density) { gapDp.toPx() }
        val evRailHalfPx = with(density) { 38.dp.toPx() }

        // Focus ring is anchored independently at EXACT (ringX, ringY) so EV label/drag NEVER moves it by 1px!
        val ringX = (point.x - ringHalfPx).coerceIn(8f, (maxWpx - ringSizePx - 8f).coerceAtLeast(8f))
        val ringY = (point.y - ringHalfPx).coerceIn(8f, (maxHpx - ringSizePx - 8f).coerceAtLeast(8f))
        val ringCenterY = ringY + ringHalfPx

        val placeEvOnLeft = (ringX + ringSizePx + gapPx + evColWidthPx) > (maxWpx - with(density) { 44.dp.toPx() })
        val evX = if (placeEvOnLeft) {
            (ringX - gapPx - evColWidthPx).coerceAtLeast(6f)
        } else {
            (ringX + ringSizePx + gapPx).coerceAtMost((maxWpx - evColWidthPx - 6f).coerceAtLeast(6f))
        }
        val evY = (ringCenterY - evRailHalfPx).coerceIn(8f, (maxHpx - with(density) { 98.dp.toPx() }).coerceAtLeast(8f))

        // 1. Immovable Focus Ring
        Canvas(
            modifier = Modifier
                .offset { IntOffset(ringX.roundToInt(), ringY.roundToInt()) }
                .size(ringSizeDp)
                .graphicsLayer {
                    scaleX = lockScale.value
                    scaleY = lockScale.value
                    alpha = ringAlpha
                }
        ) {
            val radius = size.minDimension / 2f - 2.dp.toPx()
            val cx = size.width / 2f
            val cy = size.height / 2f
            val center = Offset(cx, cy)
            val tickLen = 4.dp.toPx()

            drawCircle(
                color = Color.Black.copy(alpha = 0.45f),
                radius = radius,
                center = center + Offset(0f, 1.dp.toPx()),
                style = Stroke(width = 2.4.dp.toPx())
            )
            drawCircle(
                color = GekkaColors.AccentAmber,
                radius = radius,
                center = center,
                style = Stroke(width = if (isAeAfLocked) 1.9.dp.toPx() else 1.4.dp.toPx())
            )
            val tickStroke = 1.2.dp.toPx()
            drawLine(GekkaColors.AccentAmber, Offset(cx, cy - radius), Offset(cx, cy - radius + tickLen), tickStroke)
            drawLine(GekkaColors.AccentAmber, Offset(cx, cy + radius), Offset(cx, cy + radius - tickLen), tickStroke)
            drawLine(GekkaColors.AccentAmber, Offset(cx - radius, cy), Offset(cx - radius + tickLen, cy), tickStroke)
            drawLine(GekkaColors.AccentAmber, Offset(cx + radius, cy), Offset(cx + radius - tickLen, cy), tickStroke)
        }

        if (isAeAfLocked) {
            val labelWidthDp = 88.dp
            val labelWpx = with(density) { labelWidthDp.toPx() }
            val labelHpx = with(density) { 18.dp.toPx() }
            val labelX = (ringX + ringHalfPx - labelWpx / 2f)
                .coerceIn(6f, (maxWpx - labelWpx - 6f).coerceAtLeast(6f))
            val placeBelow = ringY < labelHpx + with(density) { 12.dp.toPx() }
            val labelY = if (placeBelow) {
                ringY + ringSizePx + with(density) { 6.dp.toPx() }
            } else {
                ringY - labelHpx - with(density) { 6.dp.toPx() }
            }
            Text(
                text = stringResource(R.string.hud_ae_af_locked),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = GekkaHudFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    shadow = textShadow
                ),
                color = GekkaColors.AccentAmber,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .offset { IntOffset(labelX.roundToInt(), labelY.roundToInt()) }
                    .width(labelWidthDp)
            )
        }

        // 2. Independent Fixed-Footprint Vertical EV Rail
        VerticalEvSliderColumn(
            evFraction = evFraction,
            zeroFraction = zeroFraction,
            evLabel = evLabel,
            showLabel = isDraggingEv || relativeEv != 0,
            trackAlpha = trackAlpha,
            textShadow = textShadow,
            modifier = Modifier
                .offset { IntOffset(evX.roundToInt(), evY.roundToInt()) }
                .width(evColWidthDp)
        )
    }
}

@Composable
private fun VerticalEvSliderColumn(
    evFraction: Float,
    zeroFraction: Float,
    evLabel: String,
    showLabel: Boolean,
    trackAlpha: Float,
    textShadow: Shadow,
    modifier: Modifier = Modifier
) {
    val railHeight = 76.dp
    val sunSize = 16.dp
    val sunRotation = (evFraction - 0.5f) * 180f

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(railHeight),
            contentAlignment = Alignment.TopCenter
        ) {
            // Split rail with daylight shadow + active Warm Amber fill from 0 to current EV
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = trackAlpha }
            ) {
                val cx = size.width / 2f
                val padY = 8.dp.toPx()
                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                val thumbY = padY + usableH * (1f - evFraction)
                val zeroY = padY + usableH * (1f - zeroFraction)
                val sunGap = 10.dp.toPx()

                // Upper rail segment above sun thumb
                if (thumbY - sunGap > padY) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.50f),
                        start = Offset(cx, padY),
                        end = Offset(cx, thumbY - sunGap),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.55f),
                        start = Offset(cx, padY),
                        end = Offset(cx, thumbY - sunGap),
                        strokeWidth = 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                // Lower rail segment below sun thumb
                if (thumbY + sunGap < size.height - padY) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.50f),
                        start = Offset(cx, thumbY + sunGap),
                        end = Offset(cx, size.height - padY),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.55f),
                        start = Offset(cx, thumbY + sunGap),
                        end = Offset(cx, size.height - padY),
                        strokeWidth = 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                // Subtle center 0-EV reference tick when away from sun
                if (abs(thumbY - zeroY) > sunGap + 2.dp.toPx()) {
                    drawLine(
                        color = GekkaColors.AccentAmber.copy(alpha = 0.75f),
                        start = Offset(cx - 3.dp.toPx(), zeroY),
                        end = Offset(cx + 3.dp.toPx(), zeroY),
                        strokeWidth = 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Sliding & rotating Sun icon riding 1:1 with user's finger
            Icon(
                imageVector = Icons.Outlined.WbSunny,
                contentDescription = null,
                tint = GekkaColors.AccentAmber,
                modifier = Modifier
                    .offset {
                        val padY = 8.dp.toPx()
                        val usableH = (railHeight.toPx() - padY * 2f).coerceAtLeast(1f)
                        val centerY = padY + usableH * (1f - evFraction)
                        IntOffset(0, (centerY - sunSize.toPx() / 2f).roundToInt())
                    }
                    .size(sunSize)
                    .rotate(sunRotation)
            )
        }

        // Fixed-height 18dp label slot (alpha toggle prevents any height jump)
        Box(
            modifier = Modifier
                .height(18.dp)
                .graphicsLayer { alpha = if (showLabel) 1f else 0f },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = evLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = GekkaHudFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                    shadow = textShadow
                ),
                color = GekkaColors.AccentAmber,
                maxLines = 1
            )
        }
    }
}
