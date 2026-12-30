package com.aex.gekka.ui.collage.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.ui.camera.components.presetSwatchColors
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

/**
 * Unified preset color-matching strip (`Warna` tab) for [CollageControlDock].
 */
@Composable
internal fun LookControlsPane(
    selectedPresetId: String?,
    presets: List<CameraPreset>,
    onSelectPreset: (String?) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.collage_unify_look_hint),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
            color = GekkaColors.TextSecondary,
            modifier = Modifier.padding(horizontal = GekkaDimens.SpaceMd)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = GekkaDimens.SpaceMd),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "collage_look_original") {
                LookChip(
                    label = stringResource(R.string.preset_original_name),
                    accentColor = null,
                    selected = selectedPresetId == null,
                    onClick = { onSelectPreset(null) }
                )
            }
            items(presets, key = { it.id }) { preset ->
                val swatch = remember(preset.id) { presetSwatchColors(preset.id).getOrNull(1) }
                LookChip(
                    label = preset.name,
                    accentColor = swatch,
                    selected = selectedPresetId == preset.id,
                    onClick = { onSelectPreset(preset.id) }
                )
            }
        }
    }
}

@Composable
private fun LookChip(
    label: String,
    accentColor: Color?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) GekkaColors.AccentAmber.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
            .border(
                width = if (selected) 1.dp else 0.5.dp,
                color = if (selected) GekkaColors.AccentAmber else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (accentColor != null) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) GekkaColors.AccentAmber else GekkaColors.TextPrimary,
            maxLines = 1
        )
    }
}
