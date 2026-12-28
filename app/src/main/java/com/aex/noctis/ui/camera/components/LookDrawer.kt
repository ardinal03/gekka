package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.PresetTab
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisTickSlider

/**
 * Compact Inline Filter Studio (Row 1 + Luxury Precision Tick Row 2; Row 3 PresetCarousel staged next):
 * - Row 1: Editorial preset category tabs (`★ Pilihan` · `Analog` · `2000-an` · `Modern` · `Kustom`) + `Atur`.
 * - Row 2: Label-free Leica/Apple-style [NoctisTickSlider] with 41 hairline ticks, 10% haptic detents,
 *   and tabular `%` readout.
 */
@Composable
fun LookDrawer(
    presets: List<CameraPreset>,
    activeTab: PresetTab,
    tweak: SimpleTweak,
    onSelectTab: (PresetTab) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onOpenTweakSheet: () -> Unit
) {
    val visibleTabs = remember(presets) { PresetTab.visibleTabs(presets) }
    val hasFineTweak = tweak.brightness != 0f || tweak.warmth != 0f || tweak.clarity != 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp)
    ) {
        // Row 1: Category tabs + single `Atur` button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PresetTabRow(
                tabs = visibleTabs,
                activeTab = activeTab,
                onSelectTab = onSelectTab,
                contentPadding = PaddingValues(start = NoctisDimens.SpaceMd, end = 4.dp),
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onOpenTweakSheet,
                modifier = Modifier.size(NoctisDimens.MinTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = stringResource(R.string.action_tweak),
                    tint = if (hasFineTweak) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Row 2: Label-free Luxury Precision Tick Slider
        NoctisTickSlider(
            value = tweak.intensity,
            onValueChange = onIntensityChange,
            modifier = Modifier.padding(horizontal = NoctisDimens.SpaceMd)
        )
    }
}
