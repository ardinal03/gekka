package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
 * Samsung One UI 7 inspired Active-Only Whisper Top Status Strip:
 * - Zero reachable buttons up top (all interactive controls live in the bottom thumb zone).
 * - Shows a whisper-subtle format label (`3:4` / `4K 30`) and ONLY surfaces active overrides
 *   (`⚡ Auto/On`, `⏱ 3d/10d`, `EV +1`, `Frame`, `PRO`). Tapping any chip opens the bottom Flying Menu.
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

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(NoctisDimens.PillCorner))
                .clickable(enabled = controlsEnabled, role = Role.Button, onClick = onOpenFlyingMenu)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatLabel,
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.TextSecondary
            )

            if (flashMode != FlashMode.OFF) {
                WhisperChip(
                    icon = if (flashMode == FlashMode.ON) Icons.Outlined.FlashOn else Icons.Outlined.FlashAuto,
                    text = stringResource(if (flashMode == FlashMode.ON) R.string.flash_on else R.string.flash_auto)
                )
            }

            if (timerOption != TimerOption.OFF) {
                WhisperChip(
                    icon = Icons.Outlined.Timer,
                    text = stringResource(
                        if (timerOption == TimerOption.THREE_SEC) R.string.timer_3s else R.string.timer_10s
                    )
                )
            }

            if (exposureOffset != 0) {
                WhisperChip(
                    icon = Icons.Outlined.WbSunny,
                    text = if (exposureOffset > 0) "+$exposureOffset" else "$exposureOffset"
                )
            }

            if (captureMode == CaptureMode.PHOTO && signatureFrame.enabled) {
                WhisperChip(
                    icon = Icons.Outlined.CropFree,
                    text = stringResource(R.string.tray_frame)
                )
            }

            if (proModeEnabled) {
                WhisperChip(icon = null, text = "PRO")
            }
        }
    }
}

@Composable
private fun WhisperChip(icon: ImageVector?, text: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = NoctisColors.SurfaceElevated.copy(alpha = 0.85f),
        border = BorderStroke(0.75.dp, NoctisColors.AccentAmber.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = NoctisColors.AccentAmber,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.AccentAmber
            )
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
