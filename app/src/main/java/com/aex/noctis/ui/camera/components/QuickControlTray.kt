package com.aex.noctis.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
 * Seamless Full-Width Zero-Pill Bottom Flying Menu (`2x4` grid + expandable Inline EV Ruler):
 * - Melts edge-to-edge into the bottom AMOLED gradient veil with zero floating card borders.
 * - Active tiles receive a soft matte tint (`White 8%`) + Warm Amber `#E5A93B` icon & readout.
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        AnimatedVisibility(
            visible = showEvRuler,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            InlineEvRulerBar(
                exposureOffset = exposureOffset,
                evRange = evRange,
                onExposureOffsetChange = onExposureOffsetChange
            )
        }

        // Row 1: Flash | Rasio (or Kualitas in Video) | Timer | EV
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                value = if (exposureOffset > 0) "+$exposureOffset" else "$exposureOffset",
                active = showEvRuler || exposureOffset != 0,
                onClick = { showEvRuler = !showEvRuler },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Row 2: Grid+Level | Frame | Mode Pro | Setelan
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            QuickTrayTile(
                icon = Icons.Outlined.GridOn,
                label = stringResource(R.string.tray_grid),
                value = stringResource(if (gridEnabled) R.string.noctis_state_on else R.string.noctis_state_off),
                active = gridEnabled,
                onClick = onToggleGrid,
                modifier = Modifier.weight(1f)
            )

            QuickTrayTile(
                icon = Icons.Outlined.CropFree,
                label = stringResource(R.string.tray_frame),
                value = when {
                    !signatureFrame.enabled -> stringResource(R.string.noctis_state_off)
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
                value = stringResource(if (proModeEnabled) R.string.noctis_state_on else R.string.noctis_state_off),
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
            .padding(horizontal = 4.dp),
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
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = false, radius = 26.dp, color = NoctisColors.AccentAmber.copy(alpha = 0.28f)),
                    enabled = exposureOffset != 0,
                    role = Role.Button
                ) {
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tileScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1.0f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 560f),
        label = "quick_tile_scale"
    )
    val tileBg by animateColorAsState(
        targetValue = if (active && enabled) Color.White.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(180),
        label = "quick_tile_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            !enabled -> NoctisColors.TextSecondary.copy(alpha = 0.35f)
            active -> NoctisColors.AccentAmber
            else -> NoctisColors.TextPrimary.copy(alpha = 0.85f)
        },
        animationSpec = tween(180),
        label = "quick_tile_tint"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 58.dp)
            .graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
            .clip(RoundedCornerShape(8.dp))
            .background(tileBg)
            .clickable(
                interactionSource = interaction,
                indication = ripple(
                    bounded = false,
                    radius = 30.dp,
                    color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                ),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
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
