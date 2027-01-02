package com.aex.gekka.ui.editor.components

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import com.aex.gekka.ui.theme.GekkaIcons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.videoFrameMillis
import com.aex.gekka.R
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.usecase.TrimVideoUseCase
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaHudFontFamily
import com.aex.gekka.ui.theme.gekkaFullScreenInsets
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Ultra-minimal AMOLED `#000000` inline Lossless Video Trim & Mute overlay for Gallery videos.
 * - Loops live preview between `startMs..endMs` on its own `TextureView` (background Gallery
 *   Media3 `ExoPlayer` is released while open so zero dual-4K decoders contend).
 * - Displays 8 fast keyframe strip thumbnails, dual Warm Amber handles, resulting duration,
 *   and a single `Suara / Bisu` toggle.
 */
@Composable
fun VideoTrimSheet(
    video: GalleryPhotoItem,
    posterBitmap: Bitmap?,
    isSaving: Boolean,
    trimProgress: Float = 0f,
    onCancel: () -> Unit,
    onCancelTrim: () -> Unit = {},
    onSave: (startMs: Long, endMs: Long, totalDurationMs: Long, keepAudio: Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var totalDurationMs by remember(video.uri.value) {
        mutableLongStateOf(video.durationMs.coerceAtLeast(1_000L))
    }
    var startMs by remember(video.uri.value) { mutableLongStateOf(0L) }
    var endMs by remember(video.uri.value) { mutableLongStateOf(totalDurationMs) }
    var keepAudio by remember(video.uri.value) { mutableStateOf(true) }
    var isPlaying by remember(video.uri.value) { mutableStateOf(false) }
    var isDraggingHandle by remember(video.uri.value) { mutableStateOf(false) }
    var wasPlayingBeforeDrag by remember(video.uri.value) { mutableStateOf(false) }
    var videoLoadError by remember(video.uri.value) { mutableStateOf(false) }
    var playheadMs by remember(video.uri.value) { mutableLongStateOf(0L) }
    var firstFrameReady by remember(video.uri.value) { mutableStateOf(false) }
    var surfaceMounted by remember(video.uri.value) { mutableStateOf(true) }

    val playerHolder = remember(video.uri.value) { GalleryVideoPlayerController() }
    val latestStartMs by rememberUpdatedState(startMs)
    val latestEndMs by rememberUpdatedState(endMs)
    val latestPlayheadMs by rememberUpdatedState(playheadMs)
    val latestKeepAudio by rememberUpdatedState(keepAudio)
    val latestPoster by rememberUpdatedState(posterBitmap)

    val minSpanMs = minOf(TrimVideoUseCase.MIN_TRIM_SPAN_MS, totalDurationMs)
    val isClipTooShortToTrim = totalDurationMs <= TrimVideoUseCase.MIN_TRIM_SPAN_MS
    val hasChanges = startMs > 0L || endMs < totalDurationMs || !keepAudio
    val selectedDurationMs = (endMs - startMs).coerceAtLeast(0L)

    BackHandler(enabled = true) {
        if (isSaving) onCancelTrim() else onCancel()
    }

    DisposableEffect(lifecycleOwner, video.uri.value) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    playerHolder.pause()
                    isPlaying = false
                }
                Lifecycle.Event.ON_STOP -> {
                    playerHolder.release()
                    surfaceMounted = false
                    firstFrameReady = false
                    isPlaying = false
                }
                Lifecycle.Event.ON_START -> {
                    if (!surfaceMounted && !videoLoadError) {
                        surfaceMounted = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playerHolder.release()
        }
    }

    // Keep live playback smoothly looping inside [startMs..endMs] without fighting active handle drag
    LaunchedEffect(isPlaying, isDraggingHandle) {
        while (isPlaying && !isDraggingHandle) {
            val pos = playerHolder.currentPositionOrNull()?.toLong()
            if (pos != null) {
                playheadMs = pos
                if (pos >= latestEndMs - 40L || pos < latestStartMs - 120L) {
                    playerHolder.seekTo(latestStartMs.toInt())
                    playheadMs = latestStartMs
                }
            }
            delay(50.milliseconds)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GekkaColors.BackgroundPure)
            .pointerInput(Unit) { detectTapGestures {} }
            .gekkaFullScreenInsets()
    ) {
        // Minimal editorial top bar (`Batal` | `Potong Video` | `Simpan`)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = GekkaDimens.MinTouchTarget, minHeight = GekkaDimens.MinTouchTarget)
                    .clickable(role = Role.Button, onClick = { if (isSaving) onCancelTrim() else onCancel() })
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    color = GekkaColors.TextPrimary,
                    maxLines = 1
                )
            }
            Text(
                text = stringResource(R.string.video_trim_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = GekkaColors.TextPrimary,
                maxLines = 1
            )
            if (isSaving) {
                Box(
                    modifier = Modifier.defaultMinSize(minWidth = GekkaDimens.MinTouchTarget, minHeight = GekkaDimens.MinTouchTarget),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (trimProgress > 0f) {
                        CircularProgressIndicator(
                            progress = { trimProgress.coerceIn(0f, 1f) },
                            color = GekkaColors.AccentAmber,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        CircularProgressIndicator(
                            color = GekkaColors.AccentAmber,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else {
                val canSave = hasChanges && !videoLoadError
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = GekkaDimens.MinTouchTarget, minHeight = GekkaDimens.MinTouchTarget)
                        .clickable(
                            enabled = canSave,
                            role = Role.Button,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                playerHolder.pause()
                                isPlaying = false
                                onSave(startMs, endMs, totalDurationMs, keepAudio)
                            }
                        )
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        text = stringResource(R.string.action_save),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (canSave) GekkaColors.AccentAmber else GekkaColors.TextSecondary.copy(alpha = 0.42f),
                        maxLines = 1
                    )
                }
            }
        }

        // Center live looping video canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures {
                        if (videoLoadError) return@detectTapGestures
                        if (isPlaying) {
                            playerHolder.pause()
                            isPlaying = false
                        } else {
                            if (latestPlayheadMs >= latestEndMs - 60L || latestPlayheadMs < latestStartMs) {
                                playerHolder.seekTo(latestStartMs.toInt())
                                playheadMs = latestStartMs
                            }
                            playerHolder.resume(muted = !latestKeepAudio)
                            isPlaying = true
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (surfaceMounted) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            isOpaque = false
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(
                                    surfaceTexture: SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) {
                                    playerHolder.startOnSurface(
                                        context = ctx,
                                        uri = video.uri.value.toUri(),
                                        textureView = this@apply,
                                        surfaceTexture = surfaceTexture,
                                        viewWidth = width,
                                        viewHeight = height,
                                        posterHint = latestPoster,
                                        muted = !latestKeepAudio,
                                        startPaused = false,
                                        resumePositionMs = latestStartMs.toInt(),
                                        onPreparedDuration = { dur ->
                                            if (dur > 0) {
                                                val durL = dur.toLong()
                                                if (endMs == totalDurationMs || endMs > durL) {
                                                    endMs = durL
                                                }
                                                totalDurationMs = durL
                                            }
                                        },
                                        onFirstFrameRendered = { firstFrameReady = true },
                                        onPlaybackStarted = { isPlaying = true },
                                        onFocusPaused = { isPlaying = false },
                                        onError = {
                                            isPlaying = false
                                            videoLoadError = true
                                        }
                                    )
                                }

                                override fun onSurfaceTextureSizeChanged(
                                    surfaceTexture: SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) {
                                    playerHolder.updateTransform(this@apply, width, height, latestPoster)
                                }

                                override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                                    playerHolder.release()
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                            }
                        }
                    },
                    onRelease = {
                        playerHolder.release()
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (videoLoadError) {
                Text(
                    text = stringResource(R.string.video_playback_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GekkaColors.TextSecondary
                )
            } else if (!firstFrameReady && posterBitmap != null && !posterBitmap.isRecycled) {
                val img = remember(posterBitmap) { posterBitmap.asImageBitmap() }
                Image(
                    bitmap = img,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Compact bottom trim dock: Play/Pause + Resulting Duration + Mute toggle + Dual-handle scrubber
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(GekkaDimens.MinTouchTarget)
                            .clickable(enabled = !videoLoadError, role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isPlaying) {
                                    playerHolder.pause()
                                    isPlaying = false
                                } else {
                                    if (playheadMs >= endMs - 60L || playheadMs < startMs) {
                                        playerHolder.seekTo(startMs.toInt())
                                        playheadMs = startMs
                                    }
                                    playerHolder.resume(muted = !keepAudio)
                                    isPlaying = true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) GekkaIcons.Pause else GekkaIcons.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPlaying) R.string.cd_pause_video else R.string.cd_play_video
                                ),
                                tint = GekkaColors.TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = formatVideoDuration(selectedDurationMs),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = GekkaHudFontFamily,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = GekkaColors.AccentAmber
                    )
                }

                // Single clean Audio / Mute toggle for trimmed export (48dp touch height)
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            if (keepAudio) {
                                Color.White.copy(alpha = 0.10f)
                            } else {
                                GekkaColors.AccentAmber.copy(alpha = 0.20f)
                            }
                        )
                        .border(
                            0.75.dp,
                            if (keepAudio) Color.White.copy(alpha = 0.14f) else GekkaColors.AccentAmber,
                            RoundedCornerShape(24.dp)
                        )
                        .clickable(enabled = !videoLoadError, role = Role.Button) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val next = !keepAudio
                            keepAudio = next
                            playerHolder.setMuted(!next)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (keepAudio) {
                            GekkaIcons.VolumeUp
                        } else {
                            GekkaIcons.VolumeOff
                        },
                        contentDescription = null,
                        tint = if (keepAudio) GekkaColors.TextPrimary else GekkaColors.AccentAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            if (keepAudio) R.string.video_trim_audio_on else R.string.video_trim_audio_muted
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        color = if (keepAudio) GekkaColors.TextPrimary else GekkaColors.AccentAmber,
                        maxLines = 1
                    )
                }
            }

            if (isClipTooShortToTrim && !videoLoadError) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.video_trim_too_short_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = GekkaColors.TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            VideoTrimTimelineScrubber(
                videoUri = video.uri,
                totalDurationMs = totalDurationMs,
                minSpanMs = minSpanMs,
                startMs = startMs,
                endMs = endMs,
                playheadMs = playheadMs,
                onDragStateChanged = { dragging ->
                    if (dragging) {
                        wasPlayingBeforeDrag = isPlaying
                        isDraggingHandle = true
                        if (isPlaying) {
                            playerHolder.pause()
                            isPlaying = false
                        }
                    } else {
                        isDraggingHandle = false
                        if (wasPlayingBeforeDrag && !videoLoadError) {
                            if (playheadMs >= endMs - 60L || playheadMs < startMs) {
                                playerHolder.seekTo(startMs.toInt())
                                playheadMs = startMs
                            }
                            playerHolder.resume(muted = !keepAudio)
                            isPlaying = true
                        }
                    }
                },
                onRangeChanged = { nextStart, nextEnd, seekTarget ->
                    startMs = nextStart
                    endMs = nextEnd
                    playheadMs = seekTarget
                    playerHolder.seekTo(seekTarget.toInt())
                }
            )
        }
    }
}

