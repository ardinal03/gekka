package com.aex.gekka.ui.editor.components

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import com.aex.gekka.ui.theme.GekkaIcons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.videoFrameMillis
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
import com.aex.gekka.R
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.gekkaBottomBarInsets
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Samsung One UI 7 style inline Video Preview & Playback page for Gekka `DCIM/Gekka` MP4 clips:
 * - Uses GPU-composited `TextureView` + Media3 `ExoPlayer` (zero `SurfaceView` translucent window
 *   hole-punching, 100% compatible with circle-morph clipping and rounded pull-down dismiss).
 * - Auto-plays silently in a smooth loop once the pager settles (`180ms` debounce).
 * - Poster stays 100% opaque until `MEDIA_INFO_VIDEO_RENDERING_START` renders frame 0, and snaps
 *   back to `alpha = 1f` INSTANTLY on swipe/dismiss (eliminating the black flash on teardown).
 */
@Composable
fun GalleryVideoPreviewPage(
    item: GalleryPhotoItem,
    posterBitmap: Bitmap?,
    isCurrentPage: Boolean,
    isPagerScrolling: Boolean,
    isDismissing: Boolean,
    showChrome: Boolean,
    hasFilmstrip: Boolean = true,
    onSingleTap: () -> Unit,
    isGrabbingFrame: Boolean = false,
    onGrabFrame: (positionMs: Long) -> Unit = {}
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
    val playerHolder = remember(item.uri.value) { GalleryVideoPlayerController() }
    val latestPoster by rememberUpdatedState(posterBitmap)
    val latestMuted by rememberUpdatedState(isMuted)
    val latestUserPaused by rememberUpdatedState(userPaused)
    val latestPositionMs by rememberUpdatedState(positionMs)

    val canHostVideo = isCurrentPage && !isPagerScrolling && !isDismissing

    // Snap poster back to opaque INSTANTLY on teardown; crossfade smoothly ONLY when frame 0 is live
    val posterAlphaAnim = remember(item.uri.value) { Animatable(1f) }
    val shouldRevealVideo = canHostVideo && surfaceMounted && firstFrameReady
    LaunchedEffect(shouldRevealVideo) {
        if (shouldRevealVideo) {
            posterAlphaAnim.animateTo(0f, animationSpec = tween(durationMillis = 120))
        } else {
            posterAlphaAnim.snapTo(1f)
        }
    }

    // Settle-debounced silent auto-play (One UI 7 style); instant release on swipe/dismiss
    LaunchedEffect(canHostVideo, userPaused) {
        if (!canHostVideo) {
            if (surfaceMounted) {
                posterAlphaAnim.snapTo(1f)
                playerHolder.release()
                surfaceMounted = false
                firstFrameReady = false
                isPlaying = false
            }
            if (!isCurrentPage) {
                positionMs = 0
                userPaused = false
                isMuted = true
            }
        } else if (!surfaceMounted && (!userPaused || positionMs > 0)) {
            delay(if (userPaused) 40.milliseconds else 180.milliseconds)
            surfaceMounted = true
        }
    }

    val latestCanHostVideo by rememberUpdatedState(canHostVideo)
    var isScrubbing by remember(item.uri.value) { mutableStateOf(false) }
    var videoLoadFailed by remember(item.uri.value) { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, item.uri.value) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> if (surfaceMounted) {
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
                    if (latestCanHostVideo && !surfaceMounted && !videoLoadFailed) {
                        surfaceMounted = true
                    }
                }
                Lifecycle.Event.ON_RESUME -> if (surfaceMounted && !latestUserPaused && latestCanHostVideo) {
                    playerHolder.resume(muted = latestMuted)
                    isPlaying = true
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

    LaunchedEffect(surfaceMounted, isPlaying, isScrubbing) {
        while (surfaceMounted && isPlaying && !isScrubbing) {
            val pos = playerHolder.currentPositionOrNull()
            if (pos != null) {
                positionMs = pos
                if (!firstFrameReady && pos > 0) {
                    firstFrameReady = true
                }
            }
            val realDur = playerHolder.durationOrNull()
            if (realDur != null && realDur > 0) durationMs = realDur
            delay(90.milliseconds)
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
        if (surfaceMounted && canHostVideo) {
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
                                    uri = item.uri.value.toUri(),
                                    textureView = this@apply,
                                    surfaceTexture = surfaceTexture,
                                    viewWidth = width,
                                    viewHeight = height,
                                    posterHint = latestPoster,
                                    muted = latestMuted,
                                    startPaused = latestUserPaused,
                                    resumePositionMs = latestPositionMs,
                                    onPreparedDuration = { dur -> if (dur > 0) durationMs = dur },
                                    onFirstFrameRendered = { firstFrameReady = true },
                                    onPlaybackStarted = { isPlaying = true },
                                    onFocusPaused = {
                                        userPaused = true
                                        isPlaying = false
                                    },
                                    onError = {
                                        isPlaying = false
                                        surfaceMounted = false
                                        firstFrameReady = false
                                        videoLoadFailed = true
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

        // Poster frame remains layered above TextureView until first decoded frame renders,
        // and snaps to 100% opaque on the EXACT same composition frame on swipe/dismiss (0ms black gap).
        val effectivePosterAlpha = if (shouldRevealVideo) posterAlphaAnim.value else 1f
        val validPoster = posterBitmap?.takeUnless { it.isRecycled }
        val posterContext = LocalContext.current
        if (videoLoadFailed) {
            Text(
                text = stringResource(R.string.video_playback_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = GekkaColors.TextSecondary
            )
        } else if (effectivePosterAlpha > 0.01f) {
            if (validPoster != null) {
                val imageBitmap = remember(validPoster) { validPoster.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = effectivePosterAlpha }
                )
            } else {
                val posterRequest = remember(item.uri.value, posterContext) {
                    ImageRequest.Builder(posterContext)
                        .data(item.uri.value.toUri())
                        .videoFrameMillis(0L)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = posterRequest,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = effectivePosterAlpha }
                )
            }
        }

        // Samsung One UI 7 Floating Borderless Bottom Video Controls (synced with chrome)
        AnimatedVisibility(
            visible = showChrome && !isDismissing && !videoLoadFailed,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .gekkaBottomBarInsets()
                .padding(start = 12.dp, end = 12.dp, bottom = if (hasFilmstrip) 128.dp else 72.dp)
        ) {
            OneUiVideoControlStrip(
                isPlaying = isPlaying,
                isMuted = isMuted,
                isGrabbingFrame = isGrabbingFrame,
                positionMs = positionMs,
                durationMs = durationMs,
                onScrubbingChanged = { scrubbing ->
                    isScrubbing = scrubbing
                    playerHolder.setScrubbingMode(scrubbing)
                    if (scrubbing && isPlaying) {
                        playerHolder.pause()
                    } else if (!scrubbing && !userPaused) {
                        playerHolder.resume(muted = isMuted)
                        isPlaying = true
                    }
                },
                onTogglePlayPause = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (!surfaceMounted) {
                        userPaused = false
                        surfaceMounted = true
                    } else if (isPlaying) {
                        playerHolder.pause()
                        isPlaying = false
                        userPaused = true
                    } else {
                        playerHolder.resume(muted = isMuted)
                        isPlaying = true
                        userPaused = false
                    }
                },
                onSeekTo = { targetMs ->
                    positionMs = targetMs
                    if (!surfaceMounted) {
                        surfaceMounted = true
                    } else {
                        playerHolder.seekTo(targetMs)
                    }
                },
                onToggleMute = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val nextMuted = !isMuted
                    isMuted = nextMuted
                    playerHolder.setMuted(nextMuted)
                },
                onGrabFrame = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val livePos = playerHolder.currentPositionOrNull() ?: positionMs
                    onGrabFrame(livePos.toLong().coerceAtLeast(0L))
                }
            )
        }
    }
}

