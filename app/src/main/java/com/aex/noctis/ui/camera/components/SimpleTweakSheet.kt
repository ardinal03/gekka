package com.aex.noctis.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.theme.NoctisBottomSheet
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisExpressiveSlider
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Minimal Unobstructed Fine-Tune Sheet (`Terang / Gelap`, `Hangat / Dingin`, `Tajam / Lembut`):
 * - Zero dark scrim (`scrimAlpha = 0f`) + tap-outside/swipe-down dismiss (no redundant `Selesai`
 *   button or bottom footer bar).
 * - Progressive disclosure: `Reset` icon & `Simpan` appear cleanly in the header ONLY after the
 *   user actually adjusts a slider (0 action buttons when untouched).
 */
@Composable
fun SimpleTweakSheet(
    visible: Boolean,
    presetName: String,
    tweak: SimpleTweak,
    onUpdateTweak: ((SimpleTweak) -> SimpleTweak) -> Unit,
    onReset: () -> Unit,
    onSaveNewPresetClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val hasChanges = tweak != SimpleTweak.DEFAULT

    NoctisBottomSheet(
        visible = visible,
        title = presetName,
        onDismiss = onDismiss,
        scrimAlpha = 0f,
        dismissOnScrimTap = true,
        showDoneAction = false,
        headerAction = {
            AnimatedVisibility(
                visible = hasChanges,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(120))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onReset,
                        modifier = Modifier.size(NoctisDimens.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = stringResource(R.string.action_reset),
                            tint = NoctisColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 60.dp, minHeight = NoctisDimens.MinTouchTarget)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(
                                    bounded = true,
                                    color = NoctisColors.AccentAmber.copy(alpha = 0.28f)
                                ),
                                role = Role.Button,
                                onClick = onSaveNewPresetClick
                            )
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Text(
                            text = stringResource(R.string.action_save),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = NoctisColors.AccentAmber
                        )
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = NoctisDimens.SpaceXl, vertical = NoctisDimens.SpaceXs)
        ) {
            HumanSliderRow(
                icon = Icons.Outlined.WbSunny,
                label = stringResource(R.string.slider_brightness),
                value = tweak.brightness,
                onValueChange = { v -> onUpdateTweak { it.copy(brightness = v) } }
            )
            HumanSliderRow(
                icon = Icons.Outlined.Thermostat,
                label = stringResource(R.string.slider_warmth),
                value = tweak.warmth,
                onValueChange = { v -> onUpdateTweak { it.copy(warmth = v) } }
            )
            HumanSliderRow(
                icon = Icons.Outlined.AutoFixHigh,
                label = stringResource(R.string.slider_clarity),
                value = tweak.clarity,
                onValueChange = { v -> onUpdateTweak { it.copy(clarity = v) } }
            )
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))
        }
    }
}

@Composable
private fun HumanSliderRow(
    icon: ImageVector,
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = NoctisDimens.SpaceXs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (abs(value) > 0.005f) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.TextPrimary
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

private fun formatSignedPercent(value: Float): String {
    val pct = (value * 100f).roundToInt()
    return if (pct > 0) "+$pct%" else "$pct%"
}
