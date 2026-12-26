package com.aex.noctis.ui.editor.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceMd, vertical = NoctisDimens.SpaceSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        TextButton(onClick = onCancel) {
            Text(
                text = stringResource(R.string.action_cancel),
                color = NoctisColors.TextPrimary
            )
        }

        Text(
            text = stringResource(R.string.editor_hold_compare),
            style = MaterialTheme.typography.bodyMedium,
            color = NoctisColors.TextSecondary
        )

        Button(
            onClick = onExport,
            enabled = canExport && !isExporting,
            colors = ButtonDefaults.buttonColors(
                containerColor = NoctisColors.AccentAmber,
                contentColor = NoctisColors.BackgroundPure
            )
        ) {
            if (isExporting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = NoctisColors.BackgroundPure
                )
            } else {
                Text(text = stringResource(R.string.action_save))
            }
        }
    }
}