@Composable
private fun OneUiVideoControlStrip(
    isPlaying: Boolean,
    isMuted: Boolean,
    isGrabbingFrame: Boolean,
    positionMs: Int,
    durationMs: Int,
    onScrubbingChanged: (Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onGrabFrame: () -> Unit
) {
    val safeDuration = durationMs.coerceAtLeast(1)
    val fraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        OneUiCircleControl(
            icon = if (isPlaying) GekkaIcons.Pause else GekkaIcons.PlayArrow,
            contentDescription = stringResource(
                if (isPlaying) R.string.cd_pause_video else R.string.cd_play_video
            ),
            tint = GekkaColors.TextPrimary,
            onClick = onTogglePlayPause
        )

        Text(
            text = formatVideoDuration(positionMs.toLong()),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = GekkaColors.TextPrimary.copy(alpha = 0.88f),
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 30.dp)
        )

        OneUiVideoScrubber(
            fraction = fraction,
            onScrubbingChanged = onScrubbingChanged,
            onScrub = { f -> onSeekTo((f * safeDuration).toInt()) },
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        )

        Text(
            text = formatVideoDuration(durationMs.toLong()),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontFeatureSettings = "tnum"
            ),
            color = GekkaColors.TextPrimary.copy(alpha = 0.62f),
            textAlign = TextAlign.Start,
            modifier = Modifier.widthIn(min = 30.dp)
        )

        OneUiCircleControl(
            icon = if (isMuted) {
                GekkaIcons.VolumeOff
            } else {
                GekkaIcons.VolumeUp
            },
            contentDescription = stringResource(R.string.cd_toggle_mute),
            tint = if (isMuted) GekkaColors.TextPrimary.copy(alpha = 0.86f) else GekkaColors.AccentAmber,
            onClick = onToggleMute
        )

        if (isGrabbingFrame) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = GekkaColors.AccentAmber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            OneUiCircleControl(
                icon = GekkaIcons.PhotoCamera,
                contentDescription = stringResource(R.string.cd_grab_video_frame),
                tint = GekkaColors.TextPrimary.copy(alpha = 0.90f),
                onClick = onGrabFrame
            )
        }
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
            .size(48.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f))
                .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape),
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
}

@Composable
private fun OneUiVideoScrubber(
    fraction: Float,
    onScrubbingChanged: (Boolean) -> Unit,
    onScrub: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val latestOnScrub by rememberUpdatedState(onScrub)
    val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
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
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
            }
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    if (size.width > 0) latestOnScrub((pos.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragging = true
                        latestOnScrubbingChanged(true)
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnScrubbingChanged(false)
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnScrubbingChanged(false)
                    }
                ) { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        latestOnScrub((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        val centerY = size.height / 2f
        val thumbRadius = thumbRadiusDp.toPx()
        val trackWidth = trackStrokeDp.toPx()
        val pad = 7.dp.toPx()
        val trackEnd = (size.width - pad).coerceAtLeast(pad)
        val activeX = pad + (trackEnd - pad) * clamped

        drawLine(
            color = Color.White.copy(alpha = 0.28f),
            start = Offset(pad, centerY),
            end = Offset(trackEnd, centerY),
            strokeWidth = trackWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = if (isDragging) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.94f),
            start = Offset(pad, centerY),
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
