package com.aex.noctis.ui.editor.components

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
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.PresetTab
import com.aex.noctis.ui.camera.components.PresetCarousel
import com.aex.noctis.ui.camera.components.PresetTabRow
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisExpressiveSlider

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
    onIntensityChange: (Float) -> Unit
) {
    val visibleTabs = remember(presets) { PresetTab.visibleTabs(presets) }
    val filteredPresets = remember(presets, activeTab) { activeTab.filterPresets(presets) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = NoctisDimens.SpaceMd),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = tagline,
                transitionSpec = { fadeIn(tween(140)).togetherWith(fadeOut(tween(90))) },
                label = "editor_preset_tagline"
            ) { hintText ->
                val parts = hintText.split(';', limit = 2)
                val hintTitle = parts[0].trim()
                val hintDesc = parts.getOrNull(1)?.trim()
                    ?.replaceFirstChar { ch -> ch.uppercaseChar() }
                    .orEmpty()
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = hintTitle,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = NoctisColors.TextPrimary.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hintDesc.isNotEmpty()) {
                        Text(
                            text = hintDesc,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
                            color = NoctisColors.TextSecondary,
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
            onSelectPreset = onSelectPreset
        )

        Spacer(modifier = Modifier.height(6.dp))

        NoctisExpressiveSlider(
            value = intensity,
            onValueChange = onIntensityChange,
            modifier = Modifier.padding(horizontal = NoctisDimens.SpaceMd)
        )
    }
}
