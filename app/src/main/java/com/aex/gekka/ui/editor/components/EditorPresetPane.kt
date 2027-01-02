package com.aex.gekka.ui.editor.components

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aex.gekka.R
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.ui.camera.components.PresetCarousel
import com.aex.gekka.ui.camera.components.PresetTabRow
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaExpressiveSlider
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList

import kotlinx.collections.immutable.toImmutableList

/**
 * Tab 1 (`Preset`) of the Gallery Re-Preset Editor Dock:
 * Mirrors Camera's ultra-minimal `LookDrawer` 1:1 (category tabs -> compact 1-line filmstrip ->
 * clean full-width Leica hairline `Kekuatan` slider).
 */
@Composable
internal fun EditorPresetPane(
    presets: ImmutableList<CameraPreset>,
    activePresetId: String,
    activeTab: PresetTab,
    intensity: Float,
    onSelectTab: (PresetTab) -> Unit,
    onSelectPreset: (CameraPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    previewThumbnails: ImmutableMap<String, Bitmap> = persistentMapOf()
) {
    val visibleTabs = remember(presets) { PresetTab.visibleTabs(presets) }
    val filteredPresets = remember(presets, activeTab) {
        (listOf(CameraPreset.ORIGINAL) + activeTab.filterPresets(presets)).toImmutableList()
    }
    val isOriginalActive = activePresetId == CameraPreset.ORIGINAL_ID

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PresetTabRow(
            tabs = visibleTabs.toImmutableList(),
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

        val intensityLabel = stringResource(R.string.slider_intensity)
        GekkaExpressiveSlider(
            value = if (isOriginalActive) 0f else intensity,
            onValueChange = onIntensityChange,
            enabled = !isOriginalActive,
            formatValue = { v ->
                if (isOriginalActive) {
                    "0%"
                } else {
                    "${kotlin.math.round(v * 100f).toInt()}%"
                }
            },
            modifier = Modifier
                .padding(horizontal = GekkaDimens.SpaceMd)
                .semantics { contentDescription = intensityLabel }
        )
    }
}
