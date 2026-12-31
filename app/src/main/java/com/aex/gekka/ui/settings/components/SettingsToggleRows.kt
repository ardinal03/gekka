package com.aex.gekka.ui.settings.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.ui.theme.GekkaColors

private val SEGMENTED_TRACK_SHAPE = RoundedCornerShape(10.dp)
private val SEGMENTED_PILL_SHAPE = RoundedCornerShape(7.dp)
private val SWITCH_TRACK_WIDTH = 44.dp
private val SWITCH_TRACK_HEIGHT = 24.dp
private val SWITCH_THUMB_SIZE = 18.dp
private val SWITCH_TRACK_PADDING = 3.dp

@Composable
fun SettingsSectionHeader(title: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.25.sp
            ),
            color = GekkaColors.TextSecondary.copy(alpha = 0.72f),
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.10f))
        )
    }
}

@Composable
fun SettingsHairlineDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(Color.White.copy(alpha = 0.07f))
    )
}

@Composable
fun SettingsSlidingSegmentedBar(
    count: Int,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val safeCount = count.coerceAtLeast(1)
    val clampedIndex = selectedIndex.coerceIn(0, safeCount - 1)
    var innerWidthPx by remember { mutableIntStateOf(0) }
    val animatedIndex by animateFloatAsState(
        targetValue = clampedIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "settings_segmented_pill_slide"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(SEGMENTED_TRACK_SHAPE)
            .background(Color.White.copy(alpha = 0.055f))
            .padding(4.dp)
            .onSizeChanged { innerWidthPx = it.width }
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(1f / safeCount)
                .graphicsLayer {
                    translationX = if (innerWidthPx > 0) {
                        animatedIndex * (innerWidthPx.toFloat() / safeCount)
                    } else {
                        0f
                    }
                }
                .clip(SEGMENTED_PILL_SHAPE)
                .background(Color.White.copy(alpha = 0.14f))
        )
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
fun ImportLutActionRow(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.62f else 1f,
        animationSpec = tween(90),
        label = "import_lut_press_alpha"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .graphicsLayer { alpha = pressAlpha }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_import_lut_title),
                style = MaterialTheme.typography.titleMedium,
                color = GekkaColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.settings_import_lut_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = GekkaColors.TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = GekkaColors.TextSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.56f }
            .toggleable(
                value = checked,
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Switch,
                onValueChange = { next ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(next)
                }
            )
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = GekkaColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = GekkaColors.TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        GekkaPrecisionSwitch(checked = checked)
    }
}

@Composable
fun GekkaPrecisionSwitch(
    checked: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val maxTravelPx = with(density) {
        (SWITCH_TRACK_WIDTH - SWITCH_THUMB_SIZE - SWITCH_TRACK_PADDING * 2).toPx()
    }
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 560f),
        label = "gekka_switch_slide"
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(180),
        label = "gekka_switch_track"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) GekkaColors.BackgroundPure else Color.White.copy(alpha = 0.82f),
        animationSpec = tween(180),
        label = "gekka_switch_thumb"
    )

    Box(
        modifier = modifier
            .size(width = SWITCH_TRACK_WIDTH, height = SWITCH_TRACK_HEIGHT)
            .clip(CircleShape)
            .background(trackColor)
            .padding(SWITCH_TRACK_PADDING),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(SWITCH_THUMB_SIZE)
                .graphicsLayer { translationX = progress * maxTravelPx }
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}
