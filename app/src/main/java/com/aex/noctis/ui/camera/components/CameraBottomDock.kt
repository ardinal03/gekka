package com.aex.noctis.ui.camera.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * Samsung One UI 7 Bottom Thumb Hub Row 1:
 * - Left: Sleek active Look Pill (`● Kyoto Night ⌃`) opening the inline Filter Studio ([LookDrawer]).
 * - Right: `48dp` Flying Menu button (`⊞`) opening the bottom `2x4` [QuickControlTray] with an
 *   Amber active indicator dot whenever Flash/Timer/EV/Grid/Frame/Pro overrides are active.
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
                .clip(RoundedCornerShape(NoctisDimens.PillCorner))
                .clickable(role = Role.Button, onClick = onToggleLookDrawer),
            contentAlignment = Alignment.CenterStart
        ) {
            Surface(
                shape = RoundedCornerShape(NoctisDimens.PillCorner),
                color = NoctisColors.SurfaceElevated,
                border = BorderStroke(
                    width = 0.75.dp,
                    color = if (isLookDrawerOpen) {
                        NoctisColors.AccentAmber
                    } else {
                        NoctisColors.AccentAmber.copy(alpha = 0.5f)
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(NoctisColors.AccentAmber)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = activePresetName,
                        style = MaterialTheme.typography.labelMedium,
                        color = NoctisColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.Outlined.ExpandLess,
                        contentDescription = stringResource(R.string.cd_look_drawer),
                        tint = NoctisColors.AccentAmber,
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(chevronRotation)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // One UI 7 Flying Quick Menu Trigger (⊞)
        Surface(
            shape = CircleShape,
            color = if (isQuickTrayOpen) NoctisColors.BackgroundPure else NoctisColors.SurfaceElevated,
            border = BorderStroke(
                width = 0.75.dp,
                color = when {
                    isQuickTrayOpen -> NoctisColors.AccentAmber
                    hasActiveQuickOverrides -> NoctisColors.AccentAmber.copy(alpha = 0.55f)
                    else -> NoctisColors.DividerSubtle
                }
            ),
            modifier = Modifier
                .size(NoctisDimens.MinTouchTarget)
                .clip(CircleShape)
                .clickable(enabled = quickMenuEnabled, role = Role.Button, onClick = onToggleQuickTray)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Apps,
                    contentDescription = stringResource(R.string.cd_flying_menu),
                    tint = when {
                        !quickMenuEnabled -> NoctisColors.TextSecondary.copy(alpha = 0.4f)
                        isQuickTrayOpen || hasActiveQuickOverrides -> NoctisColors.AccentAmber
                        else -> NoctisColors.TextPrimary
                    },
                    modifier = Modifier.size(20.dp)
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
}

/**
 * Centered Samsung One UI 7 style `[ Foto | Video ]` segmented pill right above the Shutter.
 */
@Composable
fun CenteredModeRow(
    activeMode: CaptureMode,
    enabled: Boolean,
    onSelectMode: (CaptureMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = NoctisColors.SurfaceElevated,
        border = BorderStroke(0.75.dp, NoctisColors.DividerSubtle)
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CaptureMode.entries.forEach { mode ->
                val selected = mode == activeMode
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 76.dp, minHeight = 40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) NoctisColors.BackgroundPure else Color.Transparent)
                        .border(
                            width = if (selected) 0.75.dp else 0.dp,
                            color = if (selected) NoctisColors.AccentAmber.copy(alpha = 0.65f) else Color.Transparent,
                            shape = RoundedCornerShape(20.dp)
                        )
                        .selectable(
                            selected = selected,
                            enabled = enabled,
                            role = Role.Tab,
                            onClick = { onSelectMode(mode) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(NoctisStringMapper.captureModeRes(mode)),
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            selected -> NoctisColors.AccentAmber
                            enabled -> NoctisColors.TextSecondary
                            else -> NoctisColors.TextSecondary.copy(alpha = 0.4f)
                        },
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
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
        Surface(
            shape = CircleShape,
            color = NoctisColors.SurfaceElevated,
            border = BorderStroke(
                width = 0.75.dp,
                color = if (thumbImage != null && secondaryEnabled) {
                    NoctisColors.AccentAmber.copy(alpha = 0.7f)
                } else {
                    NoctisColors.DividerSubtle
                }
            ),
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .combinedClickable(
                    enabled = secondaryEnabled,
                    role = Role.Button,
                    onClick = onGalleryClick,
                    onLongClick = onGalleryLongClick
                )
        ) {
            Box(contentAlignment = Alignment.Center) {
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
        Surface(
            shape = CircleShape,
            color = NoctisColors.SurfaceElevated,
            border = BorderStroke(0.75.dp, NoctisColors.DividerSubtle),
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .clickable(enabled = flipEnabled, role = Role.Button, onClick = onFlipClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Cameraswitch,
                    contentDescription = stringResource(R.string.cd_flip_camera),
                    tint = if (flipEnabled) NoctisColors.TextPrimary else NoctisColors.TextSecondary
                )
            }
        }
    }
}
