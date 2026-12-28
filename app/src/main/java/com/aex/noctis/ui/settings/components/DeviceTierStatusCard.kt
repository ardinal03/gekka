package com.aex.noctis.ui.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.noctis.R
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors

@Composable
fun DeviceTierStatusCard(deviceIdentity: DeviceIdentity) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.brand_attribution).uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.6.sp
            ),
            color = NoctisColors.TextSecondary.copy(alpha = 0.78f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = NoctisStringMapper.deviceTierBadge(deviceIdentity),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
            color = NoctisColors.TextSecondary.copy(alpha = 0.56f),
            textAlign = TextAlign.Center
        )
    }
}
