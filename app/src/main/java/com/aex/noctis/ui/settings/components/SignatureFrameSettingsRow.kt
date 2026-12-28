package com.aex.noctis.ui.settings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.ui.theme.NoctisColors

private val FRAME_SEGMENT_SHAPE = RoundedCornerShape(7.dp)
private val SWATCH_SHAPE = RoundedCornerShape(2.5.dp)

@Composable
fun SignatureFrameSettingsRow(
    config: SignatureFrameConfig,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectStyle: (SignatureFrameStyle) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val selectedIndex = if (config.style == SignatureFrameStyle.CLEAN_WHITE) 0 else 1

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings_signature_frame_title),
            subtitle = stringResource(R.string.settings_signature_frame_subtitle),
            checked = config.enabled,
            onCheckedChange = onToggleEnabled
        )
        AnimatedVisibility(
            visible = config.enabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Box(modifier = Modifier.padding(bottom = 14.dp)) {
                SettingsSlidingSegmentedBar(
                    count = 2,
                    selectedIndex = selectedIndex
                ) {
                    FrameStyleSegment(
                        label = stringResource(R.string.settings_frame_style_white),
                        isWhiteFrame = true,
                        selected = selectedIndex == 0,
                        onClick = {
                            if (selectedIndex != 0) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectStyle(SignatureFrameStyle.CLEAN_WHITE)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FrameStyleSegment(
                        label = stringResource(R.string.settings_frame_style_black),
                        isWhiteFrame = false,
                        selected = selectedIndex == 1,
                        onClick = {
                            if (selectedIndex != 1) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectStyle(SignatureFrameStyle.MATTE_BLACK)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FrameStyleSegment(
    label: String,
    isWhiteFrame: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textColor by animateColorAsState(
        targetValue = if (selected) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
        animationSpec = tween(160),
        label = "frame_seg_text"
    )

    Row(
        modifier = modifier
            .fillMaxHeight()
            .clip(FRAME_SEGMENT_SHAPE)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.12f)),
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(SWATCH_SHAPE)
                .background(if (isWhiteFrame) Color(0xFFF3F3F5) else Color(0xFF0E0E10))
                .border(
                    width = 0.5.dp,
                    color = if (isWhiteFrame) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.28f),
                    shape = SWATCH_SHAPE
                )
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
