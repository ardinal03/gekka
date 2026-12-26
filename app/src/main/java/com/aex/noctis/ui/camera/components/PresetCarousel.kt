package com.aex.noctis.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * Seamless Borderless Matte Preset Strip shared by [LookDrawer] & Gallery Re-Preset Editor:
 * - Accepts an externally hoisted [listState] so reopening [LookDrawer] stays 100% steady at the
 *   user's exact last scroll offset (never sliding/jumping from index 0 on open).
 * - Uses radial unbounded ripples on interactive targets and preserves a `40dp` ★ favorite hitbox.
 */
@Composable
fun PresetCarousel(
    presets: List<CameraPreset>,
    activePresetId: String,
    onSelectPreset: (CameraPreset) -> Unit,
    onToggleFavorite: (String) -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    var previousPresetId by remember { mutableStateOf(activePresetId) }
    LaunchedEffect(activePresetId) {
        if (activePresetId != previousPresetId) {
            previousPresetId = activePresetId
            val index = presets.indexOfFirst { it.id == activePresetId }
            if (index >= 0) {
                val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == index }
                if (!visible) {
                    listState.animateScrollToItem(index)
                }
            }
        }
    }

    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = NoctisDimens.SpaceMd),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
            Box(
                modifier = Modifier
                    .width(124.dp)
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
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 34.dp, top = 10.dp, bottom = 10.dp)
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
                    Spacer(modifier = Modifier.height(7.dp))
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

                // Generous 40dp touch zone with bounded circular ripple for favorite toggle
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(
                                bounded = true,
                                color = NoctisColors.AccentAmber.copy(alpha = 0.28f)
                            ),
                            role = Role.Checkbox
                        ) { onToggleFavorite(preset.id) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (preset.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                        contentDescription = stringResource(
                            if (preset.isFavorite) R.string.cd_unfavorite else R.string.cd_favorite
                        ),
                        tint = if (preset.isFavorite) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private fun presetAccentTone(preset: CameraPreset): Color = when (preset.category) {
    PresetCategory.NATURAL -> Color(0xFF7B8794)
    PresetCategory.PORTRAIT -> Color(0xFFC48B6B)
    PresetCategory.FILM -> Color(0xFFD6A461)
    PresetCategory.NIGHT -> Color(0xFF5D76B8)
    PresetCategory.TRAVEL_FOOD -> Color(0xFFDF8D41)
    PresetCategory.VIDEO -> Color(0xFF2B8A96)
    PresetCategory.BW -> Color(0xFFB5B5BC)
    PresetCategory.CUSTOM -> NoctisColors.AccentAmber
}
