package com.aex.noctis.ui.camera.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Cached
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.PhotoLibrary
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
import androidx.compose.ui.graphics.asImageBitmap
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
import com.aex.noctis.R
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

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
            .padding(horizontal = NoctisDimens.SpaceMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(
                        bounded = true,
                        color = NoctisColors.AccentAmber.copy(alpha = 0.22f)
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
                    .background(NoctisColors.AccentAmber)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = activePresetName,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                    shadow = labelShadow
                ),
                color = if (isLookDrawerOpen) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Outlined.ExpandLess,
                contentDescription = stringResource(R.string.cd_look_drawer),
                tint = NoctisColors.AccentAmber,
                modifier = Modifier
                    .size(16.dp)
                    .rotate(chevronRotation)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Box(
            modifier = Modifier
                .size(NoctisDimens.MinTouchTarget)
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(
                        bounded = true,
                        color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                    ),
                    enabled = quickMenuEnabled,
                    role = Role.Button,
                    onClick = onToggleQuickTray
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Apps,
                contentDescription = stringResource(R.string.cd_flying_menu),
                tint = when {
                    !quickMenuEnabled -> NoctisColors.TextSecondary.copy(alpha = 0.4f)
                    isQuickTrayOpen || hasActiveQuickOverrides -> NoctisColors.AccentAmber
                    else -> NoctisColors.TextPrimary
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
                        .background(NoctisColors.AccentAmber)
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
                    selected -> NoctisColors.AccentAmber
                    enabled -> NoctisColors.TextPrimary.copy(alpha = 0.56f)
                    else -> NoctisColors.TextSecondary.copy(alpha = 0.30f)
                },
                animationSpec = tween(180),
                label = "mode_text_color"
            )

            Column(
                modifier = Modifier
                    .defaultMinSize(minWidth = 72.dp, minHeight = NoctisDimens.MinTouchTarget)
                    .clip(RoundedCornerShape(10.dp))
                    .selectable(
                        selected = selected,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(
                            bounded = true,
                            color = NoctisColors.AccentAmber.copy(alpha = 0.22f)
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
                    text = stringResource(NoctisStringMapper.captureModeRes(mode)).uppercase(),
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
                        .background(NoctisColors.AccentAmber)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BottomThumbBar(
    captureMode: CaptureMode,
    isCapturing: Boolean,
    isRecordingVideo: Boolean,
    hasFrontCamera: Boolean,
    lastPhotoThumbnail: Bitmap?,
    onGalleryClick: () -> Unit,
    onGalleryLongClick: () -> Unit = onGalleryClick,
    onGalleryThumbBoundsChanged: (left: Float, top: Float, right: Float, bottom: Float) -> Unit = { _, _, _, _ -> },
    onShutterClick: () -> Unit,
    onFlipClick: () -> Unit,
    pendingDevelopCount: Int = 0
) {
    val secondaryEnabled = !isRecordingVideo && !isCapturing

    // Thumbnail pop-in spring whenever a newly captured photo arrives
    val thumbPopScale = remember { Animatable(1f) }
    LaunchedEffect(lastPhotoThumbnail) {
        if (lastPhotoThumbnail != null) {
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
        targetValue = if (isRecordingVideo) 28.dp else NoctisDimens.ShutterInnerSize,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
        label = "shutter_inner_size"
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecordingVideo) 8.dp else NoctisDimens.ShutterInnerSize / 2,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 440f),
        label = "shutter_inner_corner"
    )
    val innerColor by animateColorAsState(
        targetValue = when {
            captureMode == CaptureMode.VIDEO -> NoctisColors.AccentShutterRed
            isCapturing -> NoctisColors.AccentAmber
            else -> NoctisColors.TextPrimary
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
            .padding(horizontal = NoctisDimens.SpaceXl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val thumbImage = remember(lastPhotoThumbnail) { lastPhotoThumbnail?.asImageBitmap() }
        val galleryLongClickLabel = stringResource(R.string.cd_gallery_long_press)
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
            if (thumbImage != null) {
                Image(
                    bitmap = thumbImage,
                    contentDescription = stringResource(R.string.cd_gallery),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.PhotoLibrary,
                    contentDescription = stringResource(R.string.cd_gallery),
                    tint = if (secondaryEnabled) NoctisColors.TextPrimary else NoctisColors.TextSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
            if (pendingDevelopCount > 0) {
                CircularProgressIndicator(
                    color = NoctisColors.AccentAmber,
                    trackColor = Color.Black.copy(alpha = 0.35f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        val shutterCd = when {
            captureMode == CaptureMode.VIDEO && isRecordingVideo -> stringResource(R.string.cd_shutter_video_stop)
            captureMode == CaptureMode.VIDEO -> stringResource(R.string.cd_shutter_video_start)
            else -> stringResource(R.string.cd_shutter)
        }
        Box(
            modifier = Modifier
                .size(NoctisDimens.ShutterOuterSize)
                .clip(CircleShape)
                .border(3.dp, NoctisColors.TextPrimary, CircleShape)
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
                    .background(innerColor)
            )
        }

        val flipEnabled = hasFrontCamera && secondaryEnabled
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
                        flipTargetRotation += 180f
                        onFlipClick()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Cached,
                contentDescription = stringResource(R.string.cd_flip_camera),
                tint = if (flipEnabled) NoctisColors.TextPrimary else NoctisColors.TextSecondary,
                modifier = Modifier
                    .size(26.dp)
                    .rotate(flipRotation)
            )
        }
    }
}
