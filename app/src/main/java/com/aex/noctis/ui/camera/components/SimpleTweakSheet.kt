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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.theme.NoctisBottomSheet
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import kotlin.math.roundToInt

/**
 * Jargon-free Indonesian human-slider sheet (`Kekuatan`, `Terang / Gelap`, `Hangat / Dingin`, `Tajam / Lembut`).
 * Hosted in [NoctisBottomSheet] so dragging sliders never triggers accidental sheet dismissal.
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
    NoctisBottomSheet(
        visible = visible,
        title = stringResource(R.string.tweak_sheet_title, presetName),
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = NoctisDimens.SpaceXl, vertical = NoctisDimens.SpaceSm)
        ) {
            HumanSliderRow(
                label = stringResource(R.string.slider_intensity),
                value = tweak.intensity,
                valueRange = 0f..1f,
                displayText = "${(tweak.intensity * 100f).roundToInt()}%",
                onValueChange = { v -> onUpdateTweak { it.copy(intensity = v) } }
            )
            HumanSliderRow(
                label = stringResource(R.string.slider_brightness),
                value = tweak.brightness,
                valueRange = -1f..1f,
                displayText = formatSignedPercent(tweak.brightness),
                showSunIcon = true,
                onValueChange = { v -> onUpdateTweak { it.copy(brightness = v) } }
            )
            HumanSliderRow(
                label = stringResource(R.string.slider_warmth),
                value = tweak.warmth,
                valueRange = -1f..1f,
                displayText = formatSignedPercent(tweak.warmth),
                onValueChange = { v -> onUpdateTweak { it.copy(warmth = v) } }
            )
            HumanSliderRow(
                label = stringResource(R.string.slider_clarity),
                value = tweak.clarity,
                valueRange = -1f..1f,
                displayText = formatSignedPercent(tweak.clarity),
                onValueChange = { v -> onUpdateTweak { it.copy(clarity = v) } }
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))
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
                            role = Role.Button,
                            onClick = onReset
                        )
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = stringResource(R.string.action_reset),
                        style = MaterialTheme.typography.titleMedium,
                        color = NoctisColors.TextSecondary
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
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
        }
    }
}

@Composable
private fun HumanSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayText: String,
    showSunIcon: Boolean = false,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = NoctisDimens.SpaceXs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showSunIcon) {
                    Icon(
                        imageVector = Icons.Outlined.WbSunny,
                        contentDescription = null,
                        tint = NoctisColors.AccentAmber,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = NoctisColors.TextPrimary
                )
            }
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.AccentAmber
            )
        }
        NoctisSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}

private fun formatSignedPercent(value: Float): String {
    val pct = (value * 100f).roundToInt()
    return if (pct > 0) "+$pct" else "$pct"
}
