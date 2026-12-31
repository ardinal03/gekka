package com.aex.gekka.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aex.gekka.R
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.camera.components.FeedbackBanner
import com.aex.gekka.ui.camera.components.SaveCustomPresetDialog
import com.aex.gekka.ui.camera.components.suggestLocalizedPresetName
import com.aex.gekka.ui.editor.components.EditorAdjustPane
import com.aex.gekka.ui.editor.components.EditorBottomTabBar
import com.aex.gekka.ui.editor.components.EditorCropPane
import com.aex.gekka.ui.editor.components.EditorEffectsPane
import com.aex.gekka.ui.editor.components.EditorPhotoCanvas
import com.aex.gekka.ui.editor.components.EditorPresetPane
import com.aex.gekka.ui.editor.components.EditorToolTab
import com.aex.gekka.ui.editor.components.EditorTopBar
import com.aex.gekka.ui.resources.GekkaStringMapper
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaEditorialDialog
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * Dedicated Gekka Photo Re-Preset Studio screen hosted by `EditorActivity`:
 * - Edge-to-edge full-size photo canvas with interactive `ASLI | EDIT` touch split-wipe.
 * - Floating Dark Leica TopBar (`Undo · Redo` left | `Kembalikan · Simpan · ⋮` right).
 * - Collapsed-by-default bottom 3-tab bar (`Preset · Atur · Efek`) so the photo opens unobstructed.
 */
@Composable
fun PhotoEditorScreen(
    viewModel: GalleryEditorViewModel,
    onPhotoExported: (MediaUri) -> Unit,
    onCloseEditor: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var activeToolTab by rememberSaveable { mutableStateOf<EditorToolTab?>(EditorToolTab.PRESET) }
    var isCanvasZoomed by remember { mutableStateOf(false) }
    var isStraightening by remember { mutableStateOf(false) }
    var zoomResetTrigger by remember { mutableIntStateOf(0) }
    var showDiscardConfirm by rememberSaveable { mutableStateOf(false) }

    val canEditPhoto = !state.loadFailed && state.originalBitmap != null

    LaunchedEffect(state.cropTransform) {
        if (isCanvasZoomed) {
            zoomResetTrigger++
        }
    }

    val requestExitEditor = {
        if (!state.isExporting) {
            if (state.hasAppliedEdit && canEditPhoto) {
                showDiscardConfirm = true
            } else {
                onCloseEditor()
            }
        }
    }

    // Back priority: Exporting -> block > Zoomed -> Reset 1× > Open drawer -> Close > Unsaved -> Confirm > Exit
    BackHandler(enabled = state.isExporting || isCanvasZoomed || (canEditPhoto && activeToolTab != null) || (state.hasAppliedEdit && canEditPhoto)) {
        when {
            state.isExporting -> Unit
            isCanvasZoomed -> zoomResetTrigger++
            canEditPhoto && activeToolTab != null -> activeToolTab = null
            state.hasAppliedEdit && canEditPhoto -> showDiscardConfirm = true
        }
    }

    LaunchedEffect(state.lastExportedUri) {
        state.lastExportedUri?.let { savedUri ->
            onPhotoExported(savedUri)
        }
    }

    LaunchedEffect(state.feedback, state.feedbackId) {
        if (state.feedback != null) {
            delay(2_200L)
            viewModel.clearFeedback()
        }
    }

    val hasAdjustOverride = abs(state.tweak.brightness) > 0.005f ||
        abs(state.tweak.warmth) > 0.005f ||
        abs(state.tweak.clarity) > 0.005f
    val hasEffectsOverride = state.opticalFx.grain != GrainLevel.OFF ||
        state.opticalFx.glowEnabled ||
        state.opticalFx.dateStampEnabled ||
        state.signatureFrame.enabled

    val editorBottomVeil = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.18f to GekkaColors.BackgroundPure.copy(alpha = 0.72f),
                1.0f to GekkaColors.BackgroundPure.copy(alpha = 0.96f)
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GekkaColors.BackgroundPure)
    ) {
        // Unobstructed photo viewport strictly ABOVE the bottom dock (Date Stamp & Signature Frame always visible)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            EditorPhotoCanvas(
                originalBitmap = state.originalBitmap,
                gradedBitmap = state.gradedBitmap,
                signatureFrame = state.signatureFrame,
                allowSplitCompare = state.hasAppliedEdit && state.cropTransform.isIdentity,
                showAlignmentGrid = isStraightening,
                isLoading = state.isLoadingPhoto,
                loadFailed = state.loadFailed,
                isComparingOriginal = state.isComparingOriginal,
                zoomResetTrigger = zoomResetTrigger,
                onZoomStateChanged = { isCanvasZoomed = it },
                onCompareChange = viewModel::setComparingOriginal,
                modifier = Modifier.fillMaxSize()
            )

            if (state.loadFailed) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(top = 84.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = onCloseEditor,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cd_dismiss),
                            color = GekkaColors.AccentAmber
                        )
                    }
                }
            }

            val canSaveCustomPreset = canEditPhoto && (
                !state.activePreset.isOriginal ||
                    hasAdjustOverride ||
                    state.opticalFx.grain != GrainLevel.OFF ||
                    state.opticalFx.glowEnabled
                )

            EditorTopBar(
                canUndo = state.canUndo && canEditPhoto,
                canRedo = state.canRedo && canEditPhoto,
                hasAppliedEdit = state.hasAppliedEdit && canEditPhoto,
                canSaveCustomPreset = canSaveCustomPreset,
                canExport = canEditPhoto,
                isExporting = state.isExporting,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onRevert = viewModel::revertAllEdits,
                onSave = viewModel::exportToGallery,
                onSaveCustomPreset = viewModel::openSavePresetDialog,
                onExitEditor = requestExitEditor,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = state.feedback != null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 60.dp)
            ) {
                state.feedback?.let { fb ->
                    FeedbackBanner(text = resolvePhotoEditorFeedback(fb))
                }
            }
        }

        if (canEditPhoto) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(editorBottomVeil)
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(top = 8.dp)
            ) {
                AnimatedContent(
                    targetState = activeToolTab,
                    transitionSpec = { fadeIn(tween(150)).togetherWith(fadeOut(tween(100))) },
                    label = "photo_editor_tool_pane"
                ) { tab ->
                    when (tab) {
                        EditorToolTab.PRESET -> EditorPresetPane(
                            presets = state.presets,
                            activePresetId = state.activePreset.id,
                            activeTab = state.activePresetTab,
                            intensity = state.tweak.intensity,
                            onSelectTab = viewModel::selectPresetTab,
                            onSelectPreset = viewModel::selectPreset,
                            onIntensityChange = { v -> viewModel.updateTweak { it.copy(intensity = v) } },
                            previewThumbnails = state.presetThumbnails
                        )

                        EditorToolTab.ADJUST -> EditorAdjustPane(
                            tweak = state.tweak,
                            onUpdateTweak = viewModel::updateTweak
                        )

                        EditorToolTab.EFFECTS -> EditorEffectsPane(
                            opticalFx = state.opticalFx,
                            signatureFrame = state.signatureFrame,
                            onCycleGrain = viewModel::cycleGrainLevel,
                            onToggleGlow = viewModel::toggleGlow,
                            onToggleDateStamp = viewModel::toggleDateStamp,
                            onSelectSignatureFrame = viewModel::setSignatureFrame
                        )

                        EditorToolTab.CROP -> EditorCropPane(
                            cropTransform = state.cropTransform,
                            onSelectAspect = viewModel::setCropAspect,
                            onRotateClockwise = viewModel::rotatePhotoClockwise,
                            onFlipHorizontal = viewModel::flipPhotoHorizontally,
                            onStraightenChange = viewModel::setStraightenDegrees,
                            onStraightenDraggingChanged = { isStraightening = it },
                            onResetCrop = viewModel::resetCropTransform
                        )

                        null -> Unit
                    }
                }

                EditorBottomTabBar(
                    activeToolTab = activeToolTab,
                    hasPresetOverride = !state.activePreset.isOriginal,
                    hasAdjustOverride = hasAdjustOverride,
                    hasEffectsOverride = hasEffectsOverride,
                    hasCropOverride = !state.cropTransform.isIdentity,
                    onSelectToolTab = { tapped ->
                        activeToolTab = if (activeToolTab == tapped) null else tapped
                    }
                )
            }
        }
    }

    if (showDiscardConfirm) {
        GekkaEditorialDialog(
            title = stringResource(R.string.editor_discard_title),
            confirmLabel = stringResource(R.string.action_discard),
            destructive = true,
            onConfirm = {
                showDiscardConfirm = false
                onCloseEditor()
            },
            onDismiss = { showDiscardConfirm = false }
        ) {
            Text(
                text = stringResource(R.string.editor_discard_body),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = GekkaColors.TextSecondary
            )
        }
    }

    if (state.isSavePresetDialogOpen) {
        val basePresetLabel = if (state.activePreset.isOriginal) {
            stringResource(R.string.preset_original_name)
        } else {
            state.activePreset.name
        }
        SaveCustomPresetDialog(
            suggestedName = suggestLocalizedPresetName(basePresetLabel, state.tweak),
            onConfirm = viewModel::confirmSaveCustomPreset,
            onDismiss = viewModel::closeSavePresetDialog
        )
    }
}

