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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.GridOn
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
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import kotlin.math.roundToInt

/**
 * Slim 1-Row Quick Control Strip (unique camera aids not duplicated in [CameraTopBar]):
 * - Photo: `Terang` (+ expandable inline EV slider) · `Garis & Level` · `Frame` · `×` close.
 * - Video: `Terang` · `Garis & Level` · `×` close (hides photo-only `Frame`).
 */
@Composable
fun QuickControlTray(
    captureMode: CaptureMode,
    exposureOffset: Int,
    baselineExposureOffset: Int,
    evRange: IntRange,
    gridEnabled: Boolean,
    signatureFrame: SignatureFrameConfig,
    onExposureOffsetChange: (Int) -> Unit,
    onToggleGrid: () -> Unit,
    onCycleSignatureFrame: () -> Unit,
    onClose: () -> Unit
) {
    var showEvRuler by remember { mutableStateOf(false) }
    val relativeEv = exposureOffset - baselineExposureOffset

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
                baselineExposureOffset = baselineExposureOffset,
                evRange = evRange,
                onExposureOffsetChange = onExposureOffsetChange
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickTrayTile(
                icon = Icons.Outlined.WbSunny,
                label = stringResource(R.string.tray_ev),
                value = if (relativeEv > 0) "+$relativeEv" else "$relativeEv",
                active = showEvRuler || relativeEv != 0,
                onClick = { showEvRuler = !showEvRuler },
                modifier = Modifier.weight(1f)
            )

            QuickTrayTile(
                icon = Icons.Outlined.GridOn,
                label = stringResource(R.string.tray_grid),
                value = stringResource(if (gridEnabled) R.string.noctis_state_on else R.string.noctis_state_off),
                active = gridEnabled,
                onClick = onToggleGrid,
                modifier = Modifier.weight(1f)
            )

            if (captureMode == CaptureMode.PHOTO) {
                QuickTrayTile(
                    icon = Icons.Outlined.CropFree,
                    label = stringResource(R.string.tray_frame),
                    value = when {
                        !signatureFrame.enabled -> stringResource(R.string.noctis_state_off)
                        signatureFrame.style == SignatureFrameStyle.CLEAN_WHITE -> stringResource(R.string.frame_short_white)
                        else -> stringResource(R.string.frame_short_black)
                    },
                    active = signatureFrame.enabled,
                    onClick = onCycleSignatureFrame,
                    modifier = Modifier.weight(1f)
                )
            }

            QuickTrayCloseButton(onClick = onClose)
        }
    }
}

@Composable
private fun QuickTrayCloseButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1.0f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 560f),
        label = "quick_close_scale"
    )
    Box(
        modifier = Modifier
            .size(NoctisDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = NoctisColors.AccentAmber.copy(alpha = 0.24f)),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.cd_dismiss),
            tint = NoctisColors.TextPrimary.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun InlineEvRulerBar(
    exposureOffset: Int,
    baselineExposureOffset: Int,
    evRange: IntRange,
    onExposureOffsetChange: (Int) -> Unit
) {
    val minEv = evRange.first.toFloat()
    val maxEv = evRange.last.coerceAtLeast(evRange.first + 1).toFloat()
    val relativeEv = exposureOffset - baselineExposureOffset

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
            text = if (relativeEv > 0) "+$relativeEv" else "$relativeEv",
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
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = NoctisColors.AccentAmber.copy(alpha = 0.28f)),
                    enabled = relativeEv != 0,
                    role = Role.Button
                ) {
                    onExposureOffsetChange(baselineExposureOffset)
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.action_reset),
                style = MaterialTheme.typography.labelMedium,
                color = if (relativeEv != 0) NoctisColors.AccentAmber else NoctisColors.TextSecondary.copy(alpha = 0.5f)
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
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tileScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1.0f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 560f),
        label = "quick_tile_scale"
    )
    val tileBg by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(180),
        label = "quick_tile_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.85f),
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
            .clip(RoundedCornerShape(10.dp))
            .background(tileBg)
            .clickable(
                interactionSource = interaction,
                indication = ripple(
                    bounded = true,
                    color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                ),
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
