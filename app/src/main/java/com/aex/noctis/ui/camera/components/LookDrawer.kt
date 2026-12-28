package com.aex.noctis.ui.camera.components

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

/**
 * Compact Inline Filter Studio (Step 1 — Row 1 only while iterating row-by-row):
 * - Left: Editorial preset category tabs (`★ Pilihan` · `Analog` · `2000-an` · `Modern` · `Kustom`).
 * - Right: Single `48dp` `Atur` (`Tune`) button opening fine-tune controls & custom preset save.
 */
@Composable
fun LookDrawer(
    presets: List<CameraPreset>,
    activeTab: PresetTab,
    tweak: SimpleTweak,
    onSelectTab: (PresetTab) -> Unit,
    onOpenTweakSheet: () -> Unit
) {
    val visibleTabs = remember(presets) { PresetTab.visibleTabs(presets) }
    val hasFineTweak = tweak.brightness != 0f || tweak.warmth != 0f || tweak.clarity != 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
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
}
