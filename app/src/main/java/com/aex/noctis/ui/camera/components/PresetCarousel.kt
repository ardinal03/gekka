package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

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
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(presets, key = { it.id }) { preset ->
            val isSelected = preset.id == activePresetId
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NoctisColors.SurfaceElevated,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) NoctisColors.AccentAmber else NoctisColors.DividerSubtle
                ),
                modifier = Modifier
                    .width(108.dp)
                    .clickable { onSelectPreset(preset) }
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(presetSwatchBrush(preset))
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(NoctisColors.BackgroundPure.copy(alpha = 0.45f))
                                .clickable { onToggleFavorite(preset.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (preset.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                contentDescription = stringResource(
                                    if (preset.isFavorite) R.string.cd_unfavorite else R.string.cd_favorite
                                ),
                                tint = if (preset.isFavorite) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun presetSwatchBrush(preset: CameraPreset): Brush {
    val colors = when (preset.category) {
        PresetCategory.NATURAL -> NoctisColors.SwatchNatural
        PresetCategory.PORTRAIT -> NoctisColors.SwatchPortrait
        PresetCategory.FILM -> NoctisColors.SwatchFilm
        PresetCategory.NIGHT -> NoctisColors.SwatchNight
        PresetCategory.TRAVEL_FOOD -> NoctisColors.SwatchTravelFood
        PresetCategory.VIDEO -> NoctisColors.SwatchVideo
        PresetCategory.BW -> NoctisColors.SwatchBw
        PresetCategory.CUSTOM -> NoctisColors.SwatchCustom
    }
    return Brush.linearGradient(colors)
}
