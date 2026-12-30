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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.aex.gekka.R
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.usecase.TrimVideoUseCase
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaHudFontFamily
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Ultra-minimal AMOLED `#000000` inline Lossless Video Trim & Mute overlay for Gallery videos.
 * - Loops live preview between `[startMs..endMs]` on its own `TextureView` (background Gallery
 *   `MediaPlayer` is released while open so zero dual-4K decoders contend).
 * - Displays 8 fast keyframe strip thumbnails, dual Warm Amber handles, resulting duration,
 *   and a single `Suara / Bisu` toggle.
 */
@Composable
fun VideoTrimSheet(
    video: GalleryPhotoItem,
    posterBitmap: Bitmap?,
    isSaving: Boolean,
    loadTimelineStrip: suspend (MediaUri, Long) -> List<Bitmap>,
    onCancel: () -> Unit,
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
    var playheadMs by remember(video.uri.value) { mutableLongStateOf(0L) }
    var firstFrameReady by remember(video.uri.value) { mutableStateOf(false) }
    var stripBitmaps by remember(video.uri.value) { mutableStateOf<List<Bitmap>>(emptyList()) }

    val playerHolder = remember(video.uri.value) { GalleryVideoPlayerController() }
    val latestStartMs by rememberUpdatedState(startMs)
    val latestEndMs by rememberUpdatedState(endMs)
    val latestKeepAudio by rememberUpdatedState(keepAudio)
    val latestPoster by rememberUpdatedState(posterBitmap)

    val minSpanMs = minOf(TrimVideoUseCase.MIN_TRIM_SPAN_MS, totalDurationMs)
    val hasChanges = startMs > 0L || endMs < totalDurationMs || !keepAudio
    val selectedDurationMs = (endMs - startMs).coerceAtLeast(0L)

    BackHandler(enabled = true) {
        if (!isSaving) onCancel()
    }

    LaunchedEffect(video.uri.value, totalDurationMs) {
        val loaded = loadTimelineStrip(video.uri, totalDurationMs)
        stripBitmaps = loaded
    }

    DisposableEffect(lifecycleOwner, video.uri.value) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                playerHolder.pause()
                isPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playerHolder.release()
        }
    }

    // Keep live playback smoothly looping inside [startMs..endMs]
    LaunchedEffect(isPlaying, startMs, endMs) {
        while (isPlaying) {
            val pos = playerHolder.currentPositionOrNull()?.toLong()
            if (pos != null) {
                playheadMs = pos
                if (pos >= latestEndMs - 40L || pos < latestStartMs - 120L) {
                    playerHolder.seekTo(latestStartMs.toInt())
                    playheadMs = latestStartMs
                }
            }
            delay(50L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GekkaColors.BackgroundPure)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Minimal editorial top bar (`Batal` | `Potong Video` | `Simpan`)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.action_cancel),
                style = MaterialTheme.typography.labelLarge,
                color = if (isSaving) GekkaColors.TextSecondary.copy(alpha = 0.4f) else GekkaColors.TextPrimary,
                modifier = Modifier
                    .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget)
                    .clickable(enabled = !isSaving, role = Role.Button, onClick = onCancel)
                    .padding(horizontal = 4.dp, vertical = 14.dp)
            )
            Text(
                text = stringResource(R.string.video_trim_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = GekkaColors.TextPrimary
            )
            if (isSaving) {
                CircularProgressIndicator(
                    color = GekkaColors.AccentAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Text(
                    text = stringResource(R.string.action_save),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (hasChanges) GekkaColors.AccentAmber else GekkaColors.TextSecondary.copy(alpha = 0.42f),
                    modifier = Modifier
                        .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget)
                        .clickable(
                            enabled = hasChanges && !isSaving,
                            role = Role.Button,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                playerHolder.pause()
                                isPlaying = false
                                onSave(startMs, endMs, totalDurationMs, keepAudio)
                            }
                        )
                        .padding(horizontal = 4.dp, vertical = 14.dp)
                )
            }
        }

        // Center live looping video canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures {
                        if (isPlaying) {
                            playerHolder.pause()
                            isPlaying = false
                        } else {
                            playerHolder.seekTo(latestStartMs.toInt())
                            playerHolder.resume(muted = !latestKeepAudio)
                            isPlaying = true
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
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
                                    onError = { isPlaying = false }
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
                modifier = Modifier.fillMaxSize()
            )

            if (!firstFrameReady && posterBitmap != null && !posterBitmap.isRecycled) {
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isPlaying) {
                                    playerHolder.pause()
                                    isPlaying = false
                                } else {
                                    playerHolder.resume(muted = !keepAudio)
                                    isPlaying = true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.cd_pause_video else R.string.cd_play_video
                            ),
                            tint = GekkaColors.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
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

                // Single clean Audio / Mute toggle for trimmed export
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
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
                            RoundedCornerShape(18.dp)
                        )
                        .clickable(role = Role.Button) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val next = !keepAudio
                            keepAudio = next
                            playerHolder.setMuted(!next)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (keepAudio) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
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
                        color = if (keepAudio) GekkaColors.TextPrimary else GekkaColors.AccentAmber
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            VideoTrimTimelineScrubber(
                stripBitmaps = stripBitmaps,
                totalDurationMs = totalDurationMs,
                minSpanMs = minSpanMs,
                startMs = startMs,
                endMs = endMs,
                playheadMs = playheadMs,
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
    stripBitmaps: List<Bitmap>,
    totalDurationMs: Long,
    minSpanMs: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long,
    onRangeChanged: (startMs: Long, endMs: Long, seekMs: Long) -> Unit
) {
    var trackWidthPx by remember { mutableIntStateOf(1) }
    var activeHandle by remember { mutableIntStateOf(0) } // 1 = start, 2 = end
    val latestStart by rememberUpdatedState(startMs)
    val latestEnd by rememberUpdatedState(endMs)
    val latestTotal by rememberUpdatedState(totalDurationMs.coerceAtLeast(1L))
    val latestMinSpan by rememberUpdatedState(minSpanMs)
    val latestOnChanged by rememberUpdatedState(onRangeChanged)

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
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val w = trackWidthPx.toFloat().coerceAtLeast(1f)
                        val sx = (latestStart.toFloat() / latestTotal.toFloat()) * w
                        val ex = (latestEnd.toFloat() / latestTotal.toFloat()) * w
                        activeHandle = if (abs(offset.x - sx) <= abs(offset.x - ex)) 1 else 2
                    },
                    onDragEnd = { activeHandle = 0 },
                    onDragCancel = { activeHandle = 0 },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val w = trackWidthPx.toFloat().coerceAtLeast(1f)
                        val deltaMs = ((dragAmount / w) * latestTotal.toFloat()).toLong()
                        if (activeHandle == 1) {
                            val maxStart = (latestEnd - latestMinSpan).coerceAtLeast(0L)
                            val nextStart = (latestStart + deltaMs).coerceIn(0L, maxStart)
                            latestOnChanged(nextStart, latestEnd, nextStart)
                        } else if (activeHandle == 2) {
                            val minEnd = (latestStart + latestMinSpan).coerceAtMost(latestTotal)
                            val nextEnd = (latestEnd + deltaMs).coerceIn(minEnd, latestTotal)
                            latestOnChanged(latestStart, nextEnd, nextEnd)
                        }
                    }
                )
            }
    ) {
        if (stripBitmaps.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxSize()) {
                stripBitmaps.forEach { bmp ->
                    if (!bmp.isRecycled) {
                        val img = remember(bmp) { bmp.asImageBitmap() }
                        Image(
                            bitmap = img,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }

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
