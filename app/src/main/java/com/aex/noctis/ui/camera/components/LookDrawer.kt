package com.aex.noctis.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class InlineTweakTab {
    STRENGTH, BRIGHTNESS, WARMTH, CLARITY
}

/**
 * Seamless Full-Width Zero-Pill Inline Filter Studio:
 * - Zero redundant `×` button (tap viewfinder or press Back to dismiss).
 * - Dead-center symmetrical [NoctisSlider] with centered value readout and zero horizontal divider
 *   between the slider and [PresetCarousel].
 * - Preserves scroll offset cleanly via hoisted [presetListState].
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
    presetListState: LazyListState = rememberLazyListState()
) {
    var activeTab by remember { mutableStateOf(InlineTweakTab.STRENGTH) }
    val hasModifiedTweak = tweak != SimpleTweak.DEFAULT

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Clean Header: Active Look name + tagline | Reset (if tweaked) | Save Preset
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = NoctisDimens.SpaceMd, end = 6.dp),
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
        }

        // Borderless 4-Parameter Tabs (Kekuatan | Terang | Hangat | Tajam) with radial ripples
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NoctisDimens.SpaceMd),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                modified = abs(tweak.brightness) > 0.01f,
                onClick = { activeTab = InlineTweakTab.BRIGHTNESS },
                modifier = Modifier.weight(1f)
            )
            TweakParamTab(
                label = stringResource(R.string.tweak_tab_warmth),
                selected = activeTab == InlineTweakTab.WARMTH,
                modified = abs(tweak.warmth) > 0.01f,
                onClick = { activeTab = InlineTweakTab.WARMTH },
                modifier = Modifier.weight(1f)
            )
            TweakParamTab(
                label = stringResource(R.string.tweak_tab_clarity),
                selected = activeTab == InlineTweakTab.CLARITY,
                modified = abs(tweak.clarity) > 0.01f,
                onClick = { activeTab = InlineTweakTab.CLARITY },
                modifier = Modifier.weight(1f)
            )
        }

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

        // Centered readout + 100% horizontally symmetrical edge-to-edge slider (zero divider below)
        Text(
            text = displayVal,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = NoctisColors.AccentAmber
        )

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
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NoctisDimens.SpaceMd)
        )

        Spacer(modifier = Modifier.height(6.dp))

        PresetCarousel(
            presets = presets,
            activePresetId = activePreset.id,
            onSelectPreset = onSelectPreset,
            onToggleFavorite = onToggleFavorite,
            listState = presetListState
        )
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
    val underlineWidth by animateDpAsState(
        targetValue = if (selected) 18.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
        label = "tweak_tab_underline"
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            selected -> NoctisColors.AccentAmber
            modified -> NoctisColors.AccentAmber.copy(alpha = 0.78f)
            else -> NoctisColors.TextSecondary
        },
        animationSpec = tween(180),
        label = "tweak_tab_color"
    )

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    bounded = false,
                    radius = 28.dp,
                    color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                ),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(underlineWidth)
                .height(2.dp)
                .background(NoctisColors.AccentAmber)
        )
    }
}

private fun formatSigned(value: Float): String {
    val pct = (value * 100f).roundToInt()
    return if (pct > 0) "+$pct" else "$pct"
}
