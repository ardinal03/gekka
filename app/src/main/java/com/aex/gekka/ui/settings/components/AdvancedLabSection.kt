package com.aex.gekka.ui.settings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.aex.gekka.ui.theme.GekkaIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.aex.gekka.R
import com.aex.gekka.ui.theme.GekkaColors

/**
 * Collapsible `Settings > Lanjutan & Lab` flat row (default collapsed) grouping power-user tools
 * (`Mode Pro` & `.cube` filter import) cleanly inside the flat editorial list.
 */
@Composable
fun AdvancedLabSection(
    proModeEnabled: Boolean,
    onProModeChange: (Boolean) -> Unit,
    saveOrganicDng: Boolean,
    supportsRawSensor: Boolean,
    onSaveOrganicDngChange: (Boolean) -> Unit,
    onImportLutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val expandStateDesc = stringResource(
        if (expanded) R.string.state_expanded else R.string.state_collapsed
    )
    val chevronAngle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200),
        label = "lab_chevron_angle"
    )

    val headerInteraction = remember { MutableInteractionSource() }
    val headerPressed by headerInteraction.collectIsPressedAsState()
    val headerAlpha by animateFloatAsState(
        targetValue = if (headerPressed) 0.62f else 1f,
        animationSpec = tween(90),
        label = "lab_header_press_alpha"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .graphicsLayer { alpha = headerAlpha }
                .semantics { stateDescription = expandStateDesc }
                .clickable(
                    interactionSource = headerInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = { expanded = !expanded }
                )
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_advanced_lab_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = GekkaColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.settings_advanced_lab_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GekkaColors.TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = GekkaIcons.ExpandMore,
                contentDescription = null,
                tint = GekkaColors.TextSecondary,
                modifier = Modifier
                    .size(20.dp)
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
                    .padding(start = 12.dp)
            ) {
                SettingsHairlineDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_pro_mode_title),
                    subtitle = stringResource(R.string.settings_pro_mode_subtitle),
                    checked = proModeEnabled,
                    onCheckedChange = onProModeChange
                )
                SettingsHairlineDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_save_organic_dng_title),
                    subtitle = stringResource(
                        if (supportsRawSensor) {
                            R.string.settings_save_organic_dng_subtitle
                        } else {
                            R.string.settings_save_organic_dng_unsupported
                        }
                    ),
                    checked = supportsRawSensor && saveOrganicDng,
                    enabled = supportsRawSensor,
                    onCheckedChange = onSaveOrganicDngChange
                )
                SettingsHairlineDivider()
                ImportLutActionRow(onClick = onImportLutClick)
            }
        }
    }
}
