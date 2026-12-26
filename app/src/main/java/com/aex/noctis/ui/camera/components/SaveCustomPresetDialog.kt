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
import com.aex.noctis.ui.theme.NoctisColors

private const val MAX_PRESET_NAME_LENGTH = 40

@Composable
fun SaveCustomPresetDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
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
