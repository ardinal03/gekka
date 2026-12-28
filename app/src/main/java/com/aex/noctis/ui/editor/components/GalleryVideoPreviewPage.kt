package com.aex.noctis.ui.editor.components

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aex.noctis.R
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.ui.theme.NoctisColors
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Samsung One UI 7 style inline Video Preview & Playback page for Noctis `DCIM/Noctis` MP4 clips:
 * - Auto-plays silently in a smooth loop once the pager settles (`180ms` debounce), keeping the
 *   center of the frame 100% unobstructed (zero giant Play button blocking the shot).
 * - Seamless poster-to-video crossfade (`MEDIA_INFO_VIDEO_RENDERING_START`) eliminates black flashes
 *   and unmounts `VideoView` instantly on swipe or vertical dismiss so there is zero `SurfaceView` bleed.
 * - Floating borderless translucent bottom control strip (`Play/Pause` · slim scrubber · `Mute/Unmute`)
 *   synced with chrome visibility.
 */
@Composable
fun GalleryVideoPreviewPage(
    item: GalleryPhotoItem,
    posterBitmap: Bitmap?,
    isCurrentPage: Boolean,
    isPagerScrolling: Boolean,
    isDismissing: Boolean,
    showChrome: Boolean,
    onSingleTap: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var surfaceMounted by remember(item.uri.value) { mutableStateOf(false) }
    var firstFrameReady by remember(item.uri.value) { mutableStateOf(false) }
    var isPlaying by remember(item.uri.value) { mutableStateOf(false) }
    var userPaused by remember(item.uri.value) { mutableStateOf(false) }
    var isMuted by remember(item.uri.value) { mutableStateOf(true) }
    var positionMs by remember(item.uri.value) { mutableIntStateOf(0) }
    var durationMs by remember(item.uri.value) { mutableIntStateOf(item.durationMs.toInt().coerceAtLeast(0)) }
    var mediaPlayerRef by remember(item.uri.value) { mutableStateOf<MediaPlayer?>(null) }
    var videoViewRef by remember(item.uri.value) { mutableStateOf<VideoView?>(null) }

    val canHostVideo = isCurrentPage && !isPagerScrolling && !isDismissing

    // Settle-debounced silent auto-play (One UI 7 style); instant unmount on swipe/dismiss
    LaunchedEffect(canHostVideo, userPaused) {
        if (!canHostVideo) {
            if (surfaceMounted) {
                try {
                    videoViewRef?.stopPlayback()
                } catch (_: Exception) {
                    // Best-effort teardown on rapid swipe
                }
                surfaceMounted = false
                firstFrameReady = false
                isPlaying = false
                mediaPlayerRef = null
                videoViewRef = null
            }
            if (!isCurrentPage) {
                positionMs = 0
                userPaused = false
                isMuted = true
            }
        } else if (!surfaceMounted && !userPaused) {
            delay(180L)
            surfaceMounted = true
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && surfaceMounted) {
                try {
                    videoViewRef?.pause()
                } catch (_: Exception) {
                    // Ignore pause errors when surface already detached
                }
                isPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                videoViewRef?.stopPlayback()
            } catch (_: Exception) {
                // Best-effort video release
            }
        }
    }

    LaunchedEffect(surfaceMounted, isPlaying) {
        while (surfaceMounted && isPlaying) {
            val view = videoViewRef
            if (view != null) {
                positionMs = runCatching { view.currentPosition }.getOrDefault(positionMs)
                val realDur = runCatching { view.duration }.getOrDefault(0)
                if (realDur > 0) durationMs = realDur
            }
            delay(90L)
        }
    }

    // Safety fallback in case OEM decoder doesn't emit MEDIA_INFO_VIDEO_RENDERING_START
    LaunchedEffect(surfaceMounted, isPlaying) {
        if (surfaceMounted && isPlaying && !firstFrameReady) {
            delay(220L)
            firstFrameReady = true
        }
    }

    val posterAlpha by animateFloatAsState(
        targetValue = if (surfaceMounted && firstFrameReady) 0f else 1f,
        animationSpec = tween(durationMillis = 130),
        label = "video_poster_fade"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onSingleTap() })
            },
        contentAlignment = Alignment.Center
    ) {
        if (surfaceMounted && canHostVideo) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(item.uri.value.toUri())
                        setOnPreparedListener { mp ->
                            mediaPlayerRef = mp
                            mp.isLooping = true
                            val vol = if (isMuted) 0f else 1f
                            mp.setVolume(vol, vol)
                            mp.setOnInfoListener { _, what, _ ->
                                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                                    firstFrameReady = true
                                }
                                false
                            }
                            if (mp.duration > 0) durationMs = mp.duration
                            if (positionMs > 0 && positionMs < mp.duration) {
                                seekTo(positionMs)
                            }
                            if (!userPaused) {
                                start()
                                isPlaying = true
                            }
                        }
                        setOnErrorListener { _, _, _ ->
                            isPlaying = false
                            surfaceMounted = false
                            firstFrameReady = false
                            mediaPlayerRef = null
                            true
                        }
                        videoViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Poster frame remains layered above SurfaceView until first decoded video frame renders
        if (posterAlpha > 0.01f) {
            if (posterBitmap != null && !posterBitmap.isRecycled) {
                Image(
                    bitmap = posterBitmap.asImageBitmap(),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = posterAlpha }
                )
            } else if (!surfaceMounted) {
                CircularProgressIndicator(
                    color = NoctisColors.AccentAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        // Samsung One UI 7 Floating Borderless Bottom Video Controls (synced with chrome)
        AnimatedVisibility(
            visible = showChrome && !isDismissing,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, bottom = 128.dp)
        ) {
            OneUiVideoControlStrip(
                isPlaying = isPlaying,
                isMuted = isMuted,
                positionMs = positionMs,
                durationMs = durationMs,
                onTogglePlayPause = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (!surfaceMounted) {
                        userPaused = false
                        surfaceMounted = true
                    } else {
                        val view = videoViewRef ?: return@OneUiVideoControlStrip
                        if (isPlaying) {
                            view.pause()
                            isPlaying = false
                            userPaused = true
                        } else {
                            view.start()
                            isPlaying = true
                            userPaused = false
                        }
                    }
                },
                onSeekTo = { targetMs ->
                    positionMs = targetMs
                    if (!surfaceMounted) {
                        surfaceMounted = true
                    } else {
                        try {
                            videoViewRef?.seekTo(targetMs)
                        } catch (_: Exception) {
                            // Ignore seek while preparing
                        }
                    }
                },
                onToggleMute = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val nextMuted = !isMuted
                    isMuted = nextMuted
                    val vol = if (nextMuted) 0f else 1f
                    try {
                        mediaPlayerRef?.setVolume(vol, vol)
                    } catch (_: Exception) {
                        // Ignore if MediaPlayer already released
                    }
                }
            )
        }
    }
}

