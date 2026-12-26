package com.aex.noctis.ui.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

@Composable
fun DeviceTierStatusCard(deviceIdentity: DeviceIdentity) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NoctisColors.BackgroundPure,
        border = BorderStroke(
            width = 1.dp,
            color = if (deviceIdentity.isStandardFallback) {
                NoctisColors.DividerSubtle
            } else {
                NoctisColors.AccentAmber.copy(alpha = 0.55f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (deviceIdentity.isStandardFallback) NoctisColors.TextSecondary else NoctisColors.AccentAmber
                    )
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.settings_device_section),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NoctisColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = NoctisStringMapper.deviceTierBadge(deviceIdentity),
                    style = MaterialTheme.typography.titleMedium,
                    color = NoctisColors.TextPrimary
                )
            }
        }
    }
}
