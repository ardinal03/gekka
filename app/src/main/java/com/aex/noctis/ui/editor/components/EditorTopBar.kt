package com.aex.noctis.ui.editor.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * Dark Leica/Hasselblad Floating Editor Top Bar:
 * - Left: ONLY `Undo` (`↶`) & `Redo` (`↷`).
 * - Right: `Kembalikan` (Revert) · `Simpan` (Save) · `⋮` (Other menu dropdown).
 * - Floats over a subtle top veil so the editor photo stays full natural size underneath.
 */
@Composable
fun EditorTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    hasAppliedEdit: Boolean,
    canExport: Boolean,
    isExporting: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRevert: () -> Unit,
    onSave: () -> Unit,
    onSaveCustomPreset: () -> Unit,
    onImportCubeLut: () -> Unit,
    onExitEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val topVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to NoctisColors.BackgroundPure.copy(alpha = 0.72f),
                0.70f to NoctisColors.BackgroundPure.copy(alpha = 0.24f),
                1.0f to Color.Transparent
            )
        )
    }

    val saveEnabled = canExport && hasAppliedEdit && !isExporting

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(topVeil)
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: ONLY Undo & Redo
        EditorTopIconAction(
            icon = Icons.AutoMirrored.Outlined.Undo,
            contentDescription = stringResource(R.string.cd_undo),
            enabled = canUndo && !isExporting,
            onClick = onUndo
        )
        EditorTopIconAction(
            icon = Icons.AutoMirrored.Outlined.Redo,
            contentDescription = stringResource(R.string.cd_redo),
            enabled = canRedo && !isExporting,
            onClick = onRedo
        )

        Spacer(modifier = Modifier.weight(1f))

        // Right: Revert · Save · Other menu dropdown
        EditorTopTextAction(
            label = stringResource(R.string.action_revert),
            color = NoctisColors.TextPrimary.copy(alpha = 0.86f),
            enabled = hasAppliedEdit && !isExporting,
            bold = false,
            onClick = onRevert
        )

        Spacer(modifier = Modifier.width(6.dp))

        if (isExporting) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 56.dp, minHeight = NoctisDimens.MinTouchTarget),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = NoctisColors.AccentAmber
                )
            }
        } else {
            EditorTopTextAction(
                label = stringResource(R.string.action_save),
                color = NoctisColors.AccentAmber,
                enabled = saveEnabled,
                bold = true,
                onClick = onSave
            )
        }

        Box {
            EditorTopIconAction(
                icon = Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.cd_more_options),
                enabled = !isExporting,
                onClick = { menuExpanded = true }
            )

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = RoundedCornerShape(10.dp),
                containerColor = Color(0xFF141416),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.10f))
            ) {
                EditorMenuActionRow(
                    label = stringResource(R.string.editor_save_preset),
                    enabled = hasAppliedEdit,
                    accent = hasAppliedEdit,
                    onClick = {
                        menuExpanded = false
                        onSaveCustomPreset()
                    }
                )
                EditorMenuActionRow(
                    label = stringResource(R.string.editor_import_cube_row),
                    enabled = true,
                    accent = false,
                    onClick = {
                        menuExpanded = false
                        onImportCubeLut()
                    }
                )
                EditorMenuActionRow(
                    label = stringResource(R.string.editor_menu_exit),
                    enabled = true,
                    accent = false,
                    onClick = {
                        menuExpanded = false
                        onExitEditor()
                    }
                )
            }
        }
    }
}

@Composable
private fun EditorTopIconAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 560f),
        label = "editor_top_icon_scale"
    )

    Box(
        modifier = Modifier
            .size(NoctisDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.28f
            }
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = NoctisColors.TextPrimary.copy(alpha = 0.90f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun EditorTopTextAction(
    label: String,
    color: Color,
    enabled: Boolean,
    bold: Boolean,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 560f),
        label = "editor_top_text_scale"
    )

    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = when {
                    !enabled -> 0.30f
                    pressed -> 0.72f
                    else -> 1f
                }
            }
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 14.sp,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun EditorMenuActionRow(
    label: String,
    enabled: Boolean,
    accent: Boolean,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressAlpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.34f
            pressed -> 0.60f
            else -> 1f
        },
        animationSpec = tween(90),
        label = "editor_menu_row_alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 176.dp, minHeight = NoctisDimens.MinTouchTarget)
            .graphicsLayer { alpha = pressAlpha }
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.5.sp,
                fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (accent) NoctisColors.AccentAmber else NoctisColors.TextPrimary
        )
    }
}
