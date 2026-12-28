package com.aex.noctis.ui.camera.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.aex.noctis.R
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.ui.theme.NoctisColors
import kotlin.math.abs

private const val MAX_PRESET_NAME_LENGTH = 40

/**
 * Generates a natural Indonesian preset name suggestion from the dominant tweak axis so newbies
 * can save a custom preset in 1 tap without struggling to invent a name (e.g. `"Gold 200 · Hangat"`).
 */
fun suggestCustomPresetName(basePresetName: String, tweak: SimpleTweak): String {
    val axes = listOf(
        abs(tweak.warmth) to if (tweak.warmth >= 0f) "Hangat" else "Sejuk",
        abs(tweak.brightness) to if (tweak.brightness >= 0f) "Cerah" else "Gelap",
        abs(tweak.clarity) to if (tweak.clarity >= 0f) "Tajam" else "Lembut"
    )
    val dominant = axes.maxByOrNull { it.first }
    val mood = if (dominant != null && dominant.first >= 0.05f) dominant.second else "Halus"
    return "$basePresetName · $mood".take(MAX_PRESET_NAME_LENGTH)
}

@Composable
fun SaveCustomPresetDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    suggestedName: String = ""
) {
    var name by rememberSaveable(suggestedName) {
        mutableStateOf(suggestedName.take(MAX_PRESET_NAME_LENGTH))
    }
    val trimmed = name.trim()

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
                onValueChange = { if (it.length <= MAX_PRESET_NAME_LENGTH) name = it },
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
            TextButton(
                onClick = { onConfirm(trimmed) },
                enabled = trimmed.isNotEmpty()
            ) {
                Text(
                    text = stringResource(R.string.action_save),
                    color = if (trimmed.isNotEmpty()) NoctisColors.AccentAmber else NoctisColors.TextSecondary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel), color = NoctisColors.TextSecondary)
            }
        }
    )
}
