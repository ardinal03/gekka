package com.aex.noctis.ui.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.aex.noctis.R
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.ui.camera.components.FeedbackBanner
import com.aex.noctis.ui.camera.components.SaveCustomPresetDialog
import com.aex.noctis.ui.camera.components.SimpleTweakSheet
import com.aex.noctis.ui.camera.components.suggestCustomPresetName
import com.aex.noctis.ui.editor.components.EditorControlDock
import com.aex.noctis.ui.editor.components.EditorPhotoCanvas
import com.aex.noctis.ui.editor.components.EditorTopBar
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import kotlinx.coroutines.delay

/**
 * Dark Pro-Minimalist Gallery Re-Preset Editor supporting any Samsung Gallery photo
 * (including Stock Camera 200MP / 100x shots picked via Android System Photo Picker).
 */
@Composable
fun GalleryEditorScreen(
    viewModel: GalleryEditorViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    // Prevent predictive back / hardware back from cancelling an active full-res MediaStore export
    BackHandler(enabled = state.isExporting) { /* Wait for export to finish */ }

    val cubePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importCubeLutFromUri(it.toString()) }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.loadNewSourcePhoto(MediaUri(it.toString())) }
    }

    LaunchedEffect(state.feedback, state.feedbackId) {
        if (state.feedback != null) {
            delay(2_200L)
            viewModel.clearFeedback()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoctisColors.BackgroundPure)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            EditorTopBar(
                isExporting = state.isExporting,
                canExport = state.originalBitmap != null,
                hasAppliedEdit = state.hasAppliedEdit,
                onCancel = onNavigateBack,
                onPickOtherPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onExport = viewModel::exportToGallery
            )

            AnimatedVisibility(visible = state.feedback != null, enter = fadeIn(), exit = fadeOut()) {
                state.feedback?.let { fb ->
                    FeedbackBanner(text = resolveEditorFeedback(fb))
                }
            }

            EditorPhotoCanvas(
                originalBitmap = state.originalBitmap,
                gradedBitmap = state.gradedBitmap,
                isLoading = state.isLoadingPhoto,
                loadFailed = state.loadFailed,
                isComparingOriginal = state.isComparingOriginal,
                onCompareChange = viewModel::setComparingOriginal,
                modifier = Modifier.weight(1f)
            )

            EditorControlDock(
                presets = state.presets,
                activePresetId = state.activePreset.id,
                activeTab = state.activePresetTab,
                tagline = NoctisStringMapper.presetTagline(state.activePreset),
                intensity = state.tweak.intensity,
                opticalFx = state.opticalFx,
                signatureFrame = state.signatureFrame,
                onSelectTab = viewModel::selectPresetTab,
                onSelectPreset = viewModel::selectPreset,
                onIntensityChange = { v -> viewModel.updateTweak { it.copy(intensity = v) } },
                onCycleGrain = viewModel::cycleGrainLevel,
                onToggleGlow = viewModel::toggleGlow,
                onToggleDateStamp = viewModel::toggleDateStamp,
                onOpenTweakSheet = viewModel::openTweakSheet,
                onCycleSignatureFrame = viewModel::cycleSignatureFrame,
                onImportCubeLutClick = { cubePickerLauncher.launch(arrayOf("*/*")) }
            )
        }

        SimpleTweakSheet(
            visible = state.isTweakSheetOpen,
            presetName = state.activePreset.name,
            tweak = state.tweak,
            onUpdateTweak = viewModel::updateTweak,
            onReset = viewModel::resetTweak,
            onSaveNewPresetClick = viewModel::openSavePresetDialog,
            onDismiss = viewModel::closeTweakSheet
        )
    }

    if (state.isSavePresetDialogOpen) {
        SaveCustomPresetDialog(
            suggestedName = suggestCustomPresetName(state.activePreset.name, state.tweak),
            onConfirm = viewModel::confirmSaveCustomPreset,
            onDismiss = viewModel::closeSavePresetDialog
        )
    }
}

@Composable
private fun resolveEditorFeedback(feedback: EditorFeedback): String = when (feedback) {
    EditorFeedback.ExportSaved -> stringResource(R.string.editor_export_saved)
    EditorFeedback.ExportFailed -> stringResource(R.string.editor_export_failed)
    is EditorFeedback.PresetSaved -> stringResource(R.string.feedback_preset_saved, feedback.name)
    is EditorFeedback.LutImported -> stringResource(R.string.feedback_lut_imported, feedback.name)
    EditorFeedback.LutImportFailed -> stringResource(R.string.feedback_lut_failed)
}
