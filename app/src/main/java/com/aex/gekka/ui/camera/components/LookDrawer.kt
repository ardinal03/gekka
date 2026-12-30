package com.aex.gekka.ui.camera.components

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.aex.gekka.R
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaExpressiveSlider

/**
 * Ultra-Minimal 3-Row Leica Filter Studio:
 * - Zero floating multi-line text over the live viewfinder.
 * - Row 1: Category tabs (`★ Pilihan` · `Analog` · `2000-an` · `Modern`) + `Atur` tune icon.
 * - Row 2: Compact 1-line [PresetCarousel] filmstrip.
 * - Row 3: Active preset's quiet 2-word situation hint inline beside the sleek hairline intensity slider.
 */
@Composable
fun LookDrawer(
    presets: List<CameraPreset>,
    activePresetId: String,
    activeTab: PresetTab,
    tweak: SimpleTweak,
    onSelectTab: (PresetTab) -> Unit,
    onSelectPreset: (CameraPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onOpenTweakSheet: () -> Unit,
    previewThumbnails: Map<String, Bitmap> = emptyMap()
) {
    val visibleTabs = remember(presets) { PresetTab.visibleTabs(presets) }
    val filteredPresets = remember(presets, activeTab) { activeTab.filterPresets(presets) }
    val activePreset = remember(presets, activePresetId) {
        presets.firstOrNull { it.id == activePresetId }
    }
    val hasFineTweak = tweak.brightness != 0f || tweak.warmth != 0f || tweak.clarity != 0f
    val activeSituation = activePreset?.let { stringResource(GekkaStringMapper.presetSituationRes(it)) }.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Row 1: Symmetrically aligned category tabs + right-flush `Atur` button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PresetTabRow(
                tabs = visibleTabs,
                activeTab = activeTab,
                onSelectTab = onSelectTab,
                contentPadding = PaddingValues(start = 8.dp, end = 4.dp),
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onOpenTweakSheet,
                modifier = Modifier.size(GekkaDimens.MinTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = stringResource(R.string.action_tweak),
                    tint = if (hasFineTweak) GekkaColors.AccentAmber else GekkaColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Row 2: Slim 1-line Leica filmstrip carousel
        PresetCarousel(
            presets = filteredPresets,
            activePresetId = activePresetId,
            onSelectPreset = onSelectPreset,
            previewThumbnails = previewThumbnails
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Row 3: Quiet active 2-word situation hint + sleek Leica hairline intensity slider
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
                    label = "look_drawer_situation"
                ) { hint ->
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = GekkaColors.TextSecondary.copy(alpha = 0.80f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 104.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
            }

            GekkaExpressiveSlider(
                value = tweak.intensity,
                onValueChange = onIntensityChange,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
