package com.aex.gekka.ui.camera.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.aex.gekka.R
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens

@Composable
fun CameraPermissionGate(
    showSettingsFallback: Boolean = false,
    isPermanentlyDenied: Boolean = false,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GekkaColors.BackgroundPure)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(GekkaDimens.SpaceXl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.brand_wordmark),
            style = MaterialTheme.typography.titleLarge,
            color = GekkaColors.AccentAmber
        )
        Spacer(modifier = Modifier.height(GekkaDimens.SpaceXs))
        Text(
            text = stringResource(R.string.brand_attribution),
            style = MaterialTheme.typography.bodyMedium,
            color = GekkaColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(GekkaDimens.SpaceXl))
        Text(
            text = stringResource(R.string.permission_camera_title),
            style = MaterialTheme.typography.titleMedium,
            color = GekkaColors.TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(GekkaDimens.SpaceSm))
        Text(
            text = stringResource(
                when {
                    isPermanentlyDenied -> R.string.permission_camera_permanently_denied_body
                    showSettingsFallback -> R.string.permission_camera_retry_body
                    else -> R.string.permission_camera_body
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = GekkaColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(GekkaDimens.SpaceLg))
        if (isPermanentlyDenied) {
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.defaultMinSize(minHeight = GekkaDimens.MinTouchTarget),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GekkaColors.AccentAmber,
                    contentColor = GekkaColors.BackgroundPure
                )
            ) {
                Text(text = stringResource(R.string.permission_camera_settings_button))
            }
        } else {
            Button(
                onClick = onRequestPermission,
                modifier = Modifier.defaultMinSize(minHeight = GekkaDimens.MinTouchTarget),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GekkaColors.AccentAmber,
                    contentColor = GekkaColors.BackgroundPure
                )
            ) {
                Text(text = stringResource(R.string.permission_camera_button))
            }
            if (showSettingsFallback) {
                Spacer(modifier = Modifier.height(GekkaDimens.SpaceSm))
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.defaultMinSize(minHeight = GekkaDimens.MinTouchTarget)
                ) {
                    Text(
                        text = stringResource(R.string.permission_camera_settings_button),
                        color = GekkaColors.AccentAmber
                    )
                }
            }
        }
    }
}
