package com.aex.gekka.ui.settings.components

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
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDialogTextField
import com.aex.gekka.ui.theme.GekkaEditorialDialog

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
                    color = GekkaColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        if (hasPresets) R.string.settings_custom_presets_subtitle else R.string.settings_custom_presets_empty
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GekkaColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            if (hasPresets) {
                val countCd = pluralStringResource(
                    R.plurals.cd_custom_preset_count,
                    customPresets.size,
                    customPresets.size
                )
                Text(
                    text = "${customPresets.size}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = GekkaColors.AccentAmber,
                    modifier = Modifier.semantics { contentDescription = countCd }
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = GekkaColors.TextSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronAngle }
                )
            } else {
                Text(
                    text = stringResource(R.string.settings_custom_presets_none),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = GekkaColors.TextSecondary.copy(alpha = 0.56f)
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
        GekkaEditorialDialog(
            title = stringResource(R.string.settings_delete_confirm_title),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                pendingDeleteId = null
                onDeleteClick(target.id)
            },
            onDismiss = { pendingDeleteId = null }
        ) {
            val hasUserLut = target.lutAssetPath?.startsWith("luts/") == true
            Text(
                text = stringResource(
                    if (hasUserLut) {
                        R.string.settings_delete_confirm_body_lut
                    } else {
                        R.string.settings_delete_confirm_body
                    },
                    target.name
                ),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = GekkaColors.TextSecondary
            )
        }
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
            color = GekkaColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        FlatPresetIconAction(
            icon = Icons.Outlined.Edit,
            contentDescription = stringResource(R.string.cd_rename_preset),
            tint = GekkaColors.TextSecondary,
            onClick = onRenameClick
        )
        FlatPresetIconAction(
            icon = Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.cd_delete_preset),
            tint = GekkaColors.TextSecondary.copy(alpha = 0.78f),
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
            .size(48.dp)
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
    if (preset.lutAssetPath != null && !Storage.isBundledLutPath(preset.lutAssetPath)) {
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
    val textState = rememberTextFieldState(initialText = initialName.take(MAX_PRESET_NAME_LENGTH))
    val trimmed = textState.text.toString().trim()

    GekkaEditorialDialog(
        title = stringResource(R.string.settings_rename_title),
        confirmLabel = stringResource(R.string.action_save),
        confirmEnabled = trimmed.isNotEmpty(),
        onConfirm = { onConfirm(trimmed) },
        onDismiss = onDismiss
    ) {
        GekkaDialogTextField(
            state = textState,
            placeholder = stringResource(R.string.settings_rename_hint),
            maxLength = MAX_PRESET_NAME_LENGTH,
            onDone = { if (trimmed.isNotEmpty()) onConfirm(trimmed) }
        )
    }
}
