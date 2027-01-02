package com.aex.gekka.ui.editor.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aex.gekka.R
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.theme.GekkaColors
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Full-screen swipeable Leica/Apple-style Photo Preview Carousel for all photos captured by Gekka:
 * - Zero edit UI clutter on open; pure edge-to-edge AMOLED `#000000` viewing.
 * - Supports pinch-to-zoom (`1x..4x`), pan when zoomed, double-tap `2.2x` toggle, and single-tap
 *   immersive chrome toggle without fighting `HorizontalPager` swipes.
 */
@Composable
fun GalleryPreviewCarousel(
    photos: ImmutableList<GalleryPhotoItem>,
    pagerState: PagerState,
    previewBitmaps: ImmutableMap<String, Bitmap>,
    isLoadingGallery: Boolean,
    showChrome: Boolean,
    isActivityExiting: Boolean,
    zoomResetTrigger: Int,
    onZoomStateChanged: (Boolean) -> Unit,
    onToggleChrome: () -> Unit,
    onDismissProgressChange: (Float) -> Unit,
    onDismissGesture: () -> Unit,
    modifier: Modifier = Modifier,
    failedPreviewUris: ImmutableSet<String> = persistentSetOf(),
    activeSourceUri: MediaUri? = null,
    isTrimmingVideo: Boolean = false,
    isGrabbingVideoFrame: Boolean = false,
    onGrabVideoFrame: (videoUri: MediaUri, positionMs: Long) -> Unit = { _, _ -> },
    onPickOtherPhoto: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 108.dp.toPx() }
    val maxDragPx = with(density) { 360.dp.toPx() }

    var activePageZoomed by remember { mutableStateOf(false) }
    val dismissOffsetY = remember { Animatable(0f) }

    LaunchedEffect(pagerState.currentPage) {
        activePageZoomed = false
    }

    LaunchedEffect(activePageZoomed) {
        onZoomStateChanged(activePageZoomed)
    }

    val dismissProgress by remember {
        derivedStateOf { (dismissOffsetY.value / maxDragPx).coerceIn(0f, 1f) }
    }
    LaunchedEffect(dismissProgress) {
        onDismissProgressChange(dismissProgress)
    }

    val isPagerScrollEnabled by remember {
        derivedStateOf { !activePageZoomed && dismissOffsetY.value < 1f }
    }
    val isVideoDismissing by remember {
        derivedStateOf { dismissOffsetY.value > 2f }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(activePageZoomed) {
                if (activePageZoomed) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var totalDx = 0f
                    var totalDy = 0f
                    var currentDismissY = dismissOffsetY.value
                    var lockedVertical = false
                    var aborted = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed == 0) break
                        if (pressed >= 2) {
                            aborted = true
                            break
                        }
                        val change = event.changes.first()
                        val delta = change.positionChange()
                        if (change.isConsumed && !lockedVertical) {
                            aborted = true
                            break
                        }
                        if (!lockedVertical) {
                            totalDx += delta.x
                            totalDy += delta.y
                            if (abs(totalDx) > touchSlop && abs(totalDx) >= abs(totalDy)) {
                                aborted = true
                                break
                            }
                            if (totalDy > touchSlop && totalDy > abs(totalDx) * 1.35f) {
                                lockedVertical = true
                                currentDismissY = dismissOffsetY.value
                            }
                        }
                        if (lockedVertical) {
                            change.consume()
                            currentDismissY = (currentDismissY + delta.y).coerceAtLeast(0f)
                            val snapY = currentDismissY
                            scope.launch { dismissOffsetY.snapTo(snapY) }
                        }
                    }

                    if (lockedVertical && !aborted) {
                        if (currentDismissY >= dismissThresholdPx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismissGesture()
                            scope.launch {
                                dismissOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = 260)
                                )
                            }
                        } else {
                            scope.launch {
                                dismissOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f)
                                )
                            }
                        }
                    } else if (dismissOffsetY.value > 0f) {
                        scope.launch {
                            dismissOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f)
                            )
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoadingGallery && photos.isEmpty() -> {
                CircularProgressIndicator(
                    color = GekkaColors.AccentAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
            photos.isEmpty() -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Text(
                        text = stringResource(R.string.editor_empty_gallery),
                        style = MaterialTheme.typography.bodyMedium,
                        color = GekkaColors.TextSecondary
                    )
                    if (onPickOtherPhoto != null) {
                        Spacer(modifier = Modifier.size(16.dp))
                        OutlinedButton(
                            onClick = onPickOtherPhoto,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.gallery_empty_pick_cta),
                                color = GekkaColors.AccentAmber
                            )
                        }
                    }
                }
            }
            else -> {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    pageSpacing = 12.dp,
                    userScrollEnabled = isPagerScrollEnabled,
                    key = { index -> photos.getOrNull(index)?.uri?.value ?: "page_$index" },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val progress = (dismissOffsetY.value / maxDragPx).coerceIn(0f, 1f)
                            val liftScale = 1f - (progress * 0.20f)
                            translationY = dismissOffsetY.value
                            scaleX = liftScale
                            scaleY = liftScale
                            shape = RoundedCornerShape((progress * 28f).dp)
                            clip = progress > 0.001f
                        }
                ) { page ->
                    val item = photos.getOrNull(page) ?: return@HorizontalPager
                    val isCurrent = page == pagerState.currentPage ||
                        (!pagerState.isScrollInProgress && activeSourceUri == item.uri)
                    val bitmap = previewBitmaps[item.uri.value]?.takeUnless { it.isRecycled }

                    if (item.isVideo) {
                        GalleryVideoPreviewPage(
                            item = item,
                            posterBitmap = bitmap,
                            isCurrentPage = isCurrent,
                            isPagerScrolling = pagerState.isScrollInProgress,
                            isDismissing = isActivityExiting || isTrimmingVideo || isVideoDismissing,
                            showChrome = showChrome,
                            hasFilmstrip = photos.size > 1,
                            onSingleTap = onToggleChrome,
                            isGrabbingFrame = isGrabbingVideoFrame && isCurrent,
                            onGrabFrame = { posMs -> onGrabVideoFrame(item.uri, posMs) }
                        )
                    } else {
                        ZoomablePreviewPage(
                            uri = item.uri,
                            displayName = item.displayName,
                            seedBitmap = bitmap,
                            loadFailed = item.uri.value in failedPreviewUris,
                            isCurrentPage = isCurrent,
                            zoomResetTrigger = if (isCurrent) zoomResetTrigger else 0,
                            onZoomStateChanged = { zoomed ->
                                if (isCurrent) activePageZoomed = zoomed
                            },
                            onSingleTap = onToggleChrome
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePreviewPage(
    uri: MediaUri,
    displayName: String,
    seedBitmap: Bitmap?,
    loadFailed: Boolean,
    isCurrentPage: Boolean,
    zoomResetTrigger: Int,
    onZoomStateChanged: (Boolean) -> Unit,
    onSingleTap: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scaleAnim = remember { Animatable(1f) }
    val offsetXAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val zoomSpring = remember { spring<Float>(dampingRatio = 0.86f, stiffness = 480f) }
    val latestOnZoomStateChanged by rememberUpdatedState(onZoomStateChanged)

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && (scaleAnim.value != 1f || offsetXAnim.value != 0f || offsetYAnim.value != 0f)) {
            scaleAnim.snapTo(1f)
            offsetXAnim.snapTo(0f)
            offsetYAnim.snapTo(0f)
        }
        if (isCurrentPage) {
            latestOnZoomStateChanged(scaleAnim.targetValue > 1.02f)
        }
    }

    LaunchedEffect(zoomResetTrigger) {
        if (zoomResetTrigger > 0 && isCurrentPage && scaleAnim.targetValue > 1.02f) {
            launch { scaleAnim.animateTo(1f, zoomSpring) }
            launch { offsetXAnim.animateTo(0f, zoomSpring) }
            launch { offsetYAnim.animateTo(0f, zoomSpring) }
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { scaleAnim.targetValue > 1.02f }
            .distinctUntilChanged()
            .collect { zoomed -> latestOnZoomStateChanged(zoomed) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { tap ->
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
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    var gestureScale = scaleAnim.value
                    var gestureOffsetX = offsetXAnim.value
                    var gestureOffsetY = offsetYAnim.value
                    var panMovedPastSlop = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed == 0) break

                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val isZoomed = gestureScale > 1.02f
                        if (pressed == 1 && isZoomed && !panMovedPastSlop) {
                            val p = event.changes.first { it.pressed }.position
                            if (abs(p.x - downPos.x) > touchSlop || abs(p.y - downPos.y) > touchSlop) {
                                panMovedPastSlop = true
                            }
                        }

                        if (pressed >= 2 || (isZoomed && panMovedPastSlop)) {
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
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val validSeed = seedBitmap?.takeUnless { it.isRecycled }
        if (loadFailed && validSeed == null) {
            Text(
                text = stringResource(R.string.editor_load_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = GekkaColors.TextSecondary
            )
        } else {
            val model: Any = validSeed ?: remember(uri.value, context) {
                ImageRequest.Builder(context)
                    .data(uri.value.toUri())
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = model,
                contentDescription = displayName.ifBlank { stringResource(R.string.cd_gallery) },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                        translationX = offsetXAnim.value
                        translationY = offsetYAnim.value
                    }
            )
        }
    }
}
