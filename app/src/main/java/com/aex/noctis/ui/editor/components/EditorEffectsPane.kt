package com.aex.noctis.ui.editor.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Flare
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.aex.noctis.domain.model.GrainLevel
import com.aex.noctis.domain.model.OpticalFxState
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.settings.components.SettingsHairlineDivider
import com.aex.noctis.ui.settings.components.SettingsSlidingSegmentedBar
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * Tab 3 (`Efek`) of the Gallery Re-Preset Editor Dock:
 * - Row 1: Uniform 3-column Dark Leica Hardware tiles (`Grain`, `Glow`, `Tanggal`) with Amber LED bars.
 * - Row 2: Precision 3-segment sliding-pill `Frame Signature` bar (`Mati · Putih · Hitam`).
 * - Row 3: Flat hairline-separated `Impor Filter (.cube)` row (ripple-free opacity press).
 */
@Composable
internal fun EditorEffectsPane(
    opticalFx: OpticalFxState,
    signatureFrame: SignatureFrameConfig,
    onCycleGrain: () -> Unit,
    onToggleGlow: () -> Unit,
    onToggleDateStamp: () -> Unit,
    onSelectSignatureFrame: (enabled: Boolean, style: SignatureFrameStyle) -> Unit,
    onImportCubeLutClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val selectedFrameIndex = when {
        !signatureFrame.enabled -> 0
        signatureFrame.style == SignatureFrameStyle.CLEAN_WHITE -> 1
        else -> 2
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Row 1: Uniform 3-column Dark Leica Hardware FX tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditorFxHardwareTile(
                icon = Icons.Outlined.Grain,
                label = stringResource(R.string.editor_fx_grain_label),
                value = stringResource(NoctisStringMapper.grainLevelRes(opticalFx.grain)),
                active = opticalFx.grain != GrainLevel.OFF,
                onClick = onCycleGrain,
                modifier = Modifier.weight(1f)
            )
            EditorFxHardwareTile(
                icon = Icons.Outlined.Flare,
                label = stringResource(R.string.editor_fx_glow_label),
                value = stringResource(
                    if (opticalFx.glowEnabled) R.string.editor_fx_on else R.string.editor_fx_off
                ),
                active = opticalFx.glowEnabled,
                onClick = onToggleGlow,
                modifier = Modifier.weight(1f)
            )
            EditorFxHardwareTile(
                icon = Icons.Outlined.CalendarToday,
                label = stringResource(R.string.editor_fx_date_label),
                value = stringResource(
                    if (opticalFx.dateStampEnabled) R.string.editor_fx_on else R.string.editor_fx_off
                ),
                active = opticalFx.dateStampEnabled,
                onClick = onToggleDateStamp,
                modifier = Modifier.weight(1f)
            )
        }

        // Row 2: Direct 3-segment sliding-pill Frame Signature bar (`Mati · Putih · Hitam`)
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.editor_frame_label),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                color = NoctisColors.TextSecondary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            SettingsSlidingSegmentedBar(
                count = 3,
                selectedIndex = selectedFrameIndex
            ) {
                FrameSegmentItem(
                    label = stringResource(R.string.editor_frame_seg_off),
                    swatchColor = null,
                    selected = selectedFrameIndex == 0,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSignatureFrame(false, signatureFrame.style)
                    },
                    modifier = Modifier.weight(1f)
                )
                FrameSegmentItem(
                    label = stringResource(R.string.editor_frame_seg_white),
                    swatchColor = Color(0xFFF4F3EE),
                    selected = selectedFrameIndex == 1,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSignatureFrame(true, SignatureFrameStyle.CLEAN_WHITE)
                    },
                    modifier = Modifier.weight(1f)
                )
                FrameSegmentItem(
                    label = stringResource(R.string.editor_frame_seg_black),
                    swatchColor = Color(0xFF141416),
                    selected = selectedFrameIndex == 2,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSignatureFrame(true, SignatureFrameStyle.MATTE_BLACK)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Row 3: Flat hairline-separated `.cube` LUT import row
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsHairlineDivider()
            ImportCubeFlatRow(onClick = onImportCubeLutClick)
        }
    }
}

@Composable
private fun EditorFxHardwareTile(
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
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "editor_fx_tile_scale"
    )
    val tileBg by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.03f),
        animationSpec = tween(180),
        label = "editor_fx_tile_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.80f),
        animationSpec = tween(180),
        label = "editor_fx_tile_tint"
    )
    val valueColor by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
        animationSpec = tween(180),
        label = "editor_fx_tile_val"
    )
    val ledWidth by animateDpAsState(
        targetValue = if (active) 16.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "editor_fx_led_w"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 64.dp)
            .graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
            .clip(RoundedCornerShape(10.dp))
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
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
            color = if (active) NoctisColors.TextPrimary else NoctisColors.TextPrimary.copy(alpha = 0.76f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(ledWidth)
                .height(2.dp)
                .clip(CircleShape)
                .background(NoctisColors.AccentAmber)
        )
    }
}

@Composable
private fun FrameSegmentItem(
    label: String,
    swatchColor: Color?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val labelColor by animateColorAsState(
        targetValue = if (selected) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.72f),
        animationSpec = tween(160),
        label = "editor_frame_seg_color"
    )
    Row(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (swatchColor != null) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(swatchColor)
                    .border(
                        width = 0.5.dp,
                        color = if (selected) NoctisColors.AccentAmber else Color.White.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(2.5.dp)
                    )
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = labelColor,
            maxLines = 1
        )
    }
}

@Composable
private fun ImportCubeFlatRow(onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.58f else 1f,
        animationSpec = tween(90),
        label = "editor_import_cube_alpha"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .graphicsLayer { alpha = pressAlpha }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.FileUpload,
            contentDescription = null,
            tint = NoctisColors.AccentAmber,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.editor_import_cube_row),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            ),
            color = NoctisColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = NoctisColors.TextSecondary.copy(alpha = 0.65f),
            modifier = Modifier.size(18.dp)
        )
    }
}
