package com.aex.noctis.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.PhotoAspectRatio
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.domain.model.TimerOption
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import kotlin.math.roundToInt

/**
 * Samsung One UI 7 inspired Bottom "Flying Menu" Quick Control Card (`2x4` grid + expandable
 * Inline Persistent EV Ruler) positioned strictly inside the one-handed bottom thumb zone.
 * Zero horizontal scrolling required; all 8 controls are 1-tap reachable (`>= 56dp` targets).
 */
@Composable
fun QuickControlTray(
    captureMode: CaptureMode,
    flashMode: FlashMode,
    photoAspectRatio: PhotoAspectRatio,
    timerOption: TimerOption,
    exposureOffset: Int,
    evRange: IntRange,
    gridEnabled: Boolean,
    signatureFrame: SignatureFrameConfig,
    videoQuality: VideoQualityOption,
    proModeEnabled: Boolean,
    onCycleFlash: () -> Unit,
    onCyclePhotoAspectRatio: () -> Unit,
    onCycleTimer: () -> Unit,
    onExposureOffsetChange: (Int) -> Unit,
    onToggleGrid: () -> Unit,
    onCycleSignatureFrame: () -> Unit,
    onCycleVideoQuality: () -> Unit,
    onToggleProMode: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var showEvRuler by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = NoctisColors.SurfaceElevated.copy(alpha = 0.96f),
        border = BorderStroke(0.75.dp, NoctisColors.DividerSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            // Optional persistent EV slider expanding cleanly inside the Flying Card
            AnimatedVisibility(
                visible = showEvRuler,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    InlineEvRulerBar(
                        exposureOffset = exposureOffset,
                        evRange = evRange,
                        onExposureOffsetChange = onExposureOffsetChange
                    )
                    HorizontalDivider(
                        color = NoctisColors.DividerSubtle.copy(alpha = 0.7f),
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }

            // Row 1: Flash | Rasio (or Kualitas in Video) | Timer | EV
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickTrayTile(
                    icon = when (flashMode) {
                        FlashMode.OFF -> Icons.Outlined.FlashOff
                        FlashMode.AUTO -> Icons.Outlined.FlashAuto
                        FlashMode.ON -> Icons.Outlined.FlashOn
                    },
                    label = stringResource(R.string.tray_flash),
                    value = when (flashMode) {
                        FlashMode.OFF -> stringResource(R.string.flash_off)
                        FlashMode.AUTO -> stringResource(R.string.flash_auto)
                        FlashMode.ON -> stringResource(R.string.flash_on)
                    },
                    active = flashMode != FlashMode.OFF,
                    onClick = onCycleFlash,
                    modifier = Modifier.weight(1f)
                )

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
                        active = photoAspectRatio != PhotoAspectRatio.RATIO_3_4,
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
                    icon = Icons.Outlined.WbSunny,
                    label = stringResource(R.string.tray_ev),
                    value = when {
                        exposureOffset > 0 -> "+$exposureOffset"
                        else -> "$exposureOffset"
                    },
                    active = showEvRuler || exposureOffset != 0,
                    onClick = { showEvRuler = !showEvRuler },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Row 2: Grid+Level | Frame (or disabled in Video) | Mode Pro | Setelan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickTrayTile(
                    icon = Icons.Outlined.GridOn,
                    label = stringResource(R.string.tray_grid),
                    value = stringResource(if (gridEnabled) R.string.state_on else R.string.state_off),
                    active = gridEnabled,
                    onClick = onToggleGrid,
                    modifier = Modifier.weight(1f)
                )

                QuickTrayTile(
                    icon = Icons.Outlined.CropFree,
                    label = stringResource(R.string.tray_frame),
                    value = when {
                        !signatureFrame.enabled -> stringResource(R.string.state_off)
                        signatureFrame.style == SignatureFrameStyle.CLEAN_WHITE -> stringResource(R.string.frame_short_white)
                        else -> stringResource(R.string.frame_short_black)
                    },
                    active = captureMode == CaptureMode.PHOTO && signatureFrame.enabled,
                    enabled = captureMode == CaptureMode.PHOTO,
                    onClick = onCycleSignatureFrame,
                    modifier = Modifier.weight(1f)
                )

                QuickTrayTile(
                    icon = Icons.Outlined.Tune,
                    label = stringResource(R.string.tray_pro),
                    value = stringResource(if (proModeEnabled) R.string.state_on else R.string.state_off),
                    active = proModeEnabled,
                    onClick = onToggleProMode,
                    modifier = Modifier.weight(1f)
                )

                QuickTrayTile(
                    icon = Icons.Outlined.Settings,
                    label = stringResource(R.string.tray_settings),
                    value = "Noctis",
                    active = false,
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun InlineEvRulerBar(
    exposureOffset: Int,
    evRange: IntRange,
    onExposureOffsetChange: (Int) -> Unit
) {
    val minEv = evRange.first.toFloat()
    val maxEv = evRange.last.coerceAtLeast(evRange.first + 1).toFloat()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.WbSunny,
            contentDescription = null,
            tint = NoctisColors.AccentAmber,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (exposureOffset > 0) "+$exposureOffset" else "$exposureOffset",
            style = MaterialTheme.typography.labelMedium,
            color = NoctisColors.AccentAmber
        )
        Spacer(modifier = Modifier.width(8.dp))
        NoctisSlider(
            value = exposureOffset.toFloat().coerceIn(minEv, maxEv),
            onValueChange = { v -> onExposureOffsetChange(v.roundToInt()) },
            valueRange = minEv..maxEv,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 52.dp, minHeight = NoctisDimens.MinTouchTarget)
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = exposureOffset != 0, role = Role.Button) {
                    onExposureOffsetChange(0)
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.action_reset),
                style = MaterialTheme.typography.labelMedium,
                color = if (exposureOffset != 0) NoctisColors.AccentAmber else NoctisColors.TextSecondary.copy(alpha = 0.5f)
            )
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
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active && enabled) NoctisColors.BackgroundPure else NoctisColors.SurfaceElevated,
        border = BorderStroke(
            width = 0.75.dp,
            color = if (active && enabled) NoctisColors.AccentAmber.copy(alpha = 0.65f) else NoctisColors.DividerSubtle
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 58.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    !enabled -> NoctisColors.TextSecondary.copy(alpha = 0.35f)
                    active -> NoctisColors.AccentAmber
                    else -> NoctisColors.TextSecondary
                },
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) NoctisColors.TextSecondary else NoctisColors.TextSecondary.copy(alpha = 0.35f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    !enabled -> NoctisColors.TextSecondary.copy(alpha = 0.35f)
                    active -> NoctisColors.AccentAmber
                    else -> NoctisColors.TextPrimary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
