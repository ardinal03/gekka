package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.RestartAlt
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.OpticalFxState
import com.aex.noctis.domain.model.PresetTab
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import kotlin.math.roundToInt

/**
 * V3 Seamless Full-Width Zero-Pill Inline Filter Studio:
 * - Header: Active preset name + 1-line Indonesian situation hint + `Atur` (`SimpleTweakSheet`) / Reset / Save.
 * - Taxonomy Tabs: `★ Pilihan` (5 Daily Picks + favorites) | `Analog` | `2000s CCD` | `Modern` | (`Kustom`).
 * - Color Engine intensity slider (`Kekuatan` 0–100%) decoupled from 3 simple Optical FX toggles
 *   (`Grain: Mati/Halus/Kasar`, `Glow: Mati/Nyala`, `Tanggal: Mati/Nyala`).
 */
@Composable
fun LookDrawer(
    presets: List<CameraPreset>,
    activePreset: CameraPreset,
    activeTab: PresetTab,
    tagline: String,
    tweak: SimpleTweak,
    opticalFx: OpticalFxState,
    dateStampVisible: Boolean,
    onSelectTab: (PresetTab) -> Unit,
    onSelectPreset: (CameraPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onCycleGrain: () -> Unit,
    onToggleGlow: () -> Unit,
    onToggleDateStamp: () -> Unit,
    onOpenTweakSheet: () -> Unit,
    onResetTweak: () -> Unit,
    onSaveCustomPresetClick: () -> Unit
) {
    val visibleTabs = remember(presets) { PresetTab.visibleTabs(presets) }
    val filteredPresets = remember(presets, activeTab) { activeTab.filterPresets(presets) }
    val hasModified = tweak != SimpleTweak.DEFAULT || opticalFx != activePreset.defaultOpticalFx

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp)
    ) {
        // Header aligned to 16dp grid
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = NoctisDimens.SpaceMd, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activePreset.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = NoctisColors.AccentAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tagline,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NoctisColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hasModified) {
                IconButton(
                    onClick = onResetTweak,
                    modifier = Modifier.size(NoctisDimens.MinTouchTarget)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = stringResource(R.string.action_reset),
                        tint = NoctisColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            IconButton(
                onClick = onOpenTweakSheet,
                modifier = Modifier.size(NoctisDimens.MinTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = stringResource(R.string.action_tweak),
                    tint = if (tweak.brightness != 0f || tweak.warmth != 0f || tweak.clarity != 0f) {
                        NoctisColors.AccentAmber
                    } else {
                        NoctisColors.TextPrimary
                    },
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onSaveCustomPresetClick,
                modifier = Modifier.size(NoctisDimens.MinTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.BookmarkAdd,
                    contentDescription = stringResource(R.string.action_save_preset),
                    tint = NoctisColors.AccentAmber,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Preset category tabs (`★ Pilihan` | `Analog` | `2000s CCD` | `Modern` | conditional `Kustom`)
        PresetTabRow(
            tabs = visibleTabs,
            activeTab = activeTab,
            onSelectTab = onSelectTab
        )

        // Color LUT intensity slider (`Kekuatan`)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = NoctisDimens.SpaceMd, end = NoctisDimens.SpaceMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.slider_intensity),
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.TextSecondary,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(6.dp))
            NoctisSlider(
                value = tweak.intensity,
                onValueChange = onIntensityChange,
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${(tweak.intensity * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = NoctisColors.AccentAmber,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(42.dp)
            )
        }

        // Decoupled 3 simple Optical FX toggles (`Grain`, `Glow`, `Tanggal`)
        OpticalFxRow(
            opticalFx = opticalFx,
            dateStampVisible = dateStampVisible,
            onCycleGrain = onCycleGrain,
            onToggleGlow = onToggleGlow,
            onToggleDateStamp = onToggleDateStamp
        )

        Spacer(modifier = Modifier.height(8.dp))

        PresetCarousel(
            presets = filteredPresets,
            activePresetId = activePreset.id,
            onSelectPreset = onSelectPreset
        )
    }
}
