package com.aex.gekka.ui.camera.components

import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.aex.gekka.ui.theme.GekkaIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aex.gekka.R
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaExpressiveSlider

/**
 * Ultra-Minimal 3-Row Leica Filter Studio:
 * - Row 1: Category tabs (`★ Pilihan` · `Analog` · `2000-an` · `Modern`) + `Atur` tune icon.
 * - Row 2: Compact 1-line [PresetCarousel] filmstrip.
 * - Row 3: Full-width sleek Leica hairline intensity slider (zero redundant text).
 */
@Composable
fun LookDrawer(
    presets: ImmutableList<CameraPreset>,
    activePresetId: String,
    activeTab: PresetTab,
    tweak: SimpleTweak,
    onSelectTab: (PresetTab) -> Unit,
    onSelectPreset: (CameraPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onOpenTweakSheet: () -> Unit,
    onClose: () -> Unit = {},
    previewThumbnails: ImmutableMap<String, Bitmap> = persistentMapOf()
) {
    val visibleTabs = remember(presets) { PresetTab.visibleTabs(presets).toImmutableList() }
    val filteredPresets = remember(presets, activeTab) { activeTab.filterPresets(presets).toImmutableList() }
    val hasFineTweak = tweak.brightness != 0f || tweak.warmth != 0f || tweak.clarity != 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Subtle collapse handle for intuitive 1-tap dismissal (48dp min touch target)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClose
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = GekkaIcons.KeyboardArrowDown,
                contentDescription = stringResource(R.string.cd_dismiss),
                tint = GekkaColors.TextSecondary.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp)
            )
        }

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
                    imageVector = GekkaIcons.Tune,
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

        // Row 3: Clean full-width Leica hairline intensity slider
        GekkaExpressiveSlider(
            value = tweak.intensity,
            onValueChange = onIntensityChange,
            modifier = Modifier.padding(horizontal = GekkaDimens.SpaceMd)
        )
    }
}
