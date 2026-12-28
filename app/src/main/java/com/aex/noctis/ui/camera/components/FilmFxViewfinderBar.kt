package com.aex.noctis.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.ui.graphics.graphicsLayer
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
 * Exclusive Opt-In Viewfinder Film FX Bar (`Grain` & `Glow` + 1-tap `×` hide):
 * - Hidden by default (enabled via `Settings > Lanjutan & Lab > Efek Film`), mirroring [HiddenProBar]
 *   so casual users see a clean viewfinder while enthusiasts get instant Grain/Glow control.
 */
@Composable
fun FilmFxViewfinderBar(
    opticalFx: OpticalFxState,
    onCycleGrain: () -> Unit,
    onToggleGlow: () -> Unit,
    onHideBar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val grainStateLabel = stringResource(NoctisStringMapper.grainLevelRes(opticalFx.grain))
    val glowLabel = stringResource(if (opticalFx.glowEnabled) R.string.fx_glow_on else R.string.fx_glow_off)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = NoctisDimens.SpaceMd),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilmFxChip(
            icon = Icons.Outlined.Grain,
            label = stringResource(R.string.fx_grain_format, grainStateLabel),
            active = opticalFx.grain != GrainLevel.OFF,
            onClick = onCycleGrain,
            modifier = Modifier.weight(1f)
        )

        FilmFxChip(
            icon = Icons.Outlined.AutoAwesome,
            label = glowLabel,
            active = opticalFx.glowEnabled,
            onClick = onToggleGlow,
            modifier = Modifier.weight(1f)
        )

        Box(
            modifier = Modifier
                .size(NoctisDimens.MinTouchTarget)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = NoctisColors.AccentAmber.copy(alpha = 0.24f)),
                    role = Role.Button,
                    onClick = onHideBar
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cd_hide_film_fx),
                tint = NoctisColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun FilmFxChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1.0f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 560f),
        label = "film_fx_chip_scale"
    )
    val bgTint by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f),
        animationSpec = tween(160),
        label = "film_fx_chip_bg"
    )
    val tint by animateColorAsState(
        targetValue = if (active) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.84f),
        animationSpec = tween(160),
        label = "film_fx_chip_tint"
    )

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(bgTint)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = NoctisColors.AccentAmber.copy(alpha = 0.24f)),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
