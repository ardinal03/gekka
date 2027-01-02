package com.aex.gekka.ui.editor.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.preset.SignatureFrameLayout
import com.aex.gekka.ui.theme.GekkaColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * Full-size interactive Editor Photo Canvas:
 * - At `1×`: 1-finger hold (`140ms`) or horizontal drag engages live 120Hz split-wipe between
 *   **ASLI (left)** and **EDIT (right)** with continuous Signature Frame support.
 * - 2-finger pinch (`1×–4×`) & double-tap (`1× ↔ 2.2×`, spring 120Hz) zoom cleanly without
 *   triggering split-wipe; 1-finger drag pans while zoomed; Back resets zoom smoothly to `1×`.
 */
@Composable
fun EditorPhotoCanvas(
    originalBitmap: Bitmap?,
    gradedBitmap: Bitmap?,
    isLoading: Boolean,
    loadFailed: Boolean,
    isComparingOriginal: Boolean,
    onCompareChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    signatureFrame: SignatureFrameConfig = SignatureFrameConfig(enabled = false),
    allowSplitCompare: Boolean = true,
    showAlignmentGrid: Boolean = false,
    zoomResetTrigger: Int = 0,
    onZoomStateChanged: (Boolean) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val displayGraded = gradedBitmap ?: originalBitmap

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var splitXPx by remember { mutableFloatStateOf(0f) }
    val scaleAnim = remember { Animatable(1f) }
    val offsetXAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(0f) }
    val zoomSpring = remember { spring<Float>(dampingRatio = 0.86f, stiffness = 480f) }

    val latestOnCompareChange by rememberUpdatedState(onCompareChange)
    val latestOnZoomStateChanged by rememberUpdatedState(onZoomStateChanged)
    val latestAllowSplitCompareState = rememberUpdatedState(allowSplitCompare)

    val badgeShadow = remember {
        Shadow(color = Color.Black.copy(alpha = 0.92f), offset = Offset(0f, 1.5f), blurRadius = 8f)
    }

    LaunchedEffect(zoomResetTrigger) {
        if (zoomResetTrigger > 0 && scaleAnim.targetValue > 1.02f) {
            launch { scaleAnim.animateTo(1f, zoomSpring) }
            launch { offsetXAnim.animateTo(0f, zoomSpring) }
            launch { offsetYAnim.animateTo(0f, zoomSpring) }
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { scaleAnim.targetValue > 1.02f }
            .distinctUntilChanged()
            .collect { zoomed ->
                if (zoomed) latestOnCompareChange(false)
                latestOnZoomStateChanged(zoomed)
            }
    }

    // Compute exact fitted photo bounds inside container for clean clamped divider & labels
    val photoRect = remember(containerSize, displayGraded?.width, displayGraded?.height) {
        val cw = containerSize.width.toFloat()
        val ch = containerSize.height.toFloat()
        val bw = displayGraded?.width?.toFloat() ?: 0f
        val bh = displayGraded?.height?.toFloat() ?: 0f
        if (cw <= 0f || ch <= 0f || bw <= 0f || bh <= 0f) {
            null
        } else {
            val bmpAspect = bw / bh
            val boxAspect = cw / ch
            val fitW = if (bmpAspect > boxAspect) cw else ch * bmpAspect
            val fitH = if (bmpAspect > boxAspect) cw / bmpAspect else ch
            val left = (cw - fitW) / 2f
            val top = (ch - fitH) / 2f
            FittedPhotoBounds(left = left, top = top, right = left + fitW, bottom = top + fitH)
        }
    }
    val latestPhotoRect by rememberUpdatedState(photoRect)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(originalBitmap != null) {
                if (originalBitmap == null) return@pointerInput
                detectTapGestures(
                    onDoubleTap = { tap ->
                        latestOnCompareChange(false)
                        if (scaleAnim.targetValue > 1.05f) {
                            scope.launch {
                                launch { scaleAnim.animateTo(1f, zoomSpring) }
                                launch { offsetXAnim.animateTo(0f, zoomSpring) }
                                launch { offsetYAnim.animateTo(0f, zoomSpring) }
                            }
                        } else {
                            val nextScale = 2.2f
                            val cx = containerSize.width / 2f
                            val cy = containerSize.height / 2f
                            val maxX = ((containerSize.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                            val maxY = ((containerSize.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                            val targetX = ((cx - tap.x) * (nextScale - 1f)).coerceIn(-maxX, maxX)
                            val targetY = ((cy - tap.y) * (nextScale - 1f)).coerceIn(-maxY, maxY)
                            scope.launch {
                                launch { scaleAnim.animateTo(nextScale, zoomSpring) }
                                launch { offsetXAnim.animateTo(targetX, zoomSpring) }
                                launch { offsetYAnim.animateTo(targetY, zoomSpring) }
                            }
                        }
                    }
                )
            }
            .pointerInput(originalBitmap) {
                if (originalBitmap == null) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var gestureScale = scaleAnim.value
                    var gestureOffsetX = offsetXAnim.value
                    var gestureOffsetY = offsetYAnim.value
                    var splitActive = false
                    var zoomOrPanActive = gestureScale > 1.02f
                    var panMovedPastSlop = false
                    val downPos = down.position
                    var holdJob: Job? = null

                    if (!zoomOrPanActive && latestAllowSplitCompareState.value) {
                        holdJob = scope.launch {
                            delay(SPLIT_HOLD_DELAY_MS.milliseconds)
                            if (!zoomOrPanActive && !splitActive && latestAllowSplitCompareState.value) {
                                val bounds = latestPhotoRect
                                val lo = bounds?.left ?: 0f
                                val hi = bounds?.right ?: size.width.toFloat().coerceAtLeast(1f)
                                splitXPx = downPos.x.coerceIn(lo, hi)
                                splitActive = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnCompareChange(true)
                            }
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) break

                            if (pressed >= 2 || zoomOrPanActive) {
                                holdJob?.cancel()
                                holdJob = null
                                if (splitActive) {
                                    splitActive = false
                                    latestOnCompareChange(false)
                                }
                                zoomOrPanActive = true
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (pressed == 1 && !panMovedPastSlop) {
                                    val p = event.changes.first { it.pressed }.position
                                    if (abs(p.x - downPos.x) > touchSlop || abs(p.y - downPos.y) > touchSlop) {
                                        panMovedPastSlop = true
                                    }
                                }
                                if (pressed >= 2 || panMovedPastSlop) {
                                    val nextScale = (gestureScale * zoomChange).coerceIn(1f, 4f)
                                    if (nextScale <= 1.01f) {
                                        gestureScale = 1f
                                        gestureOffsetX = 0f
                                        gestureOffsetY = 0f
                                    } else {
                                        val maxX = ((containerSize.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                        val maxY = ((containerSize.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                        gestureScale = nextScale
                                        gestureOffsetX = (gestureOffsetX + panChange.x).coerceIn(-maxX, maxX)
                                        gestureOffsetY = (gestureOffsetY + panChange.y).coerceIn(-maxY, maxY)
                                    }
                                    val snapS = gestureScale
                                    val snapX = gestureOffsetX
                                    val snapY = gestureOffsetY
                                    scope.launch {
                                        scaleAnim.snapTo(snapS)
                                        offsetXAnim.snapTo(snapX)
                                        offsetYAnim.snapTo(snapY)
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            } else {
                                val activePointer = event.changes.first { it.pressed }
                                if (!splitActive && latestAllowSplitCompareState.value) {
                                    val dx = abs(activePointer.position.x - downPos.x)
                                    val dy = abs(activePointer.position.y - downPos.y)
                                    if (dx > touchSlop && dx >= dy) {
                                        holdJob?.cancel()
                                        holdJob = null
                                        splitActive = true
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnCompareChange(true)
                                    }
                                }
                                if (splitActive) {
                                    val curBounds = latestPhotoRect
                                    val lo = curBounds?.left ?: 0f
                                    val hi = curBounds?.right ?: size.width.toFloat().coerceAtLeast(1f)
                                    splitXPx = activePointer.position.x.coerceIn(lo, hi)
                                    activePointer.consume()
                                }
                            }
                        }
                    } finally {
                        holdJob?.cancel()
                        if (splitActive) {
                            latestOnCompareChange(false)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoading -> {
                CircularProgressIndicator(
                    color = GekkaColors.AccentAmber,
                    strokeWidth = 2.dp
                )
            }
            loadFailed || displayGraded == null -> {
                Text(
                    text = stringResource(
                        if (loadFailed) R.string.editor_load_failed else R.string.editor_loading_photo
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GekkaColors.TextSecondary
                )
            }
            else -> {
                val safeGraded = displayGraded.takeUnless { it.isRecycled }
                val safeOriginal = originalBitmap?.takeUnless { it.isRecycled }
                if (safeGraded == null) {
                    Text(
                        text = stringResource(R.string.editor_loading_photo),
                        style = MaterialTheme.typography.bodyMedium,
                        color = GekkaColors.TextSecondary
                    )
                    return@Box
                }
                val gradedImg = remember(safeGraded) { safeGraded.asImageBitmap() }
                val originalImg = remember(safeOriginal) { safeOriginal?.asImageBitmap() }

                val isFramedOutput = safeOriginal != null &&
                    signatureFrame.enabled &&
                    (safeGraded.width != safeOriginal.width || safeGraded.height != safeOriginal.height)
                val frameLayout = remember(
                    isFramedOutput,
                    safeOriginal?.width,
                    safeOriginal?.height,
                    signatureFrame
                ) {
                    if (isFramedOutput) {
                        SignatureFrameLayout.compute(
                            photoWidth = safeOriginal.width,
                            photoHeight = safeOriginal.height,
                            config = signatureFrame,
                            deviceMarketingName = "",
                            presetName = ""
                        )
                    } else {
                        null
                    }
                }
                val innerPhotoRect = remember(photoRect, frameLayout, safeOriginal?.width, safeOriginal?.height) {
                    if (photoRect != null && frameLayout != null && safeOriginal != null && frameLayout.outputWidth > 0) {
                        val scale = (photoRect.right - photoRect.left) / frameLayout.outputWidth.toFloat()
                        val l = photoRect.left + frameLayout.photoOffsetX * scale
                        val t = photoRect.top + frameLayout.photoOffsetY * scale
                        FittedPhotoBounds(
                            left = l,
                            top = t,
                            right = l + safeOriginal.width * scale,
                            bottom = t + safeOriginal.height * scale
                        )
                    } else {
                        photoRect
                    }
                }

                // GPU-accelerated zoom/pan layer wrapping the photo (+ continuous Signature Frame)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scaleAnim.value
                            scaleY = scaleAnim.value
                            translationX = offsetXAnim.value
                            translationY = offsetYAnim.value
                        }
                ) {
                    // Base layer: Edited (Graded) — full when idle, visible on RIGHT of splitXPx during touch
                    Image(
                        bitmap = gradedImg,
                        contentDescription = stringResource(R.string.cd_gallery),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top layer: Original (Asli) aligned pixel-for-pixel to the inner photo rect so the
                    // Signature Frame stays 100% continuous around BOTH ASLI (left) and EDIT (right).
                    if (isComparingOriginal && originalImg != null) {
                        if (frameLayout != null && innerPhotoRect != null) {
                            val innerW = with(density) { (innerPhotoRect.right - innerPhotoRect.left).toDp() }
                            val innerH = with(density) { (innerPhotoRect.bottom - innerPhotoRect.top).toDp() }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithContent {
                                        clipRect(
                                            left = innerPhotoRect.left.coerceIn(0f, size.width),
                                            top = innerPhotoRect.top.coerceIn(0f, size.height),
                                            right = splitXPx.coerceIn(innerPhotoRect.left, innerPhotoRect.right),
                                            bottom = innerPhotoRect.bottom.coerceIn(0f, size.height)
                                        ) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                            ) {
                                Image(
                                    bitmap = originalImg,
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .offset {
                                            IntOffset(
                                                innerPhotoRect.left.roundToInt(),
                                                innerPhotoRect.top.roundToInt()
                                            )
                                        }
                                        .size(width = innerW, height = innerH)
                                )
                            }
                        } else {
                            Image(
                                bitmap = originalImg,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithContent {
                                        clipRect(
                                            left = 0f,
                                            top = 0f,
                                            right = splitXPx.coerceIn(0f, size.width),
                                            bottom = size.height
                                        ) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                            )
                        }
                    }
                }

                // Razor Leica vertical split divider + grip handle strictly bounded to inner photo area
                if (isComparingOriginal) {
                    val topY = innerPhotoRect?.top ?: 0f
                    val bottomY = innerPhotoRect?.bottom ?: containerSize.height.toFloat()
                    val leftEdge = innerPhotoRect?.left ?: 0f
                    val rightEdge = innerPhotoRect?.right ?: containerSize.width.toFloat()

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val x = splitXPx.coerceIn(leftEdge, rightEdge)
                        val lineW = 1.dp.toPx()
                        val shadowW = 3.dp.toPx()

                        drawLine(
                            color = Color.Black.copy(alpha = 0.42f),
                            start = Offset(x, topY),
                            end = Offset(x, bottomY),
                            strokeWidth = shadowW
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.92f),
                            start = Offset(x, topY),
                            end = Offset(x, bottomY),
                            strokeWidth = lineW
                        )

                        val pillW = 3.5.dp.toPx()
                        val pillH = 30.dp.toPx()
                        val midY = (topY + bottomY) / 2f
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.45f),
                            topLeft = Offset(x - pillW / 2f - 1.dp.toPx(), midY - pillH / 2f - 1.dp.toPx()),
                            size = Size(pillW + 2.dp.toPx(), pillH + 2.dp.toPx()),
                            cornerRadius = CornerRadius(pillW, pillW)
                        )
                        drawRoundRect(
                            color = GekkaColors.AccentAmber,
                            topLeft = Offset(x - pillW / 2f, midY - pillH / 2f),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(pillW, pillW)
                        )
                    }

                    // Floating zero-background ASLI (left) & EDIT (right) labels cleanly inside top of photo
                    val labelClearancePx = with(density) { 64.dp.toPx() }
                    val labelGapPx = with(density) { 10.dp.toPx() }
                    val labelTopPx = (topY + with(density) { 12.dp.toPx() })
                        .coerceAtLeast(with(density) { 10.dp.toPx() })
                        .roundToInt()
                    val showOriginalBadge by remember(leftEdge, rightEdge, labelClearancePx) {
                        androidx.compose.runtime.derivedStateOf {
                            splitXPx.coerceIn(leftEdge, rightEdge) - leftEdge >= labelClearancePx
                        }
                    }
                    val showEditedBadge by remember(leftEdge, rightEdge, labelClearancePx) {
                        androidx.compose.runtime.derivedStateOf {
                            rightEdge - splitXPx.coerceIn(leftEdge, rightEdge) >= labelClearancePx
                        }
                    }

                    if (showOriginalBadge) {
                        Text(
                            text = stringResource(R.string.editor_badge_original),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                shadow = badgeShadow
                            ),
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset {
                                    val x = splitXPx.coerceIn(leftEdge, rightEdge)
                                    IntOffset(
                                        x = (x - labelClearancePx).roundToInt().coerceAtLeast(leftEdge.roundToInt() + 12),
                                        y = labelTopPx
                                    )
                                }
                                .padding(horizontal = 4.dp)
                        )
                    }

                    if (showEditedBadge) {
                        Text(
                            text = stringResource(R.string.editor_badge_edited),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                shadow = badgeShadow
                            ),
                            color = GekkaColors.AccentAmber,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset {
                                    val x = splitXPx.coerceIn(leftEdge, rightEdge)
                                    IntOffset(
                                        x = (x + labelGapPx).roundToInt(),
                                        y = labelTopPx
                                    )
                                }
                                .padding(horizontal = 4.dp)
                        )
                    }
                }
                // Subtle 3x3 alignment grid overlay strictly over inner photo area while dragging Straighten
                val gridBounds = innerPhotoRect ?: photoRect
                if (showAlignmentGrid && gridBounds != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val left = gridBounds.left
                        val top = gridBounds.top
                        val w = (gridBounds.right - gridBounds.left).coerceAtLeast(1f)
                        val h = (gridBounds.bottom - gridBounds.top).coerceAtLeast(1f)
                        val lineStroke = 0.8.dp.toPx()
                        val backingStroke = 1.6.dp.toPx()
                        val backing = Color.Black.copy(alpha = 0.28f)
                        val fg = Color.White.copy(alpha = 0.56f)
                        for (i in 1..2) {
                            val vx = left + w * (i / 3f)
                            val hy = top + h * (i / 3f)
                            drawLine(backing, Offset(vx, top), Offset(vx, top + h), backingStroke)
                            drawLine(fg, Offset(vx, top), Offset(vx, top + h), lineStroke)
                            drawLine(backing, Offset(left, hy), Offset(left + w, hy), backingStroke)
                            drawLine(fg, Offset(left, hy), Offset(left + w, hy), lineStroke)
                        }
                    }
                }
            }
        }
    }
}

private const val SPLIT_HOLD_DELAY_MS = 140L

private data class FittedPhotoBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)
