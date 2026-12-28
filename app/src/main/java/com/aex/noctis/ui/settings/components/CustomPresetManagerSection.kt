package com.aex.noctis.ui.settings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.ui.theme.NoctisColors

private const val MAX_PRESET_NAME_LENGTH = 40
private val MINI_SWATCH_SHAPE = RoundedCornerShape(4.dp)

@Composable
fun CustomPresetManagerSection(
    customPresets: List<CameraPreset>,
    onRenameClick: (CameraPreset) -> Unit,
    onDeleteClick: (String) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingDelete = customPresets.firstOrNull { it.id == pendingDeleteId }
    val hasPresets = customPresets.isNotEmpty()
    val effectiveExpanded = expanded && hasPresets

    val chevronAngle by animateFloatAsState(
        targetValue = if (effectiveExpanded) 180f else 0f,
        animationSpec = tween(200),
        label = "custom_presets_chevron"
    )
    val headerInteraction = remember { MutableInteractionSource() }
    val headerPressed by headerInteraction.collectIsPressedAsState()
    val headerAlpha by animateFloatAsState(
        targetValue = if (headerPressed && hasPresets) 0.62f else 1f,
        animationSpec = tween(90),
        label = "custom_presets_header_alpha"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .graphicsLayer { alpha = headerAlpha }
                .then(
                    if (hasPresets) {
                        Modifier.clickable(
                            interactionSource = headerInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = { expanded = !expanded }
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_custom_presets_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = NoctisColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        if (hasPresets) R.string.settings_custom_presets_subtitle else R.string.settings_custom_presets_empty
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NoctisColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            if (hasPresets) {
                Text(
                    text = "${customPresets.size}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = NoctisColors.AccentAmber
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = NoctisColors.TextSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronAngle }
                )
            } else {
                Text(
                    text = stringResource(R.string.settings_custom_presets_none),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = NoctisColors.TextSecondary.copy(alpha = 0.56f)
                )
            }
        }

        AnimatedVisibility(
            visible = effectiveExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp)
            ) {
                customPresets.forEach { preset ->
                    SettingsHairlineDivider()
                    CustomPresetItemRow(
                        preset = preset,
                        onRenameClick = { onRenameClick(preset) },
                        onDeleteClick = { pendingDeleteId = preset.id }
                    )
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
private fun CustomPresetItemRow(
    preset: CameraPreset,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val swatchColors = remember(preset.id, preset.grade, preset.lutAssetPath) {
        derivePresetSwatch(preset)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(MINI_SWATCH_SHAPE)
                .background(Brush.linearGradient(swatchColors))
                .border(0.5.dp, Color.White.copy(alpha = 0.16f), MINI_SWATCH_SHAPE)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = preset.name,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
            color = NoctisColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        FlatPresetIconAction(
            icon = Icons.Outlined.Edit,
            contentDescription = stringResource(R.string.cd_rename_preset),
            tint = NoctisColors.TextSecondary,
            onClick = onRenameClick
        )
        FlatPresetIconAction(
            icon = Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.cd_delete_preset),
            tint = NoctisColors.TextSecondary.copy(alpha = 0.78f),
            onClick = onDeleteClick
        )
    }
}

@Composable
private fun FlatPresetIconAction(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed) 0.45f else 1f,
        animationSpec = tween(90),
        label = "preset_action_alpha"
    )

    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer { this.alpha = alpha }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun derivePresetSwatch(preset: CameraPreset): List<Color> {
    if (preset.lutAssetPath != null) {
        return listOf(Color(0xFFE5A93B), Color(0xFF9C7638), Color(0xFF282522))
    }
    val g = preset.grade
    return when {
        g.saturation <= 0.20f -> listOf(Color(0xFFE4E4E6), Color(0xFF75757C), Color(0xFF1D1D20))
        g.warmth >= 0.12f -> listOf(Color(0xFFE6B668), Color(0xFFB3793B), Color(0xFF33261C))
        g.warmth <= -0.10f -> listOf(Color(0xFF8BB7D9), Color(0xFF476C8E), Color(0xFF1C2733))
        else -> listOf(Color(0xFFC9C4BC), Color(0xFF7B7771), Color(0xFF2B2A28))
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
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = NoctisColors.TextSecondary
                )
            }
        }
    )
}
