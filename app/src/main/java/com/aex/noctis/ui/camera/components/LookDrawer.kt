package com.aex.noctis.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.GrainLevel
import com.aex.noctis.domain.model.OpticalFxState
import com.aex.noctis.domain.model.PresetTab
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import kotlin.math.roundToInt

/**
 * Compact Inline Filter Studio (Step 2 — Row 1 + Row 2 active; Row 3 staged next):
 * - Row 1: Editorial preset category tabs (`★ Pilihan` · `Analog` · `2000-an` · `Modern` · `Kustom`) + `Atur`.
 * - Row 2: Slim combined bar — `Kekuatan` intensity slider on the left + 3 compact circular
 *   Optical FX icon buttons (`Grain` with 1/2 level dots, `Glow`, `Tanggal`) on the right.
 */
@Composable
fun LookDrawer(
    presets: List<CameraPreset>,
    activeTab: PresetTab,
    tweak: SimpleTweak,
    opticalFx: OpticalFxState,
    dateStampVisible: Boolean,
    onSelectTab: (PresetTab) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onCycleGrain: () -> Unit,
    onToggleGlow: () -> Unit,
    onToggleDateStamp: () -> Unit,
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

        // Row 2: Slim `Kekuatan` slider + 3 clean icon-only Optical FX toggles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = NoctisDimens.SpaceMd, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NoctisSlider(
                value = tweak.intensity,
                onValueChange = onIntensityChange,
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${(tweak.intensity * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = NoctisColors.AccentAmber,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(38.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))

            val grainStateLabel = stringResource(NoctisStringMapper.grainLevelRes(opticalFx.grain))
            CompactFxIconButton(
                icon = Icons.Outlined.Grain,
                contentDescription = stringResource(R.string.fx_grain_format, grainStateLabel),
                active = opticalFx.grain != GrainLevel.OFF,
                levelDots = when (opticalFx.grain) {
                    GrainLevel.OFF -> 0
                    GrainLevel.SOFT -> 1
                    GrainLevel.COARSE -> 2
                },
                onClick = onCycleGrain
            )

            CompactFxIconButton(
                icon = Icons.Outlined.AutoAwesome,
                contentDescription = stringResource(
                    if (opticalFx.glowEnabled) R.string.fx_glow_on else R.string.fx_glow_off
                ),
                active = opticalFx.glowEnabled,
                onClick = onToggleGlow
            )

            if (dateStampVisible) {
                CompactFxIconButton(
                    icon = Icons.Outlined.Event,
                    contentDescription = stringResource(
                        if (opticalFx.dateStampEnabled) R.string.fx_date_on else R.string.fx_date_off
                    ),
                    active = opticalFx.dateStampEnabled,
                    onClick = onToggleDateStamp
                )
            }
        }
    }
}

@Composable
private fun CompactFxIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    levelDots: Int = 0
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1.0f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 560f),
        label = "compact_fx_scale"
    )
    val bgTint by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(160),
        label = "compact_fx_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.72f),
        animationSpec = tween(160),
        label = "compact_fx_tint"
    )

    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bgTint)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = NoctisColors.AccentAmber.copy(alpha = 0.26f)),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
            if (levelDots > 0) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(levelDots) {
                        Box(
                            modifier = Modifier
                                .size(3.dp)
                                .clip(CircleShape)
                                .background(NoctisColors.AccentAmber)
                        )
                    }
                }
            }
        }
    }
}
