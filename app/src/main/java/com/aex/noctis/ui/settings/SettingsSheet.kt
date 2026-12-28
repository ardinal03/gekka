package com.aex.noctis.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.aex.noctis.R
import com.aex.noctis.ui.camera.components.FeedbackBanner
import com.aex.noctis.ui.settings.components.AdvancedLabSection
import com.aex.noctis.ui.settings.components.CustomPresetManagerSection
import com.aex.noctis.ui.settings.components.DeviceTierStatusCard
import com.aex.noctis.ui.settings.components.ImportLutActionRow
import com.aex.noctis.ui.settings.components.RenamePresetDialog
import com.aex.noctis.ui.settings.components.SettingsSwitchRow
import com.aex.noctis.ui.settings.components.SignatureFrameSettingsRow
import com.aex.noctis.ui.settings.components.VideoQualitySelectorRow
import com.aex.noctis.ui.theme.NoctisBottomSheet
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisDimens
import kotlinx.coroutines.delay

@Composable
fun SettingsSheet(
    visible: Boolean,
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    val cubePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importCubeLutFromUri(it.toString()) }
    }

    LaunchedEffect(visible) {
        if (!visible) {
            viewModel.onSheetDismissed()
        }
    }

    LaunchedEffect(state.feedback, state.feedbackId) {
        if (state.feedback != null) {
            delay(2_200L)
            viewModel.clearFeedback()
        }
    }

    NoctisBottomSheet(
        visible = visible,
        title = stringResource(R.string.settings_title),
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = NoctisDimens.SpaceXl, vertical = NoctisDimens.SpaceSm)
        ) {
            AnimatedVisibility(visible = state.feedback != null, enter = fadeIn(), exit = fadeOut()) {
                state.feedback?.let { fb ->
                    val text = when (fb) {
                        is SettingsFeedback.LutImported -> stringResource(R.string.feedback_lut_imported, fb.name)
                        SettingsFeedback.LutImportFailed -> stringResource(R.string.feedback_lut_failed)
                    }
                    FeedbackBanner(text = text)
                }
            }

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceSm))
            DeviceTierStatusCard(deviceIdentity = state.deviceIdentity)

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))
            ImportLutActionRow(onClick = { cubePickerLauncher.launch(arrayOf("*/*")) })

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
            VideoQualitySelectorRow(
                selected = state.settings.videoQuality,
                onSelect = viewModel::setVideoQuality
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
            SignatureFrameSettingsRow(
                config = state.settings.signatureFrame,
                onToggleEnabled = viewModel::setSignatureFrameEnabled,
                onSelectStyle = viewModel::setSignatureFrameStyle
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))
            SettingsSwitchRow(
                title = stringResource(R.string.settings_date_stamp_title),
                subtitle = stringResource(R.string.settings_date_stamp_subtitle),
                checked = state.settings.dateStampEnabled,
                onCheckedChange = viewModel::setDateStampEnabled
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))
            SettingsSwitchRow(
                title = stringResource(R.string.settings_volume_shutter_title),
                subtitle = stringResource(R.string.settings_volume_shutter_subtitle),
                checked = state.settings.volumeShutterEnabled,
                onCheckedChange = viewModel::setVolumeShutterEnabled
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
            CustomPresetManagerSection(
                customPresets = state.customPresets,
                onRenameClick = viewModel::startRenamePreset,
                onDeleteClick = viewModel::deletePreset
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
            AdvancedLabSection(
                proModeEnabled = state.settings.proModeEnabled,
                filmFxControlsEnabled = state.settings.filmFxControlsEnabled,
                onProModeChange = viewModel::setProModeEnabled,
                onFilmFxControlsChange = viewModel::setFilmFxControlsEnabled
            )

            Spacer(modifier = Modifier.height(NoctisDimens.SpaceXl))
            Text(
                text = stringResource(R.string.brand_attribution),
                style = MaterialTheme.typography.bodyMedium,
                color = NoctisColors.TextSecondary,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceLg))
        }
    }

    if (visible) {
        state.renamingPreset?.let { preset ->
            RenamePresetDialog(
                initialName = preset.name,
                onConfirm = viewModel::confirmRenamePreset,
                onDismiss = viewModel::dismissRenameDialog
            )
        }
    }
}
