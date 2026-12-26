package com.aex.noctis.ui.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.aex.noctis.R
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import kotlin.math.roundToInt

/**
 * Jargon-free Indonesian human-slider sheet (`Kekuatan`, `Terang / Gelap`, `Hangat / Dingin`, `Tajam / Lembut`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleTweakSheet(
    presetName: String,
    tweak: SimpleTweak,
    onUpdateTweak: ((SimpleTweak) -> SimpleTweak) -> Unit,
    onReset: () -> Unit,
    onSaveNewPresetClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoctisColors.SurfaceElevated,
        shape = RoundedCornerShape(topStart = NoctisDimens.SheetCorner, topEnd = NoctisDimens.SheetCorner)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NoctisDimens.SpaceXl, vertical = NoctisDimens.SpaceMd)
        ) {
            Text(
                text = stringResource(R.string.tweak_sheet_title, presetName),
                style = MaterialTheme.typography.titleMedium,
                color = NoctisColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))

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
                horizontalArrangement = Arrangement.spacedBy(NoctisDimens.SpaceSm)
            ) {
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = stringResource(R.string.action_reset), color = NoctisColors.TextPrimary)
                }
                Button(
                    onClick = onSaveNewPresetClick,
                    modifier = Modifier.weight(1.4f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NoctisColors.AccentAmber,
                        contentColor = NoctisColors.BackgroundPure
                    )
                ) {
                    Text(text = stringResource(R.string.action_save_preset))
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
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.TextPrimary
            )
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.AccentAmber
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = NoctisColors.AccentAmber,
                activeTrackColor = NoctisColors.AccentAmber,
                inactiveTrackColor = NoctisColors.DividerSubtle
            )
        )
    }
}

@Composable
fun SaveCustomPresetDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NoctisColors.SurfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.dialog_save_preset_title),
                color = NoctisColors.TextPrimary
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.dialog_save_preset_hint),
                        color = NoctisColors.TextSecondary
                    )
                }
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) {
                Text(text = stringResource(R.string.action_save), color = NoctisColors.AccentAmber)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel), color = NoctisColors.TextSecondary)
            }
        }
    )
}

private fun formatSignedPercent(value: Float): String {
    val pct = (value * 100f).roundToInt()
    return if (pct > 0) "+$pct" else "$pct"
}