@Composable
private fun resolvePhotoEditorFeedback(feedback: EditorFeedback): String = when (feedback) {
    EditorFeedback.ExportSaved -> stringResource(R.string.editor_export_saved)
    EditorFeedback.ExportFailed -> stringResource(R.string.editor_export_failed)
    EditorFeedback.LowStorage -> stringResource(R.string.feedback_low_storage)
    EditorFeedback.PhotoDeleted -> stringResource(R.string.editor_photo_deleted)
    EditorFeedback.VideoDeleted -> stringResource(R.string.editor_video_deleted)
    EditorFeedback.RemovedFromPreview -> stringResource(R.string.editor_photo_removed_preview)
    EditorFeedback.DeleteFailed -> stringResource(R.string.editor_photo_delete_failed)
    EditorFeedback.VideoDeleteFailed -> stringResource(R.string.editor_video_delete_failed)
    EditorFeedback.VideoFrameSaved -> stringResource(R.string.editor_video_frame_saved)
    EditorFeedback.VideoFrameFailed -> stringResource(R.string.editor_video_frame_failed)
    EditorFeedback.VideoTrimSaved -> stringResource(R.string.editor_video_trim_saved)
    EditorFeedback.VideoTrimFailed -> stringResource(R.string.editor_video_trim_failed)
    is EditorFeedback.PresetSaved -> stringResource(R.string.feedback_preset_saved, feedback.name)
    EditorFeedback.PresetSaveFailed -> stringResource(R.string.feedback_preset_action_failed)
    EditorFeedback.ShareFailed -> stringResource(R.string.editor_share_failed)
    is EditorFeedback.LutImported -> stringResource(R.string.feedback_lut_imported, feedback.name)
    EditorFeedback.LutImportFailed -> stringResource(R.string.feedback_lut_failed)
}