@Composable
private fun VideoTrimTimelineScrubber(
    videoUri: MediaUri,
    totalDurationMs: Long,
    minSpanMs: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long,
    onDragStateChanged: (Boolean) -> Unit,
    onRangeChanged: (startMs: Long, endMs: Long, seekMs: Long) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var trackWidthPx by remember { mutableIntStateOf(1) }
    var activeHandle by remember { mutableIntStateOf(0) } // 1 = start, 2 = end, 3 = center scrub
    val latestStart by rememberUpdatedState(startMs)
    val latestEnd by rememberUpdatedState(endMs)
    val latestTotal by rememberUpdatedState(totalDurationMs.coerceAtLeast(1L))
    val latestMinSpan by rememberUpdatedState(minSpanMs)
    val latestOnChanged by rememberUpdatedState(onRangeChanged)
    val latestOnDragState by rememberUpdatedState(onDragStateChanged)

    val safeTotal = totalDurationMs.coerceAtLeast(1L).toFloat()
    val startFrac = (startMs / safeTotal).coerceIn(0f, 1f)
    val endFrac = (endMs / safeTotal).coerceIn(startFrac, 1f)
    val playFrac = (playheadMs / safeTotal).coerceIn(startFrac, endFrac)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .systemGestureExclusion()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                val handleHitPx = 30.dp.toPx()
                var dragHandleFloatMs = 0f
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val w = trackWidthPx.toFloat().coerceAtLeast(1f)
                        val sx = (latestStart.toFloat() / latestTotal.toFloat()) * w
                        val ex = (latestEnd.toFloat() / latestTotal.toFloat()) * w
                        val distStart = abs(offset.x - sx)
                        val distEnd = abs(offset.x - ex)
                        activeHandle = when {
                            distStart <= handleHitPx && distStart <= distEnd -> 1
                            distEnd <= handleHitPx -> 2
                            else -> 3
                        }
                        dragHandleFloatMs = when (activeHandle) {
                            1 -> latestStart.toFloat()
                            2 -> latestEnd.toFloat()
                            else -> ((offset.x / w) * latestTotal.toFloat())
                                .coerceIn(latestStart.toFloat(), latestEnd.toFloat())
                        }
                        if (activeHandle == 1 || activeHandle == 2) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        latestOnDragState(true)
                        if (activeHandle == 3) {
                            val targetMs = dragHandleFloatMs.toLong()
                                .coerceIn(latestStart, latestEnd)
                            latestOnChanged(latestStart, latestEnd, targetMs)
                        }
                    },
                    onDragEnd = {
                        activeHandle = 0
                        latestOnDragState(false)
                    },
                    onDragCancel = {
                        activeHandle = 0
                        latestOnDragState(false)
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val w = trackWidthPx.toFloat().coerceAtLeast(1f)
                        val deltaMsFloat = (dragAmount / w) * latestTotal.toFloat()
                        when (activeHandle) {
                            1 -> {
                                val maxStart = (latestEnd - latestMinSpan).coerceAtLeast(0L)
                                dragHandleFloatMs = (dragHandleFloatMs + deltaMsFloat)
                                    .coerceIn(0f, maxStart.toFloat())
                                val nextStart = dragHandleFloatMs.toLong().coerceIn(0L, maxStart)
                                latestOnChanged(nextStart, latestEnd, nextStart)
                            }
                            2 -> {
                                val minEnd = (latestStart + latestMinSpan).coerceAtMost(latestTotal)
                                dragHandleFloatMs = (dragHandleFloatMs + deltaMsFloat)
                                    .coerceIn(minEnd.toFloat(), latestTotal.toFloat())
                                val nextEnd = dragHandleFloatMs.toLong().coerceIn(minEnd, latestTotal)
                                latestOnChanged(latestStart, nextEnd, nextEnd)
                            }
                            3 -> {
                                val targetMs = ((change.position.x / w) * latestTotal.toFloat()).toLong()
                                    .coerceIn(latestStart, latestEnd)
                                latestOnChanged(latestStart, latestEnd, targetMs)
                            }
                        }
                    }
                )
            }
    ) {
        TrimTimelineStrip(
            videoUri = videoUri,
            totalDurationMs = totalDurationMs
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val leftX = size.width * startFrac
            val rightX = size.width * endFrac
            val playX = size.width * playFrac
            val handleW = 10.dp.toPx()

            // Dim excluded left/right regions
            if (leftX > 0f) {
                drawRect(Color.Black.copy(alpha = 0.68f), Offset.Zero, Size(leftX, size.height))
            }
            if (rightX < size.width) {
                drawRect(Color.Black.copy(alpha = 0.68f), Offset(rightX, 0f), Size(size.width - rightX, size.height))
            }

            // Warm Amber active frame
            drawRoundRect(
                color = GekkaColors.AccentAmber,
                topLeft = Offset(leftX, 1.dp.toPx()),
                size = Size((rightX - leftX).coerceAtLeast(handleW * 2f), size.height - 2.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )

            // Left & right tactile handle bars
            drawRoundRect(
                color = GekkaColors.AccentAmber,
                topLeft = Offset(leftX, 0f),
                size = Size(handleW, size.height),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
            drawRoundRect(
                color = GekkaColors.AccentAmber,
                topLeft = Offset((rightX - handleW).coerceAtLeast(leftX + handleW), 0f),
                size = Size(handleW, size.height),
                cornerRadius = CornerRadius(4.dp.toPx())
            )

            // Crisp white live playhead indicator
            drawLine(
                color = Color.White,
                start = Offset(playX, 3.dp.toPx()),
                end = Offset(playX, size.height - 3.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}

@Composable
private fun TrimTimelineStrip(
    videoUri: MediaUri,
    totalDurationMs: Long
) {
    val context = LocalContext.current
    val safeDuration = totalDurationMs.coerceAtLeast(1L)
    Row(modifier = Modifier.fillMaxSize()) {
        for (i in 0 until TIMELINE_STRIP_FRAME_COUNT) {
            val frameMs = ((safeDuration * i) / TIMELINE_STRIP_FRAME_COUNT).coerceAtLeast(0L)
            val request = remember(videoUri.value, frameMs, context) {
                ImageRequest.Builder(context)
                    .data(videoUri.value.toUri())
                    .videoFrameMillis(frameMs)
                    .size(160)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}

private const val TIMELINE_STRIP_FRAME_COUNT = 8
