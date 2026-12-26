package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.SmartHint
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * Seamless Zero-Pill Whisper Smart Hint strip fading smoothly into the viewfinder edges.
 */
@Composable
fun SmartHintChip(
    hint: SmartHint,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val veil = remember {
        Brush.horizontalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.10f to Color.Black.copy(alpha = 0.68f),
                0.90f to Color.Black.copy(alpha = 0.68f),
                1.0f to Color.Transparent
            )
        )
    }
    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.85f),
            offset = Offset(0f, 1.5f),
            blurRadius = 6f
        )
    }

    Row(
        modifier = Modifier
            .background(veil)
            .padding(start = 22.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
                .clickable(role = Role.Button, onClick = onApply)
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(NoctisStringMapper.smartHintRes(hint.type)),
                style = MaterialTheme.typography.labelMedium.copy(shadow = textShadow),
                color = NoctisColors.TextPrimary
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.action_apply),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    shadow = textShadow
                ),
                color = NoctisColors.AccentAmber
            )
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(NoctisDimens.MinTouchTarget)
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cd_dismiss),
                tint = NoctisColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
