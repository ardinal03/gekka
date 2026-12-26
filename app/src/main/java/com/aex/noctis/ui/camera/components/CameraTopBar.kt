package com.aex.noctis.ui.camera.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.PhotoAspectRatio
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * Ultra-minimal 3-slot Leica Top Matte Bar:
 * `[ Flash ]` — `[ 3:4 · 12MP ▾ / 4K 30 ▾ ]` — `[ Settings ]`.
 * All controls meet Android 48dp minimum touch target guidelines.
 */
@Composable
fun TopMinimalBar(
    captureMode: CaptureMode,
    photoAspectRatio: PhotoAspectRatio,
    videoQuality: VideoQualityOption,
    flashMode: FlashMode,
    isQuickTrayOpen: Boolean,
    hasActiveQuickOverrides: Boolean,
    controlsEnabled: Boolean = true,
    onFlashClick: () -> Unit,
    onQuickTrayToggle: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isQuickTrayOpen) 180f else 0f,
        label = "quick_tray_chevron"
    )
    val telemetryLabel = when {
        captureMode == CaptureMode.PHOTO -> when (photoAspectRatio) {
            PhotoAspectRatio.RATIO_3_4 -> stringResource(R.string.telemetry_photo_3_4)
            PhotoAspectRatio.RATIO_9_16 -> stringResource(R.string.telemetry_photo_9_16)
            PhotoAspectRatio.RATIO_1_1 -> stringResource(R.string.telemetry_photo_1_1)
            PhotoAspectRatio.FULL -> stringResource(R.string.telemetry_photo_full)
        }
        videoQuality == VideoQualityOption.UHD_4K_30 -> stringResource(R.string.telemetry_video_4k_30)
        videoQuality == VideoQualityOption.UHD_4K_60 -> stringResource(R.string.telemetry_video_4k_60)
        videoQuality == VideoQualityOption.FHD_1080_30 -> stringResource(R.string.telemetry_video_1080_30)
        else -> stringResource(R.string.telemetry_video_1080_60)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            IconButton(
                onClick = onFlashClick,
                enabled = controlsEnabled,
                modifier = Modifier.size(NoctisDimens.MinTouchTarget)
            ) {
                Icon(
                    imageVector = when (flashMode) {
                        FlashMode.OFF -> Icons.Outlined.FlashOff
                        FlashMode.AUTO -> Icons.Outlined.FlashAuto
                        FlashMode.ON -> Icons.Outlined.FlashOn
                    },
                    contentDescription = stringResource(R.string.cd_flash),
                    tint = when {
                        !controlsEnabled -> NoctisColors.TextSecondary.copy(alpha = 0.5f)
                        flashMode == FlashMode.OFF -> NoctisColors.TextPrimary
                        else -> NoctisColors.AccentAmber
                    }
                )
            }
        }

        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 112.dp, minHeight = NoctisDimens.MinTouchTarget)
                .clip(RoundedCornerShape(NoctisDimens.PillCorner))
                .clickable(
                    enabled = controlsEnabled,
                    role = Role.Button,
                    onClick = onQuickTrayToggle
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(NoctisDimens.PillCorner),
                color = if (isQuickTrayOpen) NoctisColors.SurfaceElevated else NoctisColors.SurfacePill,
                border = BorderStroke(
                    width = 0.75.dp,
                    color = if (isQuickTrayOpen || hasActiveQuickOverrides) {
                        NoctisColors.AccentAmber.copy(alpha = 0.65f)
                    } else {
                        NoctisColors.DividerSubtle
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasActiveQuickOverrides) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(NoctisColors.AccentAmber)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = telemetryLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (controlsEnabled) NoctisColors.TextPrimary else NoctisColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Outlined.ExpandMore,
                        contentDescription = stringResource(R.string.cd_quick_tray),
                        tint = if (isQuickTrayOpen) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(chevronRotation)
                    )
                }
            }
        }

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd
        ) {
            IconButton(
                onClick = onSettingsClick,
                enabled = controlsEnabled,
                modifier = Modifier.size(NoctisDimens.MinTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.cd_settings),
                    tint = if (controlsEnabled) NoctisColors.TextPrimary else NoctisColors.TextSecondary.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
fun StandardModeBanner(text: String, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = NoctisColors.SurfaceElevated.copy(alpha = 0.94f),
        border = BorderStroke(0.75.dp, NoctisColors.DividerSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NoctisDimens.SpaceXs)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = NoctisColors.TextPrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(NoctisDimens.MinTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_dismiss),
                    tint = NoctisColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun FeedbackBanner(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NoctisDimens.SpaceXs),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(NoctisDimens.PillCorner),
            color = NoctisColors.SurfaceElevated.copy(alpha = 0.95f),
            border = BorderStroke(0.75.dp, NoctisColors.AccentAmber.copy(alpha = 0.65f))
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.AccentAmber,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}
