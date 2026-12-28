package com.aex.noctis.ui.editor.components

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import com.aex.noctis.R
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.ui.theme.NoctisColors
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Native inline Video Preview & Playback page for Noctis `DCIM/Noctis` MP4 clips:
 * - Idle state renders the crisp decoded poster frame + Leica minimalist centered Play button
 *   and duration label, eliminating `SurfaceView` clipping artifacts during horizontal swiping.
 * - Active playback mounts `VideoView` exclusively while the page is stationary & focused,
 *   auto-unmounting on page swipe or `ON_PAUSE`.
 */
@Composable
fun GalleryVideoPreviewPage(
    item: GalleryPhotoItem,
    posterBitmap: Bitmap?,
    isCurrentPage: Boolean,
    isPagerScrolling: Boolean,
    showChrome: Boolean,
    onSingleTap: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var playbackActive by remember(item.uri.value) { mutableStateOf(false) }
    var isPlaying by remember(item.uri.value) { mutableStateOf(false) }
    var isMuted by remember(item.uri.value) { mutableStateOf(false) }
    var positionMs by remember(item.uri.value) { mutableIntStateOf(0) }
    var durationMs by remember(item.uri.value) { mutableIntStateOf(item.durationMs.toInt().coerceAtLeast(0)) }
    var mediaPlayerRef by remember(item.uri.value) { mutableStateOf<MediaPlayer?>(null) }
    var videoViewRef by remember(item.uri.value) { mutableStateOf<VideoView?>(null) }

    // Unmount SurfaceView immediately on swipe or losing focus to prevent pager bleed
    LaunchedEffect(isCurrentPage, isPagerScrolling) {
        if (!isCurrentPage || isPagerScrolling) {
            if (playbackActive) {
                try {
                    videoViewRef?.stopPlayback()
                } catch (_: Exception) {
                    // Ignore teardown errors on rapid swipe
                }
                playbackActive = false
                isPlaying = false
                positionMs = 0
                mediaPlayerRef = null
                videoViewRef = null
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && playbackActive) {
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

    LaunchedEffect(playbackActive, isPlaying) {
        while (playbackActive && isPlaying) {
            val view = videoViewRef
            if (view != null) {
                positionMs = runCatching { view.currentPosition }.getOrDefault(positionMs)
                val realDur = runCatching { view.duration }.getOrDefault(0)
                if (realDur > 0) durationMs = realDur
            }
            delay(120L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onSingleTap() })
            },
        contentAlignment = Alignment.Center
    ) {
        if (posterBitmap != null && !posterBitmap.isRecycled) {
            Image(
                bitmap = posterBitmap.asImageBitmap(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else if (!playbackActive) {
            CircularProgressIndicator(
                color = NoctisColors.AccentAmber,
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp)
            )
        }

        if (playbackActive && isCurrentPage && !isPagerScrolling) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(item.uri.value.toUri())
                        setOnPreparedListener { mp ->
                            mediaPlayerRef = mp
                            val vol = if (isMuted) 0f else 1f
                            mp.setVolume(vol, vol)
                            if (mp.duration > 0) durationMs = mp.duration
                            start()
                            isPlaying = true
                        }
                        setOnCompletionListener {
                            isPlaying = false
                            playbackActive = false
                            positionMs = 0
                            mediaPlayerRef = null
                        }
                        setOnErrorListener { _, _, _ ->
                            isPlaying = false
                            playbackActive = false
                            mediaPlayerRef = null
                            true
                        }
                        videoViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Idle Poster Play Button + Duration
        AnimatedVisibility(
            visible = !playbackActive,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(140))
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.88f else 1f,
                    animationSpec = spring(dampingRatio = 0.64f, stiffness = 560f),
                    label = "video_play_scale"
                )
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.54f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                playbackActive = true
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_video),
                        tint = NoctisColors.TextPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                if (durationMs > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = formatVideoDuration(durationMs.toLong()),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        color = NoctisColors.TextPrimary.copy(alpha = 0.90f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.52f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Minimalist Inline Scrubber Controls while Playing (synced with chrome visibility)
        AnimatedVisibility(
            visible = playbackActive && showChrome,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 126.dp)
        ) {
            VideoPlaybackControlBar(
                isPlaying = isPlaying,
                isMuted = isMuted,
                positionMs = positionMs,
                durationMs = durationMs,
                onTogglePlayPause = {
                    val view = videoViewRef ?: return@VideoPlaybackControlBar
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (isPlaying) {
                        view.pause()
                        isPlaying = false
                    } else {
                        view.start()
                        isPlaying = true
                    }
                },
                onSeekTo = { targetMs ->
                    videoViewRef?.seekTo(targetMs)
                    positionMs = targetMs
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
private fun VideoPlaybackControlBar(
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
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xCC0A0A0A))
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onTogglePlayPause
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(
                    if (isPlaying) R.string.cd_pause_video else R.string.cd_play_video
                ),
                tint = NoctisColors.TextPrimary,
                modifier = Modifier.size(22.dp)
            )
        }

        Text(
            text = formatVideoDuration(positionMs.toLong()),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontFeatureSettings = "tnum"
            ),
            color = NoctisColors.TextPrimary.copy(alpha = 0.85f)
        )

        VideoScrubberTrack(
            fraction = fraction,
            onScrub = { f -> onSeekTo((f * safeDuration).toInt()) },
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .padding(horizontal = 4.dp)
        )

        Text(
            text = formatVideoDuration(durationMs.toLong()),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontFeatureSettings = "tnum"
            ),
            color = NoctisColors.TextSecondary
        )

        Spacer(modifier = Modifier.width(2.dp))

        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onToggleMute
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isMuted) {
                    Icons.AutoMirrored.Rounded.VolumeOff
                } else {
                    Icons.AutoMirrored.Rounded.VolumeUp
                },
                contentDescription = stringResource(R.string.cd_toggle_mute),
                tint = NoctisColors.TextPrimary.copy(alpha = 0.90f),
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun VideoScrubberTrack(
    fraction: Float,
    onScrub: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    if (size.width > 0) onScrub((pos.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        onScrub((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        val centerY = size.height / 2f
        val thumbRadius = 5.dp.toPx()
        val trackStart = thumbRadius
        val trackEnd = (size.width - thumbRadius).coerceAtLeast(trackStart)
        val activeX = trackStart + (trackEnd - trackStart) * clamped

        drawLine(
            color = Color.White.copy(alpha = 0.22f),
            start = Offset(trackStart, centerY),
            end = Offset(trackEnd, centerY),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = NoctisColors.AccentAmber,
            start = Offset(trackStart, centerY),
            end = Offset(activeX, centerY),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = NoctisColors.TextPrimary,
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
