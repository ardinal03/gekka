package com.aex.noctis.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
 * - Zero outline borders: distinguishes active vs inactive purely via soft matte surface luminance
 *   (`White 10%` vs `White 4.5%`), a crisp `2.5dp` tonal accent bar, and Warm Amber typography.
 * - Preserves a generous `40dp` favorite star hitbox to prevent accidental preset selection.
 */
@Composable
fun PresetCarousel(
    presets: List<CameraPreset>,
    activePresetId: String,
    onSelectPreset: (CameraPreset) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(activePresetId, presets.size) {
        val index = presets.indexOfFirst { it.id == activePresetId }
        if (index >= 0) {
            listState.animateScrollToItem(index)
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
                    .clip(RoundedCornerShape(8.dp))
                    .background(cardTint)
                    .selectable(
                        selected = isSelected,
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

                // Generous 40dp touch zone for favorite toggle
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Checkbox) { onToggleFavorite(preset.id) },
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
