package com.aex.noctis.ui.camera.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

@Composable
fun PresetTaglineBar(
    tagline: String,
    onOpenTweak: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = tagline,
            style = MaterialTheme.typography.bodyMedium,
            color = NoctisColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(NoctisDimens.SpaceSm))
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 76.dp, minHeight = NoctisDimens.MinTouchTarget)
                .clip(RoundedCornerShape(NoctisDimens.PillCorner))
                .clickable(role = Role.Button, onClick = onOpenTweak),
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                shape = RoundedCornerShape(NoctisDimens.PillCorner),
                color = NoctisColors.SurfacePill,
                border = BorderStroke(1.dp, NoctisColors.DividerSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.action_tweak),
                        tint = NoctisColors.AccentAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_tweak),
                        style = MaterialTheme.typography.labelMedium,
                        color = NoctisColors.TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun ModeToggleRow(
    activeMode: CaptureMode,
    enabled: Boolean = true,
    onSelectMode: (CaptureMode) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CaptureMode.entries.forEach { mode ->
            val selected = mode == activeMode
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 80.dp, minHeight = NoctisDimens.MinTouchTarget)
                    .clip(RoundedCornerShape(NoctisDimens.PillCorner))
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
                    style = MaterialTheme.typography.titleMedium,
                    color = when {
                        selected -> NoctisColors.AccentAmber
                        enabled -> NoctisColors.TextSecondary
                        else -> NoctisColors.TextSecondary.copy(alpha = 0.4f)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun BottomThumbBar(
    captureMode: CaptureMode,
    isCapturing: Boolean,
    isRecordingVideo: Boolean,
    hasFrontCamera: Boolean,
    lastPhotoThumbnail: Bitmap?,
    onGalleryClick: () -> Unit,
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
                width = 1.dp,
                color = if (thumbImage != null && secondaryEnabled) {
                    NoctisColors.AccentAmber.copy(alpha = 0.7f)
                } else {
                    NoctisColors.DividerSubtle
                }
            ),
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .clickable(enabled = secondaryEnabled, role = Role.Button, onClick = onGalleryClick)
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
            border = BorderStroke(1.dp, NoctisColors.DividerSubtle),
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
