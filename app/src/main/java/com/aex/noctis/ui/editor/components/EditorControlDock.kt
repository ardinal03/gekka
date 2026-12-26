package com.aex.noctis.ui.editor.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.ui.camera.components.PresetCarousel
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import kotlin.math.roundToInt

/**
 * Seamless Zero-Pill Gallery Re-Preset Editor Control Dock.
 */
@Composable
fun EditorControlDock(
    presets: List<CameraPreset>,
    activePresetId: String,
    intensity: Float,
    signatureFrame: SignatureFrameConfig,
    onSelectPreset: (CameraPreset) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onOpenTweakSheet: () -> Unit,
    onCycleSignatureFrame: () -> Unit,
    onImportCubeLutClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = NoctisDimens.SpaceMd)
    ) {
        // Inline Kekuatan (0-100%) slider
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NoctisDimens.SpaceMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.slider_intensity),
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.TextSecondary
            )
            Spacer(modifier = Modifier.width(NoctisDimens.SpaceSm))
            NoctisSlider(
                value = intensity,
                onValueChange = onIntensityChange,
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(NoctisDimens.SpaceSm))
            Text(
                text = "${(intensity * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = NoctisColors.AccentAmber
            )
        }

        // Borderless quick actions: Atur | Frame | Impor .cube
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NoctisDimens.SpaceMd, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EditorFlatAction(
                icon = Icons.Outlined.Tune,
                label = stringResource(R.string.action_tweak),
                highlighted = false,
                onClick = onOpenTweakSheet,
                modifier = Modifier.weight(1f)
            )
            EditorFlatAction(
                icon = Icons.Outlined.CropFree,
                label = when {
                    !signatureFrame.enabled -> stringResource(R.string.editor_frame_off)
                    signatureFrame.style == SignatureFrameStyle.CLEAN_WHITE -> stringResource(R.string.editor_frame_white)
                    else -> stringResource(R.string.editor_frame_black)
                },
                highlighted = signatureFrame.enabled,
                onClick = onCycleSignatureFrame,
                modifier = Modifier.weight(1.2f)
            )
            EditorFlatAction(
                icon = Icons.Outlined.FileUpload,
                label = stringResource(R.string.editor_import_cube),
                highlighted = false,
                onClick = onImportCubeLutClick,
                modifier = Modifier.weight(1.1f)
            )
        }

        Spacer(modifier = Modifier.height(NoctisDimens.SpaceXs))

        PresetCarousel(
            presets = presets,
            activePresetId = activePresetId,
            onSelectPreset = onSelectPreset,
            onToggleFavorite = onToggleFavorite
        )
    }
}

@Composable
private fun EditorFlatAction(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = NoctisDimens.MinTouchTarget)
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    bounded = false,
                    radius = 30.dp,
                    color = NoctisColors.AccentAmber.copy(alpha = 0.24f)
                ),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) NoctisColors.AccentAmber else NoctisColors.TextPrimary.copy(alpha = 0.82f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) NoctisColors.AccentAmber else NoctisColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
