package com.aex.gekka.ui.editor.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Tune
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
import com.aex.gekka.R
import com.aex.gekka.ui.theme.GekkaColors

enum class EditorToolTab {
    PRESET,
    ADJUST,
    EFFECTS,
    CROP
}

/**
 * Standalone Dark Leica/Hasselblad Bottom 4-Tab Selector Bar (`Preset · Atur · Efek · Potong`):
 * - Flat, ripple-free (spring recoil + micro-haptic), spring `18×2dp` Warm Amber LED bar,
 *   and subtle Amber override dot on inactive tabs.
 */
@Composable
fun EditorBottomTabBar(
    activeToolTab: EditorToolTab?,
    hasAdjustOverride: Boolean,
    hasEffectsOverride: Boolean,
    onSelectToolTab: (EditorToolTab) -> Unit,
    modifier: Modifier = Modifier,
    hasPresetOverride: Boolean = false,
    hasCropOverride: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.08f))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditorBottomTabItem(
                icon = Icons.Outlined.AutoAwesome,
                label = stringResource(R.string.editor_tab_preset),
                selected = activeToolTab == EditorToolTab.PRESET,
                hasIndicatorDot = hasPresetOverride && activeToolTab != EditorToolTab.PRESET,
                onClick = { onSelectToolTab(EditorToolTab.PRESET) },
                modifier = Modifier.weight(1f)
            )
            EditorBottomTabItem(
                icon = Icons.Outlined.Tune,
                label = stringResource(R.string.editor_tab_adjust),
                selected = activeToolTab == EditorToolTab.ADJUST,
                hasIndicatorDot = hasAdjustOverride && activeToolTab != EditorToolTab.ADJUST,
                onClick = { onSelectToolTab(EditorToolTab.ADJUST) },
                modifier = Modifier.weight(1f)
            )
            EditorBottomTabItem(
                icon = Icons.Outlined.BlurOn,
                label = stringResource(R.string.editor_tab_effects),
                selected = activeToolTab == EditorToolTab.EFFECTS,
                hasIndicatorDot = hasEffectsOverride && activeToolTab != EditorToolTab.EFFECTS,
                onClick = { onSelectToolTab(EditorToolTab.EFFECTS) },
                modifier = Modifier.weight(1f)
            )
            EditorBottomTabItem(
                icon = Icons.Outlined.Crop,
                label = stringResource(R.string.editor_tab_crop),
                selected = activeToolTab == EditorToolTab.CROP,
                hasIndicatorDot = hasCropOverride && activeToolTab != EditorToolTab.CROP,
                onClick = { onSelectToolTab(EditorToolTab.CROP) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EditorBottomTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    hasIndicatorDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 560f),
        label = "editor_tab_scale"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) GekkaColors.AccentAmber else GekkaColors.TextPrimary.copy(alpha = 0.68f),
        animationSpec = tween(160),
        label = "editor_tab_color"
    )
    val ledWidth by animateDpAsState(
        targetValue = if (selected) 18.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "editor_tab_led_w"
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = {
                    if (!selected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                }
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (hasIndicatorDot) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(GekkaColors.AccentAmber)
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .width(ledWidth)
                .height(2.dp)
                .clip(CircleShape)
                .background(GekkaColors.AccentAmber)
        )
    }
}
