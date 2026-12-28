package com.aex.noctis.ui.settings.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.ui.theme.NoctisColors

private val SEGMENT_ACTIVE_SHAPE = RoundedCornerShape(7.dp)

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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_video_quality_title),
                style = MaterialTheme.typography.titleMedium,
                color = NoctisColors.TextPrimary
            )
            Spacer(modifier = Modifier.width(12.dp))
            AnimatedContent(
                targetState = selected,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                label = "video_quality_caption",
                modifier = Modifier.weight(1f, fill = false)
            ) { current ->
                Text(
                    text = stringResource(videoQualityHintRes(current)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NoctisColors.TextSecondary,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        SettingsSegmentedContainer {
            ORDERED_VIDEO_QUALITIES.forEach { option ->
                VideoQualitySegment(
                    option = option,
                    active = option == selected,
                    onClick = { onSelect(option) },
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
        label = "video_seg_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(160),
        label = "video_seg_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
        animationSpec = tween(160),
        label = "video_seg_text"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(SEGMENT_ACTIVE_SHAPE)
            .background(bgColor)
            .selectable(
                selected = active,
                interactionSource = interaction,
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.16f)),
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

private fun videoQualityHintRes(option: VideoQualityOption): Int = when (option) {
    VideoQualityOption.UHD_4K_30 -> R.string.video_quality_hint_4k_30
    VideoQualityOption.UHD_4K_60 -> R.string.video_quality_hint_4k_60
    VideoQualityOption.FHD_1080_30 -> R.string.video_quality_hint_1080_30
    VideoQualityOption.FHD_1080_60 -> R.string.video_quality_hint_1080_60
}
