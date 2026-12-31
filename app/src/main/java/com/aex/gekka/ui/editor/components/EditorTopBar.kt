package com.aex.gekka.ui.editor.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

/**
 * Clean Dark Leica Floating Editor Top Bar (zero hidden dropdowns):
 * - Left: Direct `←` Close/Back + `Undo` (`↶`) & `Redo` (`↷`).
 * - Right: `Kembalikan` (Revert) · direct `Simpan Preset` bookmark (only when edited) · `Simpan` (Amber).
 */
@Composable
fun EditorTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    hasAppliedEdit: Boolean,
    canSaveCustomPreset: Boolean,
    canExport: Boolean,
    isExporting: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRevert: () -> Unit,
    onSave: () -> Unit,
    onSaveCustomPreset: () -> Unit,
    onExitEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to GekkaColors.BackgroundPure.copy(alpha = 0.72f),
                0.70f to GekkaColors.BackgroundPure.copy(alpha = 0.24f),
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
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EditorTopIconAction(
            icon = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.cd_close_editor),
            enabled = !isExporting,
            onClick = onExitEditor
        )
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

        AnimatedVisibility(
            visible = canSaveCustomPreset && !isExporting,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120))
        ) {
            EditorTopIconAction(
                icon = Icons.Outlined.BookmarkAdd,
                contentDescription = stringResource(R.string.editor_save_preset),
                enabled = canSaveCustomPreset && !isExporting,
                tint = GekkaColors.TextPrimary.copy(alpha = 0.86f),
                onClick = onSaveCustomPreset
            )
        }

        EditorTopIconAction(
            icon = Icons.Outlined.RestartAlt,
            contentDescription = stringResource(R.string.action_revert),
            enabled = hasAppliedEdit && !isExporting,
            tint = GekkaColors.TextPrimary.copy(alpha = 0.86f),
            onClick = onRevert
        )

        Spacer(modifier = Modifier.width(2.dp))

        if (isExporting) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 56.dp, minHeight = GekkaDimens.MinTouchTarget),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = GekkaColors.AccentAmber
                )
            }
        } else {
            EditorTopTextAction(
                label = stringResource(R.string.action_save),
                color = GekkaColors.AccentAmber,
                enabled = saveEnabled,
                bold = true,
                onClick = onSave
            )
        }
    }
}

@Composable
private fun EditorTopIconAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    tint: Color = GekkaColors.TextPrimary.copy(alpha = 0.90f),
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
            .size(GekkaDimens.MinTouchTarget)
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
            tint = tint,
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
            .defaultMinSize(minHeight = GekkaDimens.MinTouchTarget)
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
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
