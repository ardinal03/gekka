package com.aex.noctis.ui.camera.components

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
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.TimerOption
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

@Composable
fun TopMinimalBar(
    activePresetName: String,
    flashMode: FlashMode,
    timerOption: TimerOption,
    controlsEnabled: Boolean = true,
    onFlashClick: () -> Unit,
    onTimerClick: () -> Unit,
    onPresetBadgeClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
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
                        !controlsEnabled -> NoctisColors.TextSecondary
                        flashMode == FlashMode.OFF -> NoctisColors.TextPrimary
                        else -> NoctisColors.AccentAmber
                    }
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = NoctisDimens.MinTouchTarget,
                        minHeight = NoctisDimens.MinTouchTarget
                    )
                    .clip(RoundedCornerShape(NoctisDimens.PillCorner))
                    .clickable(enabled = controlsEnabled, role = Role.Button, onClick = onTimerClick),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(NoctisDimens.PillCorner),
                    color = NoctisColors.SurfacePill
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = stringResource(R.string.cd_timer),
                            tint = if (timerOption == TimerOption.OFF || !controlsEnabled) {
                                NoctisColors.TextSecondary
                            } else {
                                NoctisColors.AccentAmber
                            },
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when (timerOption) {
                                TimerOption.OFF -> stringResource(R.string.timer_off)
                                TimerOption.THREE_SEC -> stringResource(R.string.timer_3s)
                                TimerOption.TEN_SEC -> stringResource(R.string.timer_10s)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (controlsEnabled) NoctisColors.TextPrimary else NoctisColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
                .padding(horizontal = 4.dp)
                .clip(RoundedCornerShape(NoctisDimens.PillCorner))
                .clickable(role = Role.Button, onClick = onPresetBadgeClick),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(NoctisDimens.PillCorner),
                color = NoctisColors.SurfacePill,
                border = BorderStroke(1.dp, NoctisColors.AccentAmber.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(NoctisColors.AccentAmber)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = activePresetName,
                        style = MaterialTheme.typography.labelMedium,
                        color = NoctisColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                    tint = if (controlsEnabled) NoctisColors.TextPrimary else NoctisColors.TextSecondary
                )
            }
        }
    }
}

@Composable
fun StandardModeBanner(text: String, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = NoctisColors.SurfaceElevated.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, NoctisColors.DividerSubtle),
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
            border = BorderStroke(1.dp, NoctisColors.AccentAmber.copy(alpha = 0.6f))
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