@Composable
private fun OneUiVideoControlStrip(
    isPlaying: Boolean,
    isMuted: Boolean,
    positionMs: Int,
    durationMs: Int,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Int) -> Unit,
    onToggleMute: () -> Unit
) {
    val safeDuration = durationMs.coerceAtLeast(1)
    val fraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OneUiCircleControl(
            icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = stringResource(
                if (isPlaying) R.string.cd_pause_video else R.string.cd_play_video
            ),
            tint = NoctisColors.TextPrimary,
            onClick = onTogglePlayPause
        )

        Text(
            text = formatVideoDuration(positionMs.toLong()),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = NoctisColors.TextPrimary.copy(alpha = 0.88f),
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 30.dp)
        )

        OneUiVideoScrubber(
            fraction = fraction,
            onScrub = { f -> onSeekTo((f * safeDuration).toInt()) },
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
        )

        Text(
            text = formatVideoDuration(durationMs.toLong()),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontFeatureSettings = "tnum"
            ),
            color = NoctisColors.TextPrimary.copy(alpha = 0.62f),
            textAlign = TextAlign.Start,
            modifier = Modifier.widthIn(min = 30.dp)
        )

        OneUiCircleControl(
            icon = if (isMuted) {
                Icons.AutoMirrored.Rounded.VolumeOff
            } else {
                Icons.AutoMirrored.Rounded.VolumeUp
            },
            contentDescription = stringResource(R.string.cd_toggle_mute),
            tint = if (isMuted) NoctisColors.TextPrimary.copy(alpha = 0.86f) else NoctisColors.AccentAmber,
            onClick = onToggleMute
        )
    }
}

@Composable
private fun OneUiCircleControl(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 560f),
        label = "oneui_vid_btn"
    )
    Box(
        modifier = Modifier
            .size(34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun OneUiVideoScrubber(
    fraction: Float,
    onScrub: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isDragging) 6.5.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "oneui_scrubber_thumb"
    )
    val trackStrokeDp by animateDpAsState(
        targetValue = if (isDragging) 4.dp else 2.5.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "oneui_scrubber_track"
    )

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    if (size.width > 0) onScrub((pos.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false }
                ) { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        onScrub((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        val centerY = size.height / 2f
        val thumbRadius = thumbRadiusDp.toPx()
        val trackWidth = trackStrokeDp.toPx()
        val pad = 7.dp.toPx()
        val trackStart = pad
        val trackEnd = (size.width - pad).coerceAtLeast(trackStart)
        val activeX = trackStart + (trackEnd - trackStart) * clamped

        drawLine(
            color = Color.White.copy(alpha = 0.28f),
            start = Offset(trackStart, centerY),
            end = Offset(trackEnd, centerY),
            strokeWidth = trackWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = if (isDragging) NoctisColors.AccentAmber else Color.White.copy(alpha = 0.94f),
            start = Offset(trackStart, centerY),
            end = Offset(activeX, centerY),
            strokeWidth = trackWidth,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(activeX, centerY)
        )
    }
}

internal fun formatVideoDuration(durationMs: Long): String {
    val totalSec = (durationMs.coerceAtLeast(0L) + 500L) / 1_000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
