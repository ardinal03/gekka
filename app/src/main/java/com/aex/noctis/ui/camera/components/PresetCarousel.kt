package com.aex.noctis.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

private val PRESET_CARD_WIDTH = 128.dp
private val PRESET_CARD_SPACING = 8.dp

/**
 * Seamless Borderless Matte Preset Strip shared by [LookDrawer] & Gallery Re-Preset Editor:
 * - Opens instantly centered on the active preset on frame 0 and snaps cleanly on tab changes.
 * - Clean editorial typography with subtle `★` Daily Pick marker and bounded `10dp` ripples.
 */
@Composable
fun PresetCarousel(
    presets: List<CameraPreset>,
    activePresetId: String,
    onSelectPreset: (CameraPreset) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val cardWidthPx = with(density) { PRESET_CARD_WIDTH.roundToPx() }
        val gapPx = with(density) { PRESET_CARD_SPACING.roundToPx() }
        val padPx = with(density) { NoctisDimens.SpaceMd.roundToPx() }
        val viewportWidthPx = with(density) { maxWidth.roundToPx() }
        val stridePx = (cardWidthPx + gapPx).coerceAtLeast(1)

        val activeIndex = presets.indexOfFirst { it.id == activePresetId }
        val (initialIndex, initialOffset) = if (presets.isEmpty() || activeIndex < 0) {
            0 to 0
        } else {
            val targetScrollPx = (activeIndex * stridePx - (viewportWidthPx - cardWidthPx) / 2 + padPx)
                .coerceAtLeast(0)
            (targetScrollPx / stridePx).coerceIn(0, presets.lastIndex) to (targetScrollPx % stridePx).coerceAtLeast(0)
        }

        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = initialIndex,
            initialFirstVisibleItemScrollOffset = initialOffset
        )

        val listSignature = remember(presets) { presets.map { it.id } }
        LaunchedEffect(listSignature) {
            if (presets.isNotEmpty()) {
                listState.scrollToItem(initialIndex, initialOffset)
            }
        }
        LaunchedEffect(activePresetId) {
            if (activeIndex >= 0 && presets.isNotEmpty()) {
                listState.animateScrollToItem(initialIndex, initialOffset)
            }
        }

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = NoctisDimens.SpaceMd),
            horizontalArrangement = Arrangement.spacedBy(PRESET_CARD_SPACING)
        ) {
            items(presets, key = { it.id }) { preset ->
                val isSelected = preset.id == activePresetId
                val cardTint by animateColorAsState(
                    targetValue = if (isSelected) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.045f),
                    animationSpec = tween(180),
                    label = "preset_card_tint"
                )
                val barWidth by animateDpAsState(
                    targetValue = if (isSelected) 30.dp else 18.dp,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
                    label = "preset_bar_width"
                )
                val titleColor by animateColorAsState(
                    targetValue = if (isSelected) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
                    animationSpec = tween(180),
                    label = "preset_title_color"
                )
                Column(
                    modifier = Modifier
                        .width(PRESET_CARD_WIDTH)
                        .clip(RoundedCornerShape(10.dp))
                        .background(cardTint)
                        .selectable(
                            selected = isSelected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(
                                bounded = true,
                                color = NoctisColors.AccentAmber.copy(alpha = 0.22f)
                            ),
                            role = Role.Tab,
                            onClick = { onSelectPreset(preset) }
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(barWidth)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (isSelected) NoctisColors.AccentAmber else presetAccentTone(preset)
                                )
                        )
                        if (preset.isDailyPick) {
                            Text(
                                text = "★",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) NoctisColors.AccentAmber else NoctisColors.AccentAmber.copy(alpha = 0.7f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(NoctisStringMapper.categoryRes(preset.category)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NoctisColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun presetAccentTone(preset: CameraPreset): Color = when (preset.category) {
    PresetCategory.ANALOG -> Color(0xFFD6A461)
    PresetCategory.CCD_2000S -> Color(0xFF5D8CC2)
    PresetCategory.MODERN -> Color(0xFF8C97A4)
    PresetCategory.CUSTOM -> NoctisColors.AccentAmber
}
