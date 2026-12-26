package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import kotlin.math.roundToInt

private enum class InlineTweakTab {
    STRENGTH, BRIGHTNESS, WARMTH, CLARITY
}

/**
 * Samsung One UI 7 Filter Studio × Leica Inline Look Drawer:
 * - Zero blocking modal bottom sheet: all 4 human tweaks (`Kekuatan`, `Terang`, `Hangat`, `Tajam`),
 *   preset carousel, `Reset`, and `Simpan Preset` live right under the unobstructed live viewfinder!
 */
@Composable
fun LookDrawer(
    presets: List<CameraPreset>,
    activePreset: CameraPreset,
    tagline: String,
    tweak: SimpleTweak,
    onSelectPreset: (CameraPreset) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onUpdateTweak: ((SimpleTweak) -> SimpleTweak) -> Unit,
    onResetTweak: () -> Unit,
    onSaveCustomPresetClick: () -> Unit,
    onClose: () -> Unit
) {
    var activeTab by remember { mutableStateOf(InlineTweakTab.STRENGTH) }
    val hasModifiedTweak = tweak != SimpleTweak.DEFAULT

    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = NoctisColors.SurfaceElevated.copy(alpha = 0.96f),
        border = BorderStroke(0.75.dp, NoctisColors.DividerSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 10.dp)
        ) {
            // Header: Active Look name + tagline | Reset (if tweaked) | Save Preset | Close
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

                if (hasModifiedTweak) {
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

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(NoctisDimens.MinTouchTarget)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_close_drawer),
                        tint = NoctisColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 4-Parameter Inline Filter Studio Tabs (Kekuatan | Terang | Hangat | Tajam)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NoctisDimens.SpaceMd),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TweakParamTab(
                    label = stringResource(R.string.tweak_tab_strength),
                    selected = activeTab == InlineTweakTab.STRENGTH,
                    modified = tweak.intensity < 0.99f,
                    onClick = { activeTab = InlineTweakTab.STRENGTH },
                    modifier = Modifier.weight(1f)
                )
                TweakParamTab(
                    label = stringResource(R.string.tweak_tab_brightness),
                    selected = activeTab == InlineTweakTab.BRIGHTNESS,
                    modified = kotlin.math.abs(tweak.brightness) > 0.01f,
                    onClick = { activeTab = InlineTweakTab.BRIGHTNESS },
                    modifier = Modifier.weight(1f)
                )
                TweakParamTab(
                    label = stringResource(R.string.tweak_tab_warmth),
                    selected = activeTab == InlineTweakTab.WARMTH,
                    modified = kotlin.math.abs(tweak.warmth) > 0.01f,
                    onClick = { activeTab = InlineTweakTab.WARMTH },
                    modifier = Modifier.weight(1f)
                )
                TweakParamTab(
                    label = stringResource(R.string.tweak_tab_clarity),
                    selected = activeTab == InlineTweakTab.CLARITY,
                    modified = kotlin.math.abs(tweak.clarity) > 0.01f,
                    onClick = { activeTab = InlineTweakTab.CLARITY },
                    modifier = Modifier.weight(1f)
                )
            }

            // Single Precision Ruler Slider for active parameter
            val (sliderVal, sliderRange, displayVal) = when (activeTab) {
                InlineTweakTab.STRENGTH -> Triple(
                    tweak.intensity,
                    0f..1f,
                    "${(tweak.intensity * 100f).roundToInt()}%"
                )
                InlineTweakTab.BRIGHTNESS -> Triple(
                    tweak.brightness,
                    -1f..1f,
                    formatSigned(tweak.brightness)
                )
                InlineTweakTab.WARMTH -> Triple(
                    tweak.warmth,
                    -1f..1f,
                    formatSigned(tweak.warmth)
                )
                InlineTweakTab.CLARITY -> Triple(
                    tweak.clarity,
                    -1f..1f,
                    formatSigned(tweak.clarity)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NoctisDimens.SpaceMd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NoctisSlider(
                    value = sliderVal,
                    onValueChange = { next ->
                        when (activeTab) {
                            InlineTweakTab.STRENGTH -> onUpdateTweak { it.copy(intensity = next) }
                            InlineTweakTab.BRIGHTNESS -> onUpdateTweak { it.copy(brightness = next) }
                            InlineTweakTab.WARMTH -> onUpdateTweak { it.copy(warmth = next) }
                            InlineTweakTab.CLARITY -> onUpdateTweak { it.copy(clarity = next) }
                        }
                    },
                    valueRange = sliderRange,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = displayVal,
                    style = MaterialTheme.typography.labelMedium,
                    color = NoctisColors.AccentAmber
                )
            }

            HorizontalDivider(
                color = NoctisColors.DividerSubtle.copy(alpha = 0.5f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(horizontal = NoctisDimens.SpaceMd, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))

            PresetCarousel(
                presets = presets,
                activePresetId = activePreset.id,
                onSelectPreset = onSelectPreset,
                onToggleFavorite = onToggleFavorite
            )
        }
    }
}

@Composable
private fun TweakParamTab(
    label: String,
    selected: Boolean,
    modified: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) NoctisColors.BackgroundPure else NoctisColors.SurfaceElevated,
        border = BorderStroke(
            width = 0.75.dp,
            color = when {
                selected -> NoctisColors.AccentAmber
                modified -> NoctisColors.AccentAmber.copy(alpha = 0.45f)
                else -> NoctisColors.DividerSubtle
            }
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected || modified) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatSigned(value: Float): String {
    val pct = (value * 100f).roundToInt()
    return if (pct > 0) "+$pct" else "$pct"
}
