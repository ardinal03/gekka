package com.aex.noctis.ui.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens

@Composable
fun ImportLutActionRow(onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NoctisColors.BackgroundPure,
        border = BorderStroke(1.dp, NoctisColors.DividerSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.FileUpload,
                contentDescription = stringResource(R.string.settings_import_lut_title),
                tint = NoctisColors.AccentAmber,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_import_lut_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = NoctisColors.TextPrimary
                )
                Text(
                    text = stringResource(R.string.settings_import_lut_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NoctisColors.TextSecondary
                )
            }
        }
    }
}

@Composable
fun VideoQualitySelectorRow(
    selected: VideoQualityOption,
    onSelect: (VideoQualityOption) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_video_quality_title),
            style = MaterialTheme.typography.titleMedium,
            color = NoctisColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VideoQualityOption.entries.forEach { option ->
                val active = option == selected
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) NoctisColors.AccentAmber else NoctisColors.BackgroundPure,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (active) NoctisColors.AccentAmber else NoctisColors.DividerSubtle
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(option) }
                ) {
                    Text(
                        text = stringResource(NoctisStringMapper.videoQualityRes(option)),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) NoctisColors.BackgroundPure else NoctisColors.TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp, horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SignatureFrameSettingsRow(
    config: SignatureFrameConfig,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectStyle: (SignatureFrameStyle) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings_signature_frame_title),
            subtitle = stringResource(R.string.settings_signature_frame_subtitle),
            checked = config.enabled,
            onCheckedChange = onToggleEnabled
        )
        if (config.enabled) {
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceXs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(NoctisDimens.SpaceSm)
            ) {
                StyleChoiceChip(
                    label = stringResource(R.string.settings_frame_style_white),
                    selected = config.style == SignatureFrameStyle.CLEAN_WHITE,
                    onClick = { onSelectStyle(SignatureFrameStyle.CLEAN_WHITE) },
                    modifier = Modifier.weight(1f)
                )
                StyleChoiceChip(
                    label = stringResource(R.string.settings_frame_style_black),
                    selected = config.style == SignatureFrameStyle.MATTE_BLACK,
                    onClick = { onSelectStyle(SignatureFrameStyle.MATTE_BLACK) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = NoctisColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = NoctisColors.TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = NoctisColors.BackgroundPure,
                checkedTrackColor = NoctisColors.AccentAmber,
                uncheckedThumbColor = NoctisColors.TextSecondary,
                uncheckedTrackColor = NoctisColors.DividerSubtle
            )
        )
    }
}

@Composable
private fun StyleChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) NoctisColors.AccentAmber else NoctisColors.BackgroundPure,
        border = BorderStroke(1.dp, if (selected) NoctisColors.AccentAmber else NoctisColors.DividerSubtle),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) NoctisColors.BackgroundPure else NoctisColors.TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp, horizontal = 12.dp)
        )
    }
}
