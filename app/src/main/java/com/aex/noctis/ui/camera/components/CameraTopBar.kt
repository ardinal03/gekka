package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TimerOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.PhotoAspectRatio
import com.aex.noctis.domain.model.TimerOption
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * Clean Beginner-Friendly Camera Top Bar:
 * - Photo mode: 4 direct 1-tap controls (`Flash` · `Timer` · `Rasio` · `Setelan`).
 * - Video mode: 3 direct 1-tap controls (`Flash` · `Kualitas` · `Setelan`).
 * - Every button meets 48dp minimum touch target with subtle bounded ripples.
 */
@Composable
fun CameraTopBar(
    captureMode: CaptureMode,
    photoAspectRatio: PhotoAspectRatio,
    videoQuality: VideoQualityOption,
    flashMode: FlashMode,
    timerOption: TimerOption,
    controlsEnabled: Boolean,
    onCycleFlash: () -> Unit,
    onCycleTimer: () -> Unit,
    onCycleFormat: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val formatLabel = when {
        captureMode == CaptureMode.PHOTO -> stringResource(NoctisStringMapper.photoAspectRatioRes(photoAspectRatio))
        videoQuality == VideoQualityOption.UHD_4K_30 -> stringResource(R.string.telemetry_video_4k_30)
        videoQuality == VideoQualityOption.UHD_4K_60 -> stringResource(R.string.telemetry_video_4k_60)
        videoQuality == VideoQualityOption.FHD_1080_30 -> stringResource(R.string.telemetry_video_1080_30)
        else -> stringResource(R.string.telemetry_video_1080_60)
    }

    val flashIcon = when (flashMode) {
        FlashMode.OFF -> Icons.Outlined.FlashOff
        FlashMode.AUTO -> Icons.Outlined.FlashAuto
        FlashMode.ON -> Icons.Outlined.FlashOn
    }
    val flashDesc = stringResource(
        when (flashMode) {
            FlashMode.OFF -> R.string.flash_off
            FlashMode.AUTO -> R.string.flash_auto
            FlashMode.ON -> R.string.flash_on
        }
    )

    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.90f),
            offset = Offset(0f, 1.5f),
            blurRadius = 8f
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TopIconAction(
            icon = flashIcon,
            contentDescription = "${stringResource(R.string.tray_flash)}: $flashDesc",
            active = flashMode != FlashMode.OFF,
            enabled = controlsEnabled,
            onClick = onCycleFlash
        )

        if (captureMode == CaptureMode.PHOTO) {
            TopTimerAction(
                timerOption = timerOption,
                enabled = controlsEnabled,
                shadow = textShadow,
                onClick = onCycleTimer
            )
        }

        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 56.dp, minHeight = NoctisDimens.MinTouchTarget)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(
                        bounded = true,
                        color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                    ),
                    enabled = controlsEnabled,
                    role = Role.Button,
                    onClick = onCycleFormat
                )
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = formatLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    shadow = textShadow
                ),
                color = NoctisColors.TextPrimary
            )
        }

        TopIconAction(
            icon = Icons.Outlined.Settings,
            contentDescription = stringResource(R.string.tray_settings),
            active = false,
            enabled = controlsEnabled,
            onClick = onOpenSettings
        )
    }
}

@Composable
private fun TopIconAction(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(NoctisDimens.MinTouchTarget)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    bounded = true,
                    color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                ),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.88f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun TopTimerAction(
    timerOption: TimerOption,
    enabled: Boolean,
    shadow: Shadow,
    onClick: () -> Unit
) {
    val active = timerOption != TimerOption.OFF
    val label = when (timerOption) {
        TimerOption.OFF -> stringResource(R.string.timer_off)
        TimerOption.THREE_SEC -> stringResource(R.string.timer_3s)
        TimerOption.TEN_SEC -> stringResource(R.string.timer_10s)
    }
    Row(
        modifier = Modifier
            .defaultMinSize(minWidth = NoctisDimens.MinTouchTarget, minHeight = NoctisDimens.MinTouchTarget)
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    bounded = true,
                    color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                ),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (active) Icons.Outlined.Timer else Icons.Outlined.TimerOff,
            contentDescription = "${stringResource(R.string.tray_timer)}: $label",
            tint = if (active) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.88f),
            modifier = Modifier.size(21.dp)
        )
        if (active) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    shadow = shadow
                ),
                color = NoctisColors.AccentAmber
            )
        }
    }
}

@Composable
fun StandardModeBanner(text: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NoctisDimens.SpaceXs)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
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

@Composable
fun FeedbackBanner(text: String) {
    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.94f),
            offset = Offset(0f, 1.5f),
            blurRadius = 9f
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = NoctisDimens.SpaceXs)
            .padding(horizontal = 24.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                shadow = textShadow
            ),
            color = NoctisColors.AccentAmber
        )
    }
}
