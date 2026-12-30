package com.aex.gekka.ui.editor.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.ui.camera.components.PresetCarousel
import com.aex.gekka.ui.camera.components.PresetTabRow
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaExpressiveSlider

/**
 * Tab 1 (`Preset`) of the Gallery Re-Preset Editor Dock:
 * Mirrors Camera's ultra-minimal `LookDrawer` 1:1 (category tabs -> compact 1-line filmstrip ->
 * active 2-word situation hint inline beside the sleek Leica hairline `Kekuatan` slider).
 */
@Composable
internal fun EditorPresetPane(
    presets: List<CameraPreset>,
    activePresetId: String,
    activeTab: PresetTab,
    intensity: Float,
    onSelectTab: (PresetTab) -> Unit,
    onSelectPreset: (CameraPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    previewThumbnails: Map<String, Bitmap> = emptyMap()
) {
    val visibleTabs = remember(presets) { PresetTab.visibleTabs(presets) }
    val filteredPresets = remember(presets, activeTab) {
        listOf(CameraPreset.ORIGINAL) + activeTab.filterPresets(presets)
    }
    val isOriginalActive = activePresetId == CameraPreset.ORIGINAL_ID
    val activePreset = remember(presets, activePresetId) {
        if (isOriginalActive) CameraPreset.ORIGINAL else presets.firstOrNull { it.id == activePresetId }
    }
    val activeSituation = activePreset?.let { stringResource(GekkaStringMapper.presetSituationRes(it)) }.orEmpty()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PresetTabRow(
            tabs = visibleTabs,
            activeTab = activeTab,
            onSelectTab = onSelectTab,
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(4.dp))

        PresetCarousel(
            presets = filteredPresets,
            activePresetId = activePresetId,
            onSelectPreset = onSelectPreset,
            previewThumbnails = previewThumbnails
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GekkaDimens.SpaceMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (activeSituation.isNotEmpty()) {
                AnimatedContent(
                    targetState = activeSituation,
                    transitionSpec = { fadeIn(tween(140)).togetherWith(fadeOut(tween(90))) },
                    label = "editor_preset_situation"
                ) { hint ->
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = if (isOriginalActive) {
                            GekkaColors.TextSecondary.copy(alpha = 0.48f)
                        } else {
                            GekkaColors.TextSecondary.copy(alpha = 0.80f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 104.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
            }

            GekkaExpressiveSlider(
                value = if (isOriginalActive) 0f else intensity,
                onValueChange = onIntensityChange,
                enabled = !isOriginalActive,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
