package com.aex.noctis.ui.settings.components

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
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.graphics.graphicsLayer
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
                SettingsSegmentedContainer {
                    FrameStyleSegment(
                        label = stringResource(R.string.settings_frame_style_white),
                        isWhiteFrame = true,
                        selected = config.style == SignatureFrameStyle.CLEAN_WHITE,
                        onClick = { onSelectStyle(SignatureFrameStyle.CLEAN_WHITE) },
                        modifier = Modifier.weight(1f)
                    )
                    FrameStyleSegment(
                        label = stringResource(R.string.settings_frame_style_black),
                        isWhiteFrame = false,
                        selected = config.style == SignatureFrameStyle.MATTE_BLACK,
                        onClick = { onSelectStyle(SignatureFrameStyle.MATTE_BLACK) },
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
        label = "frame_seg_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(160),
        label = "frame_seg_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
        animationSpec = tween(160),
        label = "frame_seg_text"
    )

    Row(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(FRAME_SEGMENT_SHAPE)
            .background(bgColor)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.16f)),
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
