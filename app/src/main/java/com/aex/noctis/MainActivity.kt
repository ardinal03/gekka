package com.aex.noctis

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as NoctisApplication).container
        val deviceIdentity = container.getDeviceIdentity(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL
        )

        setContent {
            val presets by container.observePresets().collectAsState()
            NoctisTheme {
                NoctisBootstrapScreen(
                    deviceIdentity = deviceIdentity,
                    presetCount = presets.size
                )
            }
        }
    }
}

@Composable
private fun NoctisBootstrapScreen(
    deviceIdentity: DeviceIdentity,
    presetCount: Int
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
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
        Text(
            text = NoctisStringMapper.deviceTierBadge(deviceIdentity),
            style = MaterialTheme.typography.labelMedium,
            color = NoctisColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))
        Text(
            text = pluralStringResource(R.plurals.bootstrap_presets_ready, presetCount, presetCount),
            style = MaterialTheme.typography.bodyMedium,
            color = NoctisColors.TextSecondary
        )
    }
}
