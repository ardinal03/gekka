package com.aex.noctis.ui.editor.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisExpressiveSlider
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Tab 2 (`Atur`) of the Gallery Re-Preset Editor Dock:
 * Inline unobstructed bipolar fine-tuning sliders (`Terang / Gelap`, `Hangat / Dingin`,
 * `Tajam / Lembut`) with progressive `Reset` & `Simpan Preset` actions (zero popup sheets).
 */
@Composable
internal fun EditorAdjustPane(
    presetName: String,
    tweak: SimpleTweak,
    onUpdateTweak: ((SimpleTweak) -> SimpleTweak) -> Unit,
    onResetTweak: () -> Unit,
    onSaveCustomPresetClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val hasFineTweak = abs(tweak.brightness) > 0.005f ||
        abs(tweak.warmth) > 0.005f ||
        abs(tweak.clarity) > 0.005f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceMd)
    ) {
        // Slim 34dp editorial header with progressive Reset & Simpan Preset actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (hasFineTweak) {
                    presetName
                } else {
                    stringResource(R.string.editor_adjust_hint)
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = if (hasFineTweak) FontWeight.Medium else FontWeight.Normal
                ),
                color = NoctisColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            AnimatedVisibility(
                visible = hasFineTweak,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(100))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FlatInlineTextAction(
                        label = stringResource(R.string.action_reset),
                        icon = Icons.Outlined.RestartAlt,
                        color = NoctisColors.TextSecondary,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onResetTweak()
                        }
                    )
                    FlatInlineTextAction(
                        label = stringResource(R.string.editor_save_preset),
                        icon = null,
                        color = NoctisColors.AccentAmber,
                        bold = true,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSaveCustomPresetClick()
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        EditorBipolarSliderRow(
            icon = Icons.Outlined.WbSunny,
            label = stringResource(R.string.slider_brightness),
            value = tweak.brightness,
            onValueChange = { v -> onUpdateTweak { it.copy(brightness = v) } }
        )
        EditorBipolarSliderRow(
            icon = Icons.Outlined.Thermostat,
            label = stringResource(R.string.slider_warmth),
            value = tweak.warmth,
            onValueChange = { v -> onUpdateTweak { it.copy(warmth = v) } }
        )
        EditorBipolarSliderRow(
            icon = Icons.Outlined.AutoFixHigh,
            label = stringResource(R.string.slider_clarity),
            value = tweak.clarity,
            onValueChange = { v -> onUpdateTweak { it.copy(clarity = v) } }
        )
    }
}

@Composable
private fun EditorBipolarSliderRow(
    icon: ImageVector,
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    val active = abs(value) > 0.005f
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                color = if (active) NoctisColors.TextPrimary else NoctisColors.TextPrimary.copy(alpha = 0.78f)
            )
        }
        NoctisExpressiveSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = -1f..1f,
            formatValue = ::formatSignedPercent
        )
    }
}

@Composable
private fun FlatInlineTextAction(
    label: String,
    icon: ImageVector?,
    color: Color,
    bold: Boolean = false,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 560f),
        label = "editor_adjust_action_scale"
    )
    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (pressed) 0.70f else 1f
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = color
        )
    }
}

private fun formatSignedPercent(value: Float): String {
    val pct = (value * 100f).roundToInt()
    return if (pct > 0) "+$pct%" else "$pct%"
}
