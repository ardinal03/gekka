package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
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
import kotlin.math.roundToInt

/**
 * Unobstructed Fine-Tune Sheet (`Terang / Gelap`, `Hangat / Dingin`, `Tajam / Lembut`):
 * - Uses `scrimAlpha = 0f` + `dismissOnScrimTap = true` so the live viewfinder/photo stays
 *   100% clear and true-color while tweaking, and tapping outside dismisses cleanly.
 * - Uses the unified Material 3 Expressive bipolar [NoctisExpressiveSlider] (zero duplicate
 *   intensity slider since it already lives in `LookDrawer` / `EditorControlDock`).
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
        title = stringResource(R.string.tweak_sheet_title, presetName),
        onDismiss = onDismiss,
        scrimAlpha = 0f,
        dismissOnScrimTap = true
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

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 80.dp, minHeight = NoctisDimens.MinTouchTarget)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true),
                            enabled = hasChanges,
                            role = Role.Button,
                            onClick = onReset
                        )
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = stringResource(R.string.action_reset),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (hasChanges) NoctisColors.TextPrimary else NoctisColors.TextSecondary.copy(alpha = 0.45f)
                    )
                }

                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 120.dp, minHeight = NoctisDimens.MinTouchTarget)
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
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text(
                        text = stringResource(R.string.action_save_preset),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = NoctisColors.AccentAmber
                    )
                }
            }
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
                tint = if (kotlin.math.abs(value) > 0.005f) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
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
    return when {
        pct > 0 -> "+$pct%"
        else -> "$pct%"
    }
}
