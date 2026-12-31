package com.aex.gekka.ui.editor.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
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
import com.aex.gekka.R
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

/**
 * Tab 3 (`Efek`) of the Photo Editor — compact 2-row Dark Leica Hardware layout matching Tab 2 (`Atur`):
 * - Row 1: Uniform 3-column hardware tiles (`Grain`, `Glow`, `Tanggal`) with Amber LED bars.
 * - Row 2: Precision 3-segment sliding-pill `Frame Signature` bar (`Mati · Putih · Hitam`).
 */
@Composable
internal fun EditorEffectsPane(
    opticalFx: OpticalFxState,
    signatureFrame: SignatureFrameConfig,
    onCycleGrain: () -> Unit,
    onToggleGlow: () -> Unit,
    onToggleDateStamp: () -> Unit,
    onSelectSignatureFrame: (enabled: Boolean, style: SignatureFrameStyle) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val selectedFrameIndex = when {
        !signatureFrame.enabled -> 0
        signatureFrame.style == SignatureFrameStyle.CLEAN_WHITE -> 1
        signatureFrame.style == SignatureFrameStyle.MATTE_BLACK -> 2
        signatureFrame.style == SignatureFrameStyle.POLAROID -> 3
        else -> 4
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GekkaDimens.SpaceMd, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Row 1: Uniform 3-column Dark Leica Hardware FX tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditorFxHardwareTile(
                icon = Icons.Outlined.Grain,
                label = stringResource(R.string.editor_fx_grain_label),
                value = stringResource(GekkaStringMapper.grainLevelRes(opticalFx.grain)),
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

        // Row 2: Scroll-safe 5-option Frame Signature strip (`Mati · Putih · Hitam · Polaroid · Film`) — zero truncation at 1.3x
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.055f))
                .horizontalScroll(rememberScrollState())
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrameSegmentItem(
                label = stringResource(R.string.editor_frame_seg_off),
                swatchColor = null,
                selected = selectedFrameIndex == 0,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectSignatureFrame(false, signatureFrame.style)
                }
            )
            FrameSegmentItem(
                label = stringResource(R.string.editor_frame_seg_white),
                swatchColor = Color(0xFFF4F3EE),
                selected = selectedFrameIndex == 1,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectSignatureFrame(true, SignatureFrameStyle.CLEAN_WHITE)
                }
            )
            FrameSegmentItem(
                label = stringResource(R.string.editor_frame_seg_black),
                swatchColor = Color(0xFF141416),
                selected = selectedFrameIndex == 2,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectSignatureFrame(true, SignatureFrameStyle.MATTE_BLACK)
                }
            )
            FrameSegmentItem(
                label = stringResource(R.string.editor_frame_seg_polaroid),
                swatchColor = Color(0xFFF6F2E9),
                selected = selectedFrameIndex == 3,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectSignatureFrame(true, SignatureFrameStyle.POLAROID)
                }
            )
            FrameSegmentItem(
                label = stringResource(R.string.editor_frame_seg_film),
                swatchColor = Color(0xFF2B2214),
                selected = selectedFrameIndex == 4,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectSignatureFrame(true, SignatureFrameStyle.FILM_35MM)
                }
            )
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
        targetValue = if (active) Color.White.copy(alpha = 0.09f) else Color.Transparent,
        animationSpec = tween(170),
        label = "editor_fx_tile_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.82f),
        animationSpec = tween(170),
        label = "editor_fx_tile_tint"
    )
    val valueColor by animateColorAsState(
        targetValue = if (active) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.64f),
        animationSpec = tween(170),
        label = "editor_fx_tile_val"
    )
    val ledWidth by animateDpAsState(
        targetValue = if (active) 16.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "editor_fx_led_w"
    )
    val textShadow = remember {
        Shadow(color = Color.Black.copy(alpha = 0.75f), offset = Offset(0f, 1f), blurRadius = 4f)
    }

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
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                shadow = textShadow
            ),
            color = if (active) GekkaColors.TextPrimary else GekkaColors.TextPrimary.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                shadow = textShadow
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
                .background(GekkaColors.AccentAmber)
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
        targetValue = if (selected) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.76f),
        animationSpec = tween(160),
        label = "editor_frame_seg_color"
    )
    val pillBg by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(160),
        label = "editor_frame_seg_bg"
    )
    Row(
        modifier = modifier
            .defaultMinSize(minWidth = 62.dp, minHeight = 40.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(pillBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (swatchColor != null) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(swatchColor)
                    .border(
                        width = 0.5.dp,
                        color = if (selected) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(2.dp)
                    )
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = labelColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
