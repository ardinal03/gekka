package com.aex.noctis.ui.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

private const val MAX_PRESET_NAME_LENGTH = 40

@Composable
fun CustomPresetManagerSection(
    customPresets: List<CameraPreset>,
    onRenameClick: (CameraPreset) -> Unit,
    onDeleteClick: (String) -> Unit
) {
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingDelete = customPresets.firstOrNull { it.id == pendingDeleteId }

    SettingsGroupCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconBadge(icon = Icons.Outlined.BookmarkBorder, highlighted = customPresets.isNotEmpty())
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.settings_custom_presets_title),
                style = MaterialTheme.typography.titleMedium,
                color = NoctisColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (customPresets.isNotEmpty()) {
                Text(
                    text = "${customPresets.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = NoctisColors.AccentAmber
                )
            }
        }

        if (customPresets.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_custom_presets_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = NoctisColors.TextSecondary,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
            )
        } else {
            customPresets.forEach { preset ->
                SettingsCardDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = NoctisColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onRenameClick(preset) },
                        modifier = Modifier.size(NoctisDimens.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.cd_rename_preset),
                            tint = NoctisColors.AccentAmber,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { pendingDeleteId = preset.id },
                        modifier = Modifier.size(NoctisDimens.MinTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_preset),
                            tint = NoctisColors.AccentShutterRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            containerColor = NoctisColors.SurfaceElevated,
            title = {
                Text(
                    text = stringResource(R.string.settings_delete_confirm_title),
                    color = NoctisColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_delete_confirm_body, target.name),
                    color = NoctisColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteId = null
                        onDeleteClick(target.id)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = NoctisColors.AccentShutterRed
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = NoctisColors.TextSecondary
                    )
                }
            }
        )
    }
}

@Composable
fun RenamePresetDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName.take(MAX_PRESET_NAME_LENGTH)) }
    val trimmed = name.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NoctisColors.SurfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.settings_rename_title),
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
                        text = stringResource(R.string.settings_rename_hint),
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
