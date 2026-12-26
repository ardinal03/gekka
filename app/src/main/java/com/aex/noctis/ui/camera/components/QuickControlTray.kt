package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.PhotoAspectRatio
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.domain.model.TimerOption
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * Contextual Leica-style Quick Control Tray expanding smoothly beneath [TopMinimalBar].
 * - Photo mode: Row 1 (`Rasio 3:4/9:16/1:1/Full`, `Timer`, `Grid 3×3`, `Frame`) + sleek `Mode Pro` strip.
 * - Video mode: 4 equal tiles (`Kualitas`, `Timer`, `Grid 3×3`, `Mode Pro`).
 */
@Composable
fun QuickControlTray(
    captureMode: CaptureMode,
    photoAspectRatio: PhotoAspectRatio,
    timerOption: TimerOption,
    gridEnabled: Boolean,
    signatureFrame: SignatureFrameConfig,
    videoQuality: VideoQualityOption,
    proModeEnabled: Boolean,
    onCyclePhotoAspectRatio: () -> Unit,
    onCycleTimer: () -> Unit,
    onToggleGrid: () -> Unit,
    onCycleSignatureFrame: () -> Unit,
    onCycleVideoQuality: () -> Unit,
    onToggleProMode: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = NoctisColors.SurfaceElevated.copy(alpha = 0.96f),
        border = BorderStroke(0.75.dp, NoctisColors.DividerSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NoctisDimens.SpaceXs)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (captureMode == CaptureMode.PHOTO) {
                    QuickTrayTile(
                        icon = Icons.Outlined.AspectRatio,
                        label = stringResource(R.string.tray_ratio),
                        value = when (photoAspectRatio) {
                            PhotoAspectRatio.RATIO_3_4 -> stringResource(R.string.ratio_3_4)
                            PhotoAspectRatio.RATIO_9_16 -> stringResource(R.string.ratio_9_16)
                            PhotoAspectRatio.RATIO_1_1 -> stringResource(R.string.ratio_1_1)
                            PhotoAspectRatio.FULL -> stringResource(R.string.ratio_full)
                        },
                        active = true,
                        onClick = onCyclePhotoAspectRatio,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    QuickTrayTile(
                        icon = Icons.Outlined.HighQuality,
                        label = stringResource(R.string.tray_video_quality),
                        value = when (videoQuality) {
                            VideoQualityOption.UHD_4K_30 -> stringResource(R.string.telemetry_video_4k_30)
                            VideoQualityOption.UHD_4K_60 -> stringResource(R.string.telemetry_video_4k_60)
                            VideoQualityOption.FHD_1080_30 -> stringResource(R.string.telemetry_video_1080_30)
                            VideoQualityOption.FHD_1080_60 -> stringResource(R.string.telemetry_video_1080_60)
                        },
                        active = true,
                        onClick = onCycleVideoQuality,
                        modifier = Modifier.weight(1f)
                    )
                }

                QuickTrayTile(
                    icon = Icons.Outlined.Timer,
                    label = stringResource(R.string.tray_timer),
                    value = when (timerOption) {
                        TimerOption.OFF -> stringResource(R.string.timer_off)
                        TimerOption.THREE_SEC -> stringResource(R.string.timer_3s)
                        TimerOption.TEN_SEC -> stringResource(R.string.timer_10s)
                    },
                    active = timerOption != TimerOption.OFF,
                    onClick = onCycleTimer,
                    modifier = Modifier.weight(1f)
                )

                QuickTrayTile(
                    icon = Icons.Outlined.GridOn,
                    label = stringResource(R.string.tray_grid),
                    value = stringResource(if (gridEnabled) R.string.state_on else R.string.state_off),
                    active = gridEnabled,
                    onClick = onToggleGrid,
                    modifier = Modifier.weight(1f)
                )

                if (captureMode == CaptureMode.PHOTO) {
                    QuickTrayTile(
                        icon = Icons.Outlined.CropFree,
                        label = stringResource(R.string.tray_frame),
                        value = when {
                            !signatureFrame.enabled -> stringResource(R.string.state_off)
                            signatureFrame.style == SignatureFrameStyle.CLEAN_WHITE -> stringResource(R.string.frame_short_white)
                            else -> stringResource(R.string.frame_short_black)
                        },
                        active = signatureFrame.enabled,
                        onClick = onCycleSignatureFrame,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    QuickTrayTile(
                        icon = Icons.Outlined.Tune,
                        label = stringResource(R.string.tray_pro),
                        value = stringResource(if (proModeEnabled) R.string.state_on else R.string.state_off),
                        active = proModeEnabled,
                        onClick = onToggleProMode,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (captureMode == CaptureMode.PHOTO) {
                HorizontalDivider(
                    color = NoctisColors.DividerSubtle.copy(alpha = 0.7f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
                        .clickable(role = Role.Switch, onClick = onToggleProMode)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = if (proModeEnabled) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_pro_mode_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (proModeEnabled) NoctisColors.TextPrimary else NoctisColors.TextSecondary
                        )
                    }
                    Text(
                        text = stringResource(if (proModeEnabled) R.string.state_on else R.string.state_off),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (proModeEnabled) NoctisColors.AccentAmber else NoctisColors.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickTrayTile(
    icon: ImageVector,
    label: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) NoctisColors.BackgroundPure else NoctisColors.SurfaceElevated,
        border = BorderStroke(
            width = 0.75.dp,
            color = if (active) NoctisColors.AccentAmber.copy(alpha = 0.65f) else NoctisColors.DividerSubtle
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 60.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
