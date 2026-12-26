package com.aex.noctis.ui.editor.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

@Composable
fun EditorTopBar(
    isExporting: Boolean,
    canExport: Boolean,
    onCancel: () -> Unit,
    onExport: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceMd, vertical = NoctisDimens.SpaceSm)
    ) {
        Text(
            text = stringResource(R.string.action_cancel),
            style = MaterialTheme.typography.titleMedium,
            color = NoctisColors.TextPrimary,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .clickable(onClick = onCancel)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        )

        Text(
            text = stringResource(R.string.editor_hold_compare),
            style = MaterialTheme.typography.bodyMedium,
            color = NoctisColors.TextSecondary,
            modifier = Modifier.align(Alignment.Center)
        )

        val saveEnabled = canExport && !isExporting
        Surface(
            shape = RoundedCornerShape(NoctisDimens.PillCorner),
            color = if (saveEnabled) NoctisColors.AccentAmber else NoctisColors.DividerSubtle,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .clickable(enabled = saveEnabled, onClick = onExport)
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = NoctisColors.BackgroundPure
                    )
                } else {
                    Text(
                        text = stringResource(R.string.action_save),
                        style = MaterialTheme.typography.labelMedium,
                        color = NoctisColors.BackgroundPure
                    )
                }
            }
        }
    }
}
