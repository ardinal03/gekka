package com.aex.noctis.ui.settings.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.ui.theme.NoctisColors

private val SEGMENT_CLIP_SHAPE = RoundedCornerShape(7.dp)

private val ORDERED_VIDEO_QUALITIES = listOf(
    VideoQualityOption.FHD_1080_30,
    VideoQualityOption.FHD_1080_60,
    VideoQualityOption.UHD_4K_30,
    VideoQualityOption.UHD_4K_60
)

@Composable
fun VideoQualitySelectorRow(
    selected: VideoQualityOption,
    onSelect: (VideoQualityOption) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val selectedIndex = ORDERED_VIDEO_QUALITIES.indexOf(selected).coerceAtLeast(0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp)
    ) {
        Text(
            text = stringResource(R.string.settings_video_quality_title),
            style = MaterialTheme.typography.titleMedium,
            color = NoctisColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(10.dp))

        SettingsSlidingSegmentedBar(
            count = ORDERED_VIDEO_QUALITIES.size,
            selectedIndex = selectedIndex
        ) {
            ORDERED_VIDEO_QUALITIES.forEach { option ->
                val active = option == selected
                VideoQualitySegment(
                    option = option,
                    active = active,
                    onClick = {
                        if (!active) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(option)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VideoQualitySegment(
    option: VideoQualityOption,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textColor by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
        animationSpec = tween(160),
        label = "video_seg_text"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(SEGMENT_CLIP_SHAPE)
            .selectable(
                selected = active,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.12f)),
                role = Role.RadioButton,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(videoQualitySegmentRes(option)),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun videoQualitySegmentRes(option: VideoQualityOption): Int = when (option) {
    VideoQualityOption.FHD_1080_30 -> R.string.video_quality_seg_1080_30
    VideoQualityOption.FHD_1080_60 -> R.string.video_quality_seg_1080_60
    VideoQualityOption.UHD_4K_30 -> R.string.video_quality_seg_4k_30
    VideoQualityOption.UHD_4K_60 -> R.string.video_quality_seg_4k_60
}
