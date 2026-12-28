package com.aex.noctis.ui.settings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.ui.theme.NoctisColors

/**
 * Collapsible `Settings > Lanjutan & Lab` section (default collapsed) isolating manual Pro
 * controls cleanly away from the jargon-free main camera interface.
 */
@Composable
fun AdvancedLabSection(
    proModeEnabled: Boolean,
    filmFxControlsEnabled: Boolean,
    onProModeChange: (Boolean) -> Unit,
    onFilmFxControlsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val chevronAngle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200),
        label = "lab_chevron_angle"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.045f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 58.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(
                        bounded = true,
                        color = NoctisColors.AccentAmber.copy(alpha = 0.20f)
                    ),
                    role = Role.Button,
                    onClick = { expanded = !expanded }
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = null,
                tint = if (proModeEnabled || filmFxControlsEnabled) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_advanced_lab_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = NoctisColors.TextPrimary
                )
                Text(
                    text = stringResource(R.string.settings_advanced_lab_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NoctisColors.TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = NoctisColors.TextSecondary,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { rotationZ = chevronAngle }
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_pro_mode_title),
                    subtitle = stringResource(R.string.settings_pro_mode_subtitle),
                    checked = proModeEnabled,
                    onCheckedChange = onProModeChange
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_film_fx_title),
                    subtitle = stringResource(R.string.settings_film_fx_subtitle),
                    checked = filmFxControlsEnabled,
                    onCheckedChange = onFilmFxControlsChange
                )
            }
        }
    }
}
