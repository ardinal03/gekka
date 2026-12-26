package com.aex.noctis.ui.camera.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
 * Seamless Zero-Pill Bottom Thumb Hub Row 1 (above Shutter):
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
        label = "look_drawer_chevron"
    )
    val labelShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.72f),
            offset = Offset(0f, 1.5f),
            blurRadius = 6f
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
                .clickable(role = Role.Button, onClick = onToggleLookDrawer)
                .padding(horizontal = 4.dp),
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
                .clickable(enabled = quickMenuEnabled, role = Role.Button, onClick = onToggleQuickTray),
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
 * - Pure editorial uppercase typography (`FOTO     VIDEO`) with a crisp `14dp x 2dp` Warm Amber
 *   underline beneath the active mode. Zero capsules, zero borders, generous `48dp` touch targets.
 */
@Composable
fun BottomModeRow(
    activeMode: CaptureMode,
    enabled: Boolean,
    onSelectMode: (CaptureMode) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CaptureMode.entries.forEach { mode ->
            val selected = mode == activeMode
            Column(
                modifier = Modifier
                    .defaultMinSize(minWidth = 72.dp, minHeight = NoctisDimens.MinTouchTarget)
                    .selectable(
                        selected = selected,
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
                        letterSpacing = 1.4.sp
                    ),
                    color = when {
                        selected -> NoctisColors.AccentAmber
                        enabled -> NoctisColors.TextPrimary.copy(alpha = 0.46f)
                        else -> NoctisColors.TextSecondary.copy(alpha = 0.30f)
                    }
                )
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(2.dp)
                        .background(if (selected) NoctisColors.AccentAmber else Color.Transparent)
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
    onShutterClick: () -> Unit,
    onFlipClick: () -> Unit
) {
    val secondaryEnabled = !isRecordingVideo && !isCapturing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceXl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val thumbImage = remember(lastPhotoThumbnail) { lastPhotoThumbnail?.asImageBitmap() }
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .combinedClickable(
                    enabled = secondaryEnabled,
                    role = Role.Button,
                    onClick = onGalleryClick,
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
                    tint = if (secondaryEnabled) NoctisColors.TextPrimary else NoctisColors.TextSecondary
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
                .clickable(enabled = !isCapturing, role = Role.Button, onClick = onShutterClick),
            contentAlignment = Alignment.Center
        ) {
            val innerColor = when {
                captureMode == CaptureMode.VIDEO -> NoctisColors.AccentShutterRed
                isCapturing -> NoctisColors.AccentAmber
                else -> NoctisColors.TextPrimary
            }
            val innerShape = if (isRecordingVideo) RoundedCornerShape(8.dp) else CircleShape
            val innerSize = if (isRecordingVideo) 28.dp else NoctisDimens.ShutterInnerSize
            Box(
                modifier = Modifier
                    .size(innerSize)
                    .clip(innerShape)
                    .background(innerColor)
            )
        }

        val flipEnabled = hasFrontCamera && secondaryEnabled
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(enabled = flipEnabled, role = Role.Button, onClick = onFlipClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Cameraswitch,
                contentDescription = stringResource(R.string.cd_flip_camera),
                tint = if (flipEnabled) NoctisColors.TextPrimary else NoctisColors.TextSecondary
            )
        }
    }
}
