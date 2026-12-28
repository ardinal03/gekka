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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

private val GROUP_CARD_SHAPE = RoundedCornerShape(16.dp)
private val OPTION_CARD_SHAPE = RoundedCornerShape(12.dp)

@Composable
fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.1.sp
        ),
        color = NoctisColors.TextSecondary.copy(alpha = 0.85f),
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(GROUP_CARD_SHAPE)
            .background(Color.White.copy(alpha = 0.055f))
            .border(0.75.dp, Color.White.copy(alpha = 0.07f), GROUP_CARD_SHAPE),
        content = content
    )
}

@Composable
fun SettingsCardDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(0.75.dp)
            .background(Color.White.copy(alpha = 0.06f))
    )
}

@Composable
fun SettingsIconBadge(
    icon: ImageVector,
    highlighted: Boolean = false
) {
    val bgTint by animateColorAsState(
        targetValue = if (highlighted) NoctisColors.AccentAmber.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.07f),
        animationSpec = tween(180),
        label = "settings_icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (highlighted) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.82f),
        animationSpec = tween(180),
        label = "settings_icon_tint"
    )
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgTint),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun ImportLutActionRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = NoctisColors.AccentAmber.copy(alpha = 0.18f)),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconBadge(icon = Icons.Outlined.FileUpload, highlighted = true)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_import_lut_title),
                style = MaterialTheme.typography.titleMedium,
                color = NoctisColors.TextPrimary
            )
            Text(
                text = stringResource(R.string.settings_import_lut_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = NoctisColors.TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = NoctisColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun VideoQualitySelectorRow(
    selected: VideoQualityOption,
    onSelect: (VideoQualityOption) -> Unit
) {
    val rows = remember { VideoQualityOption.entries.chunked(2) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsIconBadge(icon = Icons.Outlined.Videocam, highlighted = true)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.settings_video_quality_title),
                style = MaterialTheme.typography.titleMedium,
                color = NoctisColors.TextPrimary
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        rows.forEachIndexed { rowIndex, pair ->
            if (rowIndex > 0) Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { option ->
                    VideoQualityCard(
                        option = option,
                        active = option == selected,
                        onClick = { onSelect(option) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoQualityCard(
    option: VideoQualityOption,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
        label = "video_quality_scale"
    )
    val bgTint by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.045f),
        animationSpec = tween(160),
        label = "video_quality_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.07f),
        animationSpec = tween(160),
        label = "video_quality_border"
    )
    val hintRes = when (option) {
        VideoQualityOption.UHD_4K_30 -> R.string.video_quality_hint_4k_30
        VideoQualityOption.UHD_4K_60 -> R.string.video_quality_hint_4k_60
        VideoQualityOption.FHD_1080_30 -> R.string.video_quality_hint_1080_30
        VideoQualityOption.FHD_1080_60 -> R.string.video_quality_hint_1080_60
    }

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(OPTION_CARD_SHAPE)
            .background(bgTint)
            .border(if (active) 1.25.dp else 0.75.dp, borderColor, OPTION_CARD_SHAPE)
            .selectable(
                selected = active,
                interactionSource = interaction,
                indication = ripple(bounded = true, color = NoctisColors.AccentAmber.copy(alpha = 0.22f)),
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(NoctisStringMapper.videoQualityRes(option)),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
            ),
            color = if (active) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(hintRes),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
            color = NoctisColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SignatureFrameSettingsRow(
    config: SignatureFrameConfig,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectStyle: (SignatureFrameStyle) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSwitchRow(
            icon = Icons.Outlined.CropFree,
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StyleChoiceOption(
                    label = stringResource(R.string.settings_frame_style_white),
                    isWhiteFrame = true,
                    selected = config.style == SignatureFrameStyle.CLEAN_WHITE,
                    onClick = { onSelectStyle(SignatureFrameStyle.CLEAN_WHITE) },
                    modifier = Modifier.weight(1f)
                )
                StyleChoiceOption(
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

@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 62.dp)
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = ripple(
                    bounded = true,
                    color = NoctisColors.AccentAmber.copy(alpha = 0.16f)
                ),
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            SettingsIconBadge(icon = icon, highlighted = checked)
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = NoctisColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = NoctisColors.TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            interactionSource = interaction,
            colors = SwitchDefaults.colors(
                checkedThumbColor = NoctisColors.BackgroundPure,
                checkedTrackColor = NoctisColors.AccentAmber,
                uncheckedThumbColor = NoctisColors.TextSecondary,
                uncheckedTrackColor = NoctisColors.DividerSubtle
            )
        )
    }
}

@Composable
private fun StyleChoiceOption(
    label: String,
    isWhiteFrame: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgTint by animateColorAsState(
        targetValue = if (selected) NoctisColors.AccentAmber.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.045f),
        animationSpec = tween(160),
        label = "frame_choice_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) NoctisColors.AccentAmber.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.07f),
        animationSpec = tween(160),
        label = "frame_choice_border"
    )

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
            .clip(OPTION_CARD_SHAPE)
            .background(bgTint)
            .border(if (selected) 1.25.dp else 0.75.dp, borderColor, OPTION_CARD_SHAPE)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = NoctisColors.AccentAmber.copy(alpha = 0.22f)),
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        // Mini visual preview of the White / Matte Black Leica frame
        Box(
            modifier = Modifier
                .size(width = 18.dp, height = 22.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (isWhiteFrame) Color(0xFFF3F3F5) else Color(0xFF0A0A0C))
                .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(3.dp))
                .padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(Color(0xFF4A4D55))
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
