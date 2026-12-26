package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.aex.noctis.R
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

@Composable
fun CameraPermissionGate(
    showSettingsFallback: Boolean = false,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoctisColors.BackgroundPure)
            .padding(NoctisDimens.SpaceXl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.brand_wordmark),
            style = MaterialTheme.typography.titleLarge,
            color = NoctisColors.AccentAmber
        )
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceXs))
        Text(
            text = stringResource(R.string.brand_attribution),
            style = MaterialTheme.typography.bodyMedium,
            color = NoctisColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceXl))
        Text(
            text = stringResource(R.string.permission_camera_title),
            style = MaterialTheme.typography.titleMedium,
            color = NoctisColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))
        Text(
            text = stringResource(R.string.permission_camera_body),
            style = MaterialTheme.typography.bodyMedium,
            color = NoctisColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
        Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = NoctisColors.AccentAmber,
                contentColor = NoctisColors.BackgroundPure
            )
        ) {
            Text(text = stringResource(R.string.permission_camera_button))
        }
        if (showSettingsFallback) {
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))
            OutlinedButton(onClick = onOpenSettings) {
                Text(
                    text = stringResource(R.string.permission_camera_settings_button),
                    color = NoctisColors.AccentAmber
                )
            }
        }
    }
}
