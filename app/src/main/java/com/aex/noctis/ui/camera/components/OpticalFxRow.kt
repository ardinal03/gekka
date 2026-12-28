package com.aex.noctis.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.GrainLevel
import com.aex.noctis.domain.model.OpticalFxState
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

/**
 * Decoupled 3-Toggle Optical FX strip (`Grain: Mati/Halus/Kasar`, `Glow: Mati/Nyala`,
 * `Tanggal: Mati/Nyala`) shared identically by Camera [LookDrawer] and Gallery Re-Preset Editor.
 */
@Composable
fun OpticalFxRow(
    opticalFx: OpticalFxState,
    onCycleGrain: () -> Unit,
    onToggleGlow: () -> Unit,
    onToggleDateStamp: () -> Unit,
    modifier: Modifier = Modifier,
    dateStampVisible: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceMd),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val grainStateLabel = stringResource(NoctisStringMapper.grainLevelRes(opticalFx.grain))
        OpticalFxToggleItem(
            icon = Icons.Outlined.Grain,
            label = stringResource(R.string.fx_grain_format, grainStateLabel),
            active = opticalFx.grain != GrainLevel.OFF,
            onClick = onCycleGrain,
            modifier = Modifier.weight(1.1f)
        )

        val glowLabel = if (opticalFx.glowEnabled) {
            stringResource(R.string.fx_glow_on)
        } else {
            stringResource(R.string.fx_glow_off)
        }
        OpticalFxToggleItem(
            icon = Icons.Outlined.AutoAwesome,
            label = glowLabel,
            active = opticalFx.glowEnabled,
            onClick = onToggleGlow,
            modifier = Modifier.weight(0.95f)
        )

        if (dateStampVisible) {
            val dateLabel = if (opticalFx.dateStampEnabled) {
                stringResource(R.string.fx_date_on)
            } else {
                stringResource(R.string.fx_date_off)
            }
            OpticalFxToggleItem(
                icon = Icons.Outlined.Event,
                label = dateLabel,
                active = opticalFx.dateStampEnabled,
                onClick = onToggleDateStamp,
                modifier = Modifier.weight(1.05f)
            )
        }
    }
}

@Composable
private fun OpticalFxToggleItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgTint by animateColorAsState(
        targetValue = if (active) {
            NoctisColors.AccentAmber.copy(alpha = 0.14f)
        } else {
            Color.White.copy(alpha = 0.045f)
        },
        animationSpec = tween(160),
        label = "fx_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber else NoctisColors.TextSecondary,
        animationSpec = tween(160),
        label = "fx_fg"
    )

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgTint)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    bounded = true,
                    color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                ),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
