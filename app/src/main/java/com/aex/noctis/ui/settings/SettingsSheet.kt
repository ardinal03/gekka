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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aex.noctis.R
import com.aex.noctis.ui.camera.components.FeedbackBanner
import com.aex.noctis.ui.settings.components.AdvancedLabSection
import com.aex.noctis.ui.settings.components.CustomPresetManagerSection
import com.aex.noctis.ui.settings.components.DeviceTierStatusCard
import com.aex.noctis.ui.settings.components.RenamePresetDialog
import com.aex.noctis.ui.settings.components.SettingsHairlineDivider
import com.aex.noctis.ui.settings.components.SettingsSectionHeader
import com.aex.noctis.ui.settings.components.SettingsSwitchRow
import com.aex.noctis.ui.settings.components.SignatureFrameSettingsRow
import com.aex.noctis.ui.settings.components.VideoQualitySelectorRow
import com.aex.noctis.ui.theme.NoctisBottomSheet
import com.aex.noctis.ui.theme.NoctisDimens
import kotlinx.coroutines.delay

/**
 * Flat Grouped Editorial Settings Sheet (Leica / Halide aesthetic):
 * - Pure flat surface with crisp uppercase group headers, generous inter-group spacing, and `0.5dp` hairlines.
 * - Group 1 (`KAMERA & VIDEO`): Precision 4-segment `Kualitas Video` bar + `Tombol Volume`.
 * - Group 2 (`TAMPILAN FOTO`): `Frame Signature` (2-segment Putih/Hitam) + `Cap Tanggal Foto`.
 * - Group 3 (`KOLEKSI & LANJUTAN`): `Preset Saya` + collapsible `Lanjutan & Lab` (`Mode Pro` + `.cube`).
 */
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
        onDismiss = onDismiss,
        showDoneAction = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = NoctisDimens.SpaceXs)
        ) {
            AnimatedVisibility(visible = state.feedback != null, enter = fadeIn(), exit = fadeOut()) {
                state.feedback?.let { fb ->
                    val text = when (fb) {
                        is SettingsFeedback.LutImported -> stringResource(R.string.feedback_lut_imported, fb.name)
                        SettingsFeedback.LutImportFailed -> stringResource(R.string.feedback_lut_failed)
                        SettingsFeedback.PresetActionFailed -> stringResource(R.string.feedback_preset_action_failed)
                    }
                    FeedbackBanner(text = text)
                }
            }

            // Group 1: Kamera & Video
            SettingsSectionHeader(title = stringResource(R.string.settings_section_camera))
            VideoQualitySelectorRow(
                selected = state.settings.videoQuality,
                onSelect = viewModel::setVideoQuality
            )
            SettingsHairlineDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.settings_volume_shutter_title),
                subtitle = stringResource(R.string.settings_volume_shutter_subtitle),
                checked = state.settings.volumeShutterEnabled,
                onCheckedChange = viewModel::setVolumeShutterEnabled
            )
            SettingsHairlineDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.settings_photo_shutter_sound_title),
                subtitle = stringResource(R.string.settings_photo_shutter_sound_subtitle),
                checked = state.settings.photoShutterSoundEnabled,
                onCheckedChange = viewModel::setPhotoShutterSoundEnabled
            )
            SettingsHairlineDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.settings_video_shutter_sound_title),
                subtitle = stringResource(R.string.settings_video_shutter_sound_subtitle),
                checked = state.settings.videoShutterSoundEnabled,
                onCheckedChange = viewModel::setVideoShutterSoundEnabled
            )

            Spacer(modifier = Modifier.height(26.dp))

            // Group 2: Tampilan Foto
            SettingsSectionHeader(title = stringResource(R.string.settings_section_photo_look))
            SignatureFrameSettingsRow(
                config = state.settings.signatureFrame,
                onToggleEnabled = viewModel::setSignatureFrameEnabled,
                onSelectStyle = viewModel::setSignatureFrameStyle
            )
            SettingsHairlineDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.settings_date_stamp_title),
                subtitle = stringResource(R.string.settings_date_stamp_subtitle),
                checked = state.settings.dateStampEnabled,
                onCheckedChange = viewModel::setDateStampEnabled
            )

            Spacer(modifier = Modifier.height(26.dp))

            // Group 3: Koleksi & Lanjutan
            SettingsSectionHeader(title = stringResource(R.string.settings_section_collection))
            CustomPresetManagerSection(
                customPresets = state.customPresets,
                onRenameClick = viewModel::startRenamePreset,
                onDeleteClick = viewModel::deletePreset
            )
            SettingsHairlineDivider()
            AdvancedLabSection(
                proModeEnabled = state.settings.proModeEnabled,
                onProModeChange = viewModel::setProModeEnabled,
                onImportLutClick = { cubePickerLauncher.launch(arrayOf("*/*")) }
            )

            Spacer(modifier = Modifier.height(22.dp))
            SettingsHairlineDivider()
            Spacer(modifier = Modifier.height(14.dp))
            DeviceTierStatusCard(deviceIdentity = state.deviceIdentity)
            Spacer(modifier = Modifier.height(NoctisDimens.SpaceMd))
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
