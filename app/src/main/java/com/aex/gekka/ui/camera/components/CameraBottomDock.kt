package com.aex.gekka.ui.camera.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.R
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaIcons

/**
 * Seamless Zero-Pill Bottom Thumb Hub Row 1 (above Shutter, 0% background):
 * - Left: Bare editorial Look trigger (`● Kyoto Night ⌃`) opening inline Filter Studio ([LookDrawer]).
 * - Right: Bare `48dp` Flying Menu icon (`⊞`) with a tiny Warm Amber dot when quick overrides are active.
 */
@Composable
fun BottomLookAndMenuRow(
    activePresetName: String,
    isLookDrawerOpen: Boolean,
    isQuickTrayOpen: Boolean,
    hasActiveQuickOverrides: Boolean,
    quickMenuEnabled: Boolean,
    onToggleLookDrawer: () -> Unit,
    onToggleQuickTray: () -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isLookDrawerOpen) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "look_drawer_chevron"
    )
    val labelShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.90f),
            offset = Offset(0f, 1.5f),
            blurRadius = 8f
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GekkaDimens.SpaceMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(
                        bounded = true,
                        color = GekkaColors.AccentAmber.copy(alpha = 0.22f)
                    ),
                    role = Role.Button,
                    onClick = onToggleLookDrawer
                )
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(GekkaColors.AccentAmber)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = activePresetName,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                    shadow = labelShadow
                ),
                color = if (isLookDrawerOpen) GekkaColors.AccentAmber else GekkaColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = GekkaIcons.ExpandLess,
                contentDescription = stringResource(R.string.cd_look_drawer),
                tint = GekkaColors.AccentAmber,
                modifier = Modifier
                    .size(16.dp)
                    .rotate(chevronRotation)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Box(
            modifier = Modifier
                .size(GekkaDimens.MinTouchTarget)
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(
                        bounded = true,
                        color = GekkaColors.AccentAmber.copy(alpha = 0.24f)
                    ),
                    enabled = quickMenuEnabled,
                    role = Role.Button,
                    onClick = onToggleQuickTray
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = GekkaIcons.Apps,
                contentDescription = stringResource(R.string.cd_flying_menu),
                tint = when {
                    !quickMenuEnabled -> GekkaColors.TextSecondary.copy(alpha = 0.4f)
                    isQuickTrayOpen || hasActiveQuickOverrides -> GekkaColors.AccentAmber
                    else -> GekkaColors.TextPrimary
                },
                modifier = Modifier.size(22.dp)
            )
            if (hasActiveQuickOverrides && !isQuickTrayOpen) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(GekkaColors.AccentAmber)
                )
            }
        }
    }
}

/**
 * Pixel 9 Pro / Leica LUX inspired Zero-Pill Mode Switcher anchored BELOW the Shutter:
 * - Pure editorial uppercase typography (`FOTO     VIDEO`) with spring-expanding Warm Amber
 *   underline and crisp dark drop shadow over the ultra-whisper bottom gradient.
 */
@Composable
fun BottomModeRow(
    activeMode: CaptureMode,
    enabled: Boolean,
    onSelectMode: (CaptureMode) -> Unit
) {
    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.90f),
            offset = Offset(0f, 1.5f),
            blurRadius = 8f
        )
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CaptureMode.entries.forEach { mode ->
            val selected = mode == activeMode
            val underlineWidth by animateDpAsState(
                targetValue = if (selected) 16.dp else 0.dp,
                animationSpec = spring(dampingRatio = 0.70f, stiffness = 460f),
                label = "mode_underline_width"
            )
            val textColor by animateColorAsState(
                targetValue = when {
                    selected -> GekkaColors.AccentAmber
                    enabled -> GekkaColors.TextPrimary.copy(alpha = 0.56f)
                    else -> GekkaColors.TextSecondary.copy(alpha = 0.30f)
                },
                animationSpec = tween(180),
                label = "mode_text_color"
            )

            Column(
                modifier = Modifier
                    .defaultMinSize(minWidth = 72.dp, minHeight = GekkaDimens.MinTouchTarget)
                    .clip(RoundedCornerShape(10.dp))
                    .selectable(
                        selected = selected,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(
                            bounded = true,
                            color = GekkaColors.AccentAmber.copy(alpha = 0.22f)
                        ),
                        enabled = enabled,
                        role = Role.Tab,
                        onClick = { onSelectMode(mode) }
                    )
                    .padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(GekkaStringMapper.captureModeRes(mode)).uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 1.4.sp,
                        shadow = textShadow
                    ),
                    color = textColor
                )
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(underlineWidth)
                        .height(2.dp)
                        .background(GekkaColors.AccentAmber)
                )
            }
        }
    }
}

