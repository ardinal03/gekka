package com.aex.gekka.ui.editor.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 * Mirrors Camera's `LookDrawer` 1:1 (tagline -> category tabs -> color-swatch carousel ->
 * Material 3 Expressive `Kekuatan` split-track slider) for seamless muscle memory.
 */
@Composable
internal fun EditorPresetPane(
    presets: List<CameraPreset>,
    activePresetId: String,
    activeTab: PresetTab,
    tagline: String,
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

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = GekkaDimens.SpaceMd),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = tagline,
                transitionSpec = { fadeIn(tween(140)).togetherWith(fadeOut(tween(90))) },
                label = "editor_preset_tagline"
            ) { hintText ->
                val (hintTitle, hintDesc) = GekkaStringMapper.splitTagline(hintText)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = hintTitle,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = GekkaColors.TextPrimary.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hintDesc.isNotEmpty()) {
                        Text(
                            text = hintDesc,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
                            color = GekkaColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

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

        Spacer(modifier = Modifier.height(6.dp))

        GekkaExpressiveSlider(
            value = if (isOriginalActive) 0f else intensity,
            onValueChange = onIntensityChange,
            enabled = !isOriginalActive,
            modifier = Modifier.padding(horizontal = GekkaDimens.SpaceMd)
        )
    }
}
