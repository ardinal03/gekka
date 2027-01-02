package com.aex.gekka.ui.settings

import android.content.ActivityNotFoundException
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aex.gekka.R
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.ui.camera.components.FeedbackBanner
import com.aex.gekka.ui.settings.components.AdvancedLabSection
import com.aex.gekka.ui.settings.components.CustomPresetManagerSection
import com.aex.gekka.ui.settings.components.DeviceTierStatusCard
import com.aex.gekka.ui.settings.components.RenamePresetDialog
import com.aex.gekka.ui.settings.components.SettingsHairlineDivider
import com.aex.gekka.ui.settings.components.SettingsSectionHeader
import com.aex.gekka.ui.settings.components.SettingsSwitchRow
import com.aex.gekka.ui.theme.GekkaBottomSheet
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaDimens
import com.aex.gekka.ui.theme.GekkaEditorialDialog
import kotlinx.coroutines.delay
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

private val CUBE_PICKER_MIME_TYPES = arrayOf("*/*")

/**
 * Ultra-Lean Editorial Settings Sheet (zero duplicate controls):
 * - Group 1 (`KAMERA & VIDEO`): Only 4 essential switches (`Suara Kamera`, `Selfie Seperti Layar`,
 *   `Simpan Foto Asli`, `Stabilisasi Video`). Video Quality, Frame & Date Stamp live 1-tap on Camera.
 * - Group 2 (`KOLEKSI & LANJUTAN`): Conditional `Preset Saya` (auto-hidden when empty) + collapsed
 *   `Lanjutan & Lab` (`Mode Pro` + `.cube` import).
 */
@Composable
fun SettingsSheet(
    visible: Boolean,
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var lastFeedback by remember { mutableStateOf<SettingsFeedback?>(null) }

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

    LaunchedEffect(state.feedback) {
        state.feedback?.let { lastFeedback = it }
    }

    LaunchedEffect(visible, state.feedback, state.feedbackId) {
        if (visible && state.feedback != null) {
            delay(2_200.milliseconds)
            viewModel.clearFeedback()
        }
    }

    GekkaBottomSheet(
        visible = visible,
        title = stringResource(R.string.settings_title),
        onDismiss = onDismiss,
        showDoneAction = true
    ) {
        // Pinned outside verticalScroll so LUT import & preset rename/delete banners are always visible
        AnimatedVisibility(
            visible = state.feedback != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            lastFeedback?.let { fb ->
                val text = when (fb) {
                    is SettingsFeedback.LutImported -> stringResource(R.string.feedback_lut_imported, fb.name)
                    SettingsFeedback.LutImportFailed -> stringResource(R.string.feedback_lut_failed)
                    is SettingsFeedback.PresetRenamed -> stringResource(R.string.feedback_preset_renamed, fb.name)
                    SettingsFeedback.PresetDeleted -> stringResource(R.string.feedback_preset_deleted)
                    SettingsFeedback.PresetActionFailed -> stringResource(R.string.feedback_preset_action_failed)
                }
                FeedbackBanner(text = text)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = GekkaDimens.SpaceXs)
        ) {
            // Group 1: Kamera & Video (hardware-honest essential switches — zero duplicates)
            SettingsSectionHeader(title = stringResource(R.string.settings_section_camera))
            SettingsSwitchRow(
                title = stringResource(R.string.settings_camera_sound_title),
                subtitle = stringResource(
                    if (state.isShutterSoundMandatory) {
                        R.string.settings_camera_sound_mandatory_subtitle
                    } else {
                        R.string.settings_camera_sound_subtitle
                    }
                ),
                checked = state.isShutterSoundMandatory || state.settings.cameraSoundEnabled,
                enabled = !state.isShutterSoundMandatory,
                onCheckedChange = viewModel::setCameraSoundEnabled
            )
            SettingsHairlineDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.settings_mirror_selfie_title),
                subtitle = stringResource(R.string.settings_mirror_selfie_subtitle),
                checked = state.settings.mirrorFrontCamera,
                onCheckedChange = viewModel::setMirrorFrontCamera
            )
            SettingsHairlineDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.settings_keep_original_title),
                subtitle = stringResource(R.string.settings_keep_original_subtitle),
                checked = state.settings.keepOriginalPhoto,
                onCheckedChange = viewModel::setKeepOriginalPhoto
            )
            if (state.supportsVideoStabilization) {
                SettingsHairlineDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_video_stabilization_title),
                    subtitle = stringResource(R.string.settings_video_stabilization_subtitle),
                    checked = state.settings.videoStabilizationEnabled,
                    onCheckedChange = viewModel::setVideoStabilizationEnabled
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Group 2: Koleksi & Lanjutan
            SettingsSectionHeader(title = stringResource(R.string.settings_section_collection))
            if (state.customPresets.isNotEmpty()) {
                CustomPresetManagerSection(
                    customPresets = state.customPresets,
                    onRenameClick = viewModel::startRenamePreset,
                    onDeleteClick = viewModel::requestDeletePreset
                )
                SettingsHairlineDivider()
            }
            AdvancedLabSection(
                proModeEnabled = state.settings.proModeEnabled,
                onProModeChange = viewModel::setProModeEnabled,
                saveOrganicDng = state.settings.saveOrganicDng,
                supportsRawSensor = state.supportsRawSensor,
                onSaveOrganicDngChange = viewModel::setSaveOrganicDng,
                onImportLutClick = {
                    try {
                        cubePickerLauncher.launch(CUBE_PICKER_MIME_TYPES)
                    } catch (e: ActivityNotFoundException) {
                        Timber.w(e, "Document picker unavailable for .cube import")
                        viewModel.onLutPickerUnavailable()
                    } catch (e: SecurityException) {
                        Timber.w(e, "Document picker blocked for .cube import")
                        viewModel.onLutPickerUnavailable()
                    }
                }
            )

            Spacer(modifier = Modifier.height(22.dp))
            SettingsHairlineDivider()
            Spacer(modifier = Modifier.height(14.dp))
            DeviceTierStatusCard(deviceIdentity = state.deviceIdentity)
            Spacer(modifier = Modifier.height(GekkaDimens.SpaceMd))
        }
    }

    if (visible) {
        state.renamingPreset?.let { preset ->
            key(preset.id) {
                RenamePresetDialog(
                    initialName = preset.name,
                    onConfirm = viewModel::confirmRenamePreset,
                    onDismiss = viewModel::dismissRenameDialog
                )
            }
        }
        state.pendingDeletePreset?.let { target ->
            key(target.id) {
                val hasUserLut = isUserImportedLutPath(target.lutAssetPath)
                GekkaEditorialDialog(
                    title = stringResource(R.string.settings_delete_confirm_title),
                    confirmLabel = stringResource(R.string.action_delete),
                    destructive = true,
                    onConfirm = viewModel::confirmDeletePreset,
                    onDismiss = viewModel::dismissDeleteDialog
                ) {
                    Text(
                        text = stringResource(
                            if (hasUserLut) {
                                R.string.settings_delete_confirm_body_lut
                            } else {
                                R.string.settings_delete_confirm_body
                            },
                            target.name
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = GekkaColors.TextSecondary
                    )
                }
            }
        }
    }
}

internal fun isUserImportedLutPath(lutAssetPath: String?): Boolean =
    !lutAssetPath.isNullOrBlank() && !Storage.isBundledLutPath(lutAssetPath)
