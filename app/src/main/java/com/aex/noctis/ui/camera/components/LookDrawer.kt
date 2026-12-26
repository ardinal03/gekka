package com.aex.noctis.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import com.aex.noctis.ui.theme.NoctisSlider
import kotlin.math.roundToInt

/**
 * Collapsible inline Monochrome Leica Look Drawer expanding smoothly right above the Shutter
 * while keeping the live viewfinder 100% visible for real-time grading feedback.
 */
@Composable
fun LookDrawer(
    presets: List<CameraPreset>,
    activePreset: CameraPreset,
    tagline: String,
    intensity: Float,
    onSelectPreset: (CameraPreset) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onOpenFineTweak: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = NoctisColors.SurfaceElevated.copy(alpha = 0.96f),
        border = BorderStroke(0.75.dp, NoctisColors.DividerSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 12.dp)
        ) {
            // Header: Active Look name + tagline | Atur Halus | Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = NoctisDimens.SpaceMd, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activePreset.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = NoctisColors.AccentAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = tagline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = NoctisColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 88.dp, minHeight = NoctisDimens.MinTouchTarget)
                        .clip(RoundedCornerShape(NoctisDimens.PillCorner))
                        .clickable(role = Role.Button, onClick = onOpenFineTweak),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(NoctisDimens.PillCorner),
                        color = NoctisColors.BackgroundPure,
                        border = BorderStroke(0.75.dp, NoctisColors.DividerSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = stringResource(R.string.action_tweak_fine),
                                tint = NoctisColors.AccentAmber,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.action_tweak_fine),
                                style = MaterialTheme.typography.labelMedium,
                                color = NoctisColors.TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(NoctisDimens.MinTouchTarget)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_close_drawer),
                        tint = NoctisColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(
                color = NoctisColors.DividerSubtle.copy(alpha = 0.6f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(horizontal = NoctisDimens.SpaceMd, vertical = 4.dp)
            )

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
                Spacer(modifier = Modifier.width(10.dp))
                NoctisSlider(
                    value = intensity,
                    onValueChange = onIntensityChange,
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "${(intensity * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = NoctisColors.AccentAmber
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            PresetCarousel(
                presets = presets,
                activePresetId = activePreset.id,
                onSelectPreset = onSelectPreset,
                onToggleFavorite = onToggleFavorite
            )
        }
    }
}
