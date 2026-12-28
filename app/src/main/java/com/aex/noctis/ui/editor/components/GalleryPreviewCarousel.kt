package com.aex.noctis.ui.editor.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.ui.theme.NoctisColors

/**
 * Full-screen swipeable Leica/Apple-style Photo Preview Carousel for all photos captured by Noctis:
 * - Zero edit UI clutter on open; pure edge-to-edge AMOLED `#000000` viewing.
 * - Supports pinch-to-zoom (`1x..4x`), pan when zoomed, double-tap `2.2x` toggle, and single-tap
 *   immersive chrome toggle without fighting `HorizontalPager` swipes.
 */
@Composable
fun GalleryPreviewCarousel(
    photos: List<GalleryPhotoItem>,
    pagerState: PagerState,
    previewBitmaps: Map<String, Bitmap>,
    thumbnailBitmaps: Map<String, Bitmap>,
    isLoadingGallery: Boolean,
    showChrome: Boolean,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activePageZoomed by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        activePageZoomed = false
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoadingGallery && photos.isEmpty() -> {
                CircularProgressIndicator(
                    color = NoctisColors.AccentAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
            photos.isEmpty() -> {
                Text(
                    text = stringResource(R.string.editor_empty_gallery),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NoctisColors.TextSecondary
                )
            }
            else -> {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    pageSpacing = 12.dp,
                    userScrollEnabled = !activePageZoomed,
                    key = { index -> photos.getOrNull(index)?.uri?.value ?: "page_$index" },
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val item = photos.getOrNull(page) ?: return@HorizontalPager
                    val isCurrent = page == pagerState.currentPage
                    val bitmap = previewBitmaps[item.uri.value] ?: thumbnailBitmaps[item.uri.value]
                    val isFullReady = previewBitmaps.containsKey(item.uri.value)

                    if (item.isVideo) {
                        GalleryVideoPreviewPage(
                            item = item,
                            posterBitmap = bitmap,
                            isCurrentPage = isCurrent,
                            isPagerScrolling = pagerState.isScrollInProgress,
                            showChrome = showChrome,
                            onSingleTap = onToggleChrome
                        )
                    } else {
                        ZoomablePreviewPage(
                            bitmap = bitmap,
                            isFullReady = isFullReady,
                            isCurrentPage = isCurrent,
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
    bitmap: Bitmap?,
    isFullReady: Boolean,
    isCurrentPage: Boolean,
    onZoomStateChanged: (Boolean) -> Unit,
    onSingleTap: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && (scale != 1f || offset != Offset.Zero)) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    LaunchedEffect(scale > 1.02f) {
        onZoomStateChanged(scale > 1.02f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { tap ->
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val nextScale = 2.2f
                            val cx = containerSize.width / 2f
                            val cy = containerSize.height / 2f
                            val maxX = ((containerSize.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                            val maxY = ((containerSize.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                            val targetX = ((cx - tap.x) * (nextScale - 1f)).coerceIn(-maxX, maxX)
                            val targetY = ((cy - tap.y) * (nextScale - 1f)).coerceIn(-maxY, maxY)
                            scale = nextScale
                            offset = Offset(targetX, targetY)
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed == 0) break

                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val shouldConsume = pressed >= 2 || scale > 1.02f

                        if (shouldConsume) {
                            val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                            if (nextScale <= 1.01f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val maxX = ((containerSize.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                val maxY = ((containerSize.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                scale = nextScale
                                offset = Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + panChange.y).coerceIn(-maxY, maxY)
                                )
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        }
        if (!isFullReady) {
            CircularProgressIndicator(
                color = NoctisColors.AccentAmber,
                strokeWidth = 2.dp,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
