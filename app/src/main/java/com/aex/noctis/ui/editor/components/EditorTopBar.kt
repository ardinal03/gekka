package com.aex.noctis.ui.editor.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * Seamless Zero-Pill Editor Top Bar:
 * - Borderless `Batal` | `48dp` Gallery Photo Picker | hint text | bold Warm Amber `Simpan`.
 */
@Composable
fun EditorTopBar(
    isExporting: Boolean,
    canExport: Boolean,
    hasAppliedEdit: Boolean,
    onCancel: () -> Unit,
    onPickOtherPhoto: () -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceMd, vertical = NoctisDimens.SpaceXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 56.dp, minHeight = NoctisDimens.MinTouchTarget)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true),
                    enabled = !isExporting,
                    role = Role.Button,
                    onClick = onCancel
                )
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = stringResource(R.string.action_cancel),
                style = MaterialTheme.typography.titleMedium,
                color = if (isExporting) NoctisColors.TextSecondary else NoctisColors.TextPrimary
            )
        }

        IconButton(
            onClick = onPickOtherPhoto,
            enabled = !isExporting,
            modifier = Modifier.size(NoctisDimens.MinTouchTarget)
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = stringResource(R.string.cd_pick_other_photo),
                tint = if (isExporting) NoctisColors.TextSecondary else NoctisColors.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Text(
            text = stringResource(
                if (hasAppliedEdit) R.string.editor_hold_compare else R.string.editor_preview_hint
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = NoctisColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp)
        )

        val saveEnabled = canExport && hasAppliedEdit && !isExporting
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 68.dp, minHeight = NoctisDimens.MinTouchTarget)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(
                        bounded = true,
                        color = NoctisColors.AccentAmber.copy(alpha = 0.28f)
                    ),
                    enabled = saveEnabled,
                    role = Role.Button,
                    onClick = onExport
                )
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (isExporting) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp),
                    strokeWidth = 2.dp,
                    color = NoctisColors.AccentAmber
                )
            } else {
                Text(
                    text = stringResource(R.string.action_save),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (saveEnabled) {
                        NoctisColors.AccentAmber
                    } else {
                        NoctisColors.TextSecondary.copy(alpha = 0.42f)
                    },
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
        }
    }
}