@Composable
fun BottomThumbBar(
    captureMode: CaptureMode,
    isCapturing: Boolean,
    isCountdownActive: Boolean = false,
    isRecordingVideo: Boolean,
    isVideoPaused: Boolean = false,
    isFlippingCameraWhilePaused: Boolean = false,
    isTakingVideoSnapshot: Boolean = false,
    hasFrontCamera: Boolean,
    lastSavedUri: MediaUri? = null,
    lastPhotoThumbnail: Bitmap?,
    onGalleryClick: () -> Unit,
    onGalleryLongClick: () -> Unit = onGalleryClick,
    onGalleryThumbBoundsChanged: (left: Float, top: Float, right: Float, bottom: Float) -> Unit = { _, _, _, _ -> },
    onShutterClick: () -> Unit,
    onPauseResumeClick: () -> Unit = {},
    onVideoSnapshotClick: () -> Unit = {},
    onFlipClick: () -> Boolean,
    pendingDevelopCount: Int = 0,
    organicBurstProgress: Float? = null
) {
    val secondaryEnabled = !isRecordingVideo && !isCapturing && !isCountdownActive

    // Thumbnail pop-in spring whenever a newly captured photo/video arrives
    val thumbPopScale = remember { Animatable(1f) }
    LaunchedEffect(lastSavedUri?.value, lastPhotoThumbnail) {
        if (lastSavedUri != null || lastPhotoThumbnail != null) {
            thumbPopScale.snapTo(0.80f)
            thumbPopScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f)
            )
        }
    }

    // Mechanical Leica shutter press recoil + smooth Video stop-square morph
    val shutterInteraction = remember { MutableInteractionSource() }
    val shutterPressed by shutterInteraction.collectIsPressedAsState()
    val shutterScale by animateFloatAsState(
        targetValue = if (shutterPressed) 0.88f else 1.0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 620f),
        label = "shutter_recoil"
    )
    val innerSize by animateDpAsState(
        targetValue = if (isRecordingVideo) 28.dp else GekkaDimens.ShutterInnerSize,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
        label = "shutter_inner_size"
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecordingVideo) 8.dp else GekkaDimens.ShutterInnerSize / 2,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 440f),
        label = "shutter_inner_corner"
    )
    val innerColor by animateColorAsState(
        targetValue = when {
            captureMode == CaptureMode.VIDEO -> GekkaColors.AccentShutterRed
            isCapturing -> GekkaColors.AccentAmber
            else -> GekkaColors.TextPrimary
        },
        animationSpec = tween(180),
        label = "shutter_inner_color"
    )

    // Restrained, classy 180° turn on symmetric dual-arc arrows (clean & subtle, zero camera-inside-arrows clutter)
    var flipTargetRotation by remember { mutableFloatStateOf(0f) }
    val flipRotation by animateFloatAsState(
        targetValue = flipTargetRotation,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "flip_camera_spin"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GekkaDimens.SpaceXl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (isRecordingVideo) {
            val pauseEnabled = !isCapturing && !isFlippingCameraWhilePaused
            val pauseBorderColor = if (isVideoPaused) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.28f)
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .graphicsLayer { alpha = if (pauseEnabled) 1f else 0.45f }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.44f))
                    .border(1.5.dp, pauseBorderColor, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(
                            bounded = true,
                            color = GekkaColors.AccentAmber.copy(alpha = 0.26f)
                        ),
                        enabled = pauseEnabled,
                        role = Role.Button,
                        onClick = onPauseResumeClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isVideoPaused) GekkaIcons.PlayArrow else GekkaIcons.Pause,
                    contentDescription = stringResource(
                        if (isVideoPaused) R.string.cd_resume_video else R.string.cd_pause_video
                    ),
                    tint = if (isVideoPaused) GekkaColors.AccentAmber else GekkaColors.TextPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
        } else {
            val validThumb = lastPhotoThumbnail?.takeIf { !it.isRecycled }
            val thumbContext = androidx.compose.ui.platform.LocalContext.current
            val galleryLongClickLabel = stringResource(R.string.cd_gallery_long_press)
            val thumbModel: Any? = when {
                lastSavedUri != null -> remember(lastSavedUri.value, thumbContext) {
                    ImageRequest.Builder(thumbContext)
                        .data(lastSavedUri.value.toUri())
                        .size(160)
                        .crossfade(false)
                        .build()
                }
                validThumb != null -> validThumb
                else -> null
            }
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .onGloballyPositioned { coords ->
                        val rect = coords.boundsInWindow()
                        onGalleryThumbBoundsChanged(rect.left, rect.top, rect.right, rect.bottom)
                    }
                    .graphicsLayer {
                        scaleX = thumbPopScale.value
                        scaleY = thumbPopScale.value
                    }
                    .clip(CircleShape)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(
                            bounded = true,
                            color = Color.White.copy(alpha = 0.22f)
                        ),
                        enabled = secondaryEnabled,
                        role = Role.Button,
                        onClick = onGalleryClick,
                        onLongClickLabel = galleryLongClickLabel,
                        onLongClick = onGalleryLongClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (thumbModel != null) {
                    AsyncImage(
                        model = thumbModel,
                        contentDescription = stringResource(R.string.cd_gallery),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                } else {
                    Icon(
                        imageVector = GekkaIcons.PhotoLibrary,
                        contentDescription = stringResource(R.string.cd_gallery),
                        tint = if (secondaryEnabled) GekkaColors.TextPrimary else GekkaColors.TextSecondary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                if (pendingDevelopCount > 0) {
                    CircularProgressIndicator(
                        color = GekkaColors.AccentAmber,
                        trackColor = Color.Black.copy(alpha = 0.35f),
                        strokeWidth = 2.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        val shutterCd = when {
            isCountdownActive -> stringResource(R.string.action_cancel)
            captureMode == CaptureMode.VIDEO && isRecordingVideo -> stringResource(R.string.cd_shutter_video_stop)
            captureMode == CaptureMode.VIDEO -> stringResource(R.string.cd_shutter_video_start)
            else -> stringResource(R.string.cd_shutter)
        }
        Box(
            modifier = Modifier
                .size(GekkaDimens.ShutterOuterSize)
                .clip(CircleShape)
                .border(3.dp, GekkaColors.TextPrimary, CircleShape)
                .semantics { contentDescription = shutterCd }
                .clickable(
                    interactionSource = shutterInteraction,
                    indication = null,
                    enabled = !isCapturing,
                    role = Role.Button,
                    onClick = onShutterClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(innerSize)
                    .graphicsLayer {
                        scaleX = shutterScale
                        scaleY = shutterScale
                    }
                    .clip(RoundedCornerShape(innerCorner))
                    .background(if (isCountdownActive) GekkaColors.AccentAmber else innerColor),
                contentAlignment = Alignment.Center
            ) {
                if (isCountdownActive) {
                    Icon(
                        imageVector = GekkaIcons.Close,
                        contentDescription = null,
                        tint = GekkaColors.BackgroundPure,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            if (organicBurstProgress != null) {
                CircularProgressIndicator(
                    progress = { organicBurstProgress.coerceIn(0f, 1f) },
                    color = GekkaColors.AccentAmber,
                    trackColor = Color.Transparent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (isRecordingVideo && !isVideoPaused) {
            // Live-LUT Video Snapshot mini-shutter (1-tap graded photo while recording)
            val snapEnabled = !isCapturing && !isTakingVideoSnapshot
            val snapCd = stringResource(R.string.cd_video_snapshot)
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .border(2.dp, Color.White.copy(alpha = if (snapEnabled) 0.90f else 0.35f), CircleShape)
                    .semantics { contentDescription = snapCd }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(
                            bounded = true,
                            color = Color.White.copy(alpha = 0.26f)
                        ),
                        enabled = snapEnabled,
                        role = Role.Button,
                        onClick = onVideoSnapshotClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (isTakingVideoSnapshot) {
                                GekkaColors.AccentAmber
                            } else {
                                GekkaColors.TextPrimary.copy(alpha = if (snapEnabled) 0.94f else 0.38f)
                            }
                        )
                )
            }
        } else {
            val flipEnabled = hasFrontCamera &&
                !isCapturing &&
                !isCountdownActive &&
                !isFlippingCameraWhilePaused
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(
                            bounded = true,
                            color = Color.White.copy(alpha = 0.22f)
                        ),
                        enabled = flipEnabled,
                        role = Role.Button,
                        onClick = {
                            if (onFlipClick()) {
                                flipTargetRotation += 180f
                            }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = GekkaIcons.Cached,
                    contentDescription = stringResource(R.string.cd_flip_camera),
                    tint = if (flipEnabled) GekkaColors.TextPrimary else GekkaColors.TextSecondary,
                    modifier = Modifier
                        .size(26.dp)
                        .rotate(flipRotation)
                )
            }
        }
    }
}
