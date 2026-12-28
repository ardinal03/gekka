package com.aex.noctis.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.GridOn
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.GrainLevel
import com.aex.noctis.domain.model.OpticalFxState
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import kotlin.math.roundToInt

private data class QuickTileSpec(
    val icon: ImageVector,
    val label: String,
    val value: String,
    val active: Boolean,
    val onClick: () -> Unit
)

/**
 * Symmetrical 3-Column (`3×2`) Quick Control Grid (`⊞` menu):
 * - Every tile occupies an identical 1/3 column width across both rows (`Terang`, `Garis & Level`,
 *   Photo-only `Frame`, contextual preset `Grain`/`Glow`, & `Mode Pro`).
 */
@Composable
fun QuickControlTray(
    captureMode: CaptureMode,
    exposureOffset: Int,
    baselineExposureOffset: Int,
    evRange: IntRange,
    gridEnabled: Boolean,
    signatureFrame: SignatureFrameConfig,
    proModeEnabled: Boolean,
    opticalFx: OpticalFxState,
    showGrain: Boolean,
    showGlow: Boolean,
    onExposureOffsetChange: (Int) -> Unit,
    onToggleGrid: () -> Unit,
    onCycleSignatureFrame: () -> Unit,
    onToggleProMode: () -> Unit,
    onCycleGrain: () -> Unit,
    onToggleGlow: () -> Unit
) {
    var showEvRuler by remember { mutableStateOf(false) }
    val relativeEv = exposureOffset - baselineExposureOffset

    val tiles = buildList {
        add(
            QuickTileSpec(
                icon = Icons.Outlined.WbSunny,
                label = stringResource(R.string.tray_ev),
                value = if (relativeEv > 0) "+$relativeEv" else "$relativeEv",
                active = showEvRuler || relativeEv != 0,
                onClick = { showEvRuler = !showEvRuler }
            )
        )
        add(
            QuickTileSpec(
                icon = Icons.Outlined.GridOn,
                label = stringResource(R.string.tray_grid),
                value = stringResource(if (gridEnabled) R.string.noctis_state_on else R.string.noctis_state_off),
                active = gridEnabled,
                onClick = onToggleGrid
            )
        )
        if (captureMode == CaptureMode.PHOTO) {
            add(
                QuickTileSpec(
                    icon = Icons.Outlined.CropFree,
                    label = stringResource(R.string.tray_frame),
                    value = when {
                        !signatureFrame.enabled -> stringResource(R.string.noctis_state_off)
                        signatureFrame.style == SignatureFrameStyle.CLEAN_WHITE -> stringResource(R.string.frame_short_white)
                        else -> stringResource(R.string.frame_short_black)
                    },
                    active = signatureFrame.enabled,
                    onClick = onCycleSignatureFrame
                )
            )
        }
        add(
            QuickTileSpec(
                icon = Icons.Outlined.Tune,
                label = stringResource(R.string.tray_pro),
                value = stringResource(if (proModeEnabled) R.string.noctis_state_on else R.string.noctis_state_off),
                active = proModeEnabled,
                onClick = onToggleProMode
            )
        )
        if (showGrain) {
            add(
                QuickTileSpec(
                    icon = Icons.Outlined.Grain,
                    label = stringResource(R.string.tray_grain),
                    value = stringResource(NoctisStringMapper.grainLevelRes(opticalFx.grain)),
                    active = opticalFx.grain != GrainLevel.OFF,
                    onClick = onCycleGrain
                )
            )
        }
        if (showGlow) {
            add(
                QuickTileSpec(
                    icon = Icons.Outlined.AutoAwesome,
                    label = stringResource(R.string.tray_glow),
                    value = stringResource(
                        if (opticalFx.glowEnabled) R.string.noctis_state_on else R.string.noctis_state_off
                    ),
                    active = opticalFx.glowEnabled,
                    onClick = onToggleGlow
                )
            )
        }
    }

    val rows = tiles.chunked(3)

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

        rows.forEachIndexed { rowIndex, rowTiles ->
            if (rowIndex > 0) {
                Spacer(modifier = Modifier.height(6.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowTiles.forEach { spec ->
                    QuickTrayTile(
                        icon = spec.icon,
                        label = spec.label,
                        value = spec.value,
                        active = spec.active,
                        onClick = spec.onClick,
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - rowTiles.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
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
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tileScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "quick_tile_scale"
    )
    val tileBg by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.09f) else Color.Transparent,
        animationSpec = tween(180),
        label = "quick_tile_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.68f),
        animationSpec = tween(180),
        label = "quick_tile_tint"
    )
    val labelColor by animateColorAsState(
        targetValue = if (active) {
            NoctisColors.TextPrimary.copy(alpha = 0.90f)
        } else {
            NoctisColors.TextSecondary.copy(alpha = 0.68f)
        },
        animationSpec = tween(180),
        label = "quick_tile_label"
    )
    val valueColor by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber else NoctisColors.TextSecondary.copy(alpha = 0.46f),
        animationSpec = tween(180),
        label = "quick_tile_value"
    )
    val indicatorWidth by animateDpAsState(
        targetValue = if (active) 16.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "quick_tile_led_width"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 64.dp)
            .graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(tileBg)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .width(indicatorWidth)
                .height(2.dp)
                .clip(CircleShape)
                .background(NoctisColors.AccentAmber)
        )
    }
}
