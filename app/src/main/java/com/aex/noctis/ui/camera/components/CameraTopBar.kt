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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WbSunny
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
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.TimerOption
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * 100% Background-Free Whisper Top Status Strip:
 * - Bare format label (`3:4` / `4K 30`) + active Warm Amber override tokens with crisp drop shadow.
 */
@Composable
fun WhisperTopStatusStrip(
    captureMode: CaptureMode,
    photoAspectRatio: PhotoAspectRatio,
    videoQuality: VideoQualityOption,
    flashMode: FlashMode,
    timerOption: TimerOption,
    exposureOffset: Int,
    signatureFrame: SignatureFrameConfig,
    proModeEnabled: Boolean,
    controlsEnabled: Boolean,
    onOpenFlyingMenu: () -> Unit
) {
    val formatLabel = when {
        captureMode == CaptureMode.PHOTO -> when (photoAspectRatio) {
            PhotoAspectRatio.RATIO_3_4 -> stringResource(R.string.ratio_3_4)
            PhotoAspectRatio.RATIO_9_16 -> stringResource(R.string.ratio_9_16)
            PhotoAspectRatio.RATIO_1_1 -> stringResource(R.string.ratio_1_1)
            PhotoAspectRatio.FULL -> stringResource(R.string.ratio_full)
        }
        videoQuality == VideoQualityOption.UHD_4K_30 -> stringResource(R.string.telemetry_video_4k_30)
        videoQuality == VideoQualityOption.UHD_4K_60 -> stringResource(R.string.telemetry_video_4k_60)
        videoQuality == VideoQualityOption.FHD_1080_30 -> stringResource(R.string.telemetry_video_1080_30)
        else -> stringResource(R.string.telemetry_video_1080_60)
    }

    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.90f),
            offset = Offset(0f, 1.5f),
            blurRadius = 8f
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(
                        bounded = true,
                        color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                    ),
                    enabled = controlsEnabled,
                    role = Role.Button,
                    onClick = onOpenFlyingMenu
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatLabel,
                style = MaterialTheme.typography.labelMedium.copy(shadow = textShadow),
                color = NoctisColors.TextPrimary.copy(alpha = 0.84f)
            )

            if (flashMode != FlashMode.OFF) {
                WhisperToken(
                    icon = if (flashMode == FlashMode.ON) Icons.Outlined.FlashOn else Icons.Outlined.FlashAuto,
                    text = stringResource(if (flashMode == FlashMode.ON) R.string.flash_on else R.string.flash_auto),
                    shadow = textShadow
                )
            }

            if (timerOption != TimerOption.OFF) {
                WhisperToken(
                    icon = Icons.Outlined.Timer,
                    text = stringResource(
                        if (timerOption == TimerOption.THREE_SEC) R.string.timer_3s else R.string.timer_10s
                    ),
                    shadow = textShadow
                )
            }

            if (exposureOffset != 0) {
                WhisperToken(
                    icon = Icons.Outlined.WbSunny,
                    text = if (exposureOffset > 0) "+$exposureOffset" else "$exposureOffset",
                    shadow = textShadow
                )
            }

            if (captureMode == CaptureMode.PHOTO && signatureFrame.enabled) {
                WhisperToken(
                    icon = Icons.Outlined.CropFree,
                    text = stringResource(R.string.tray_frame),
                    shadow = textShadow
                )
            }

            if (proModeEnabled) {
                WhisperToken(icon = null, text = "PRO", shadow = textShadow)
            }
        }
    }
}

@Composable
private fun WhisperToken(
    icon: ImageVector?,
    text: String,
    shadow: Shadow
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = NoctisColors.AccentAmber,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(shadow = shadow),
            color = NoctisColors.AccentAmber
        )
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
