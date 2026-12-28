package com.aex.noctis.ui.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.aex.noctis.ui.editor.components.GalleryPreviewBottomBar
import com.aex.noctis.ui.editor.components.GalleryPreviewCarousel
import com.aex.noctis.ui.editor.components.GalleryPreviewTopBar
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Noctis Gallery Viewer & Re-Preset Studio:
 * - Lands cleanly in full-screen Preview Carousel (`isEditing = false`) browsing all `DCIM/Noctis`
 *   captures with synced thumbnail filmstrip, pinch-to-zoom, and tap-to-hide chrome.
 * - Tapping `Edit` smoothly transitions into the Re-Preset Studio for the active photo.
 */
@Composable
fun GalleryEditorScreen(
    viewModel: GalleryEditorViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    // Block back during active export; return from Edit Mode back to Preview Carousel on Back
    BackHandler(enabled = state.isExporting || state.isEditing) {
        if (!state.isExporting && state.isEditing) {
            viewModel.exitEditMode()
        }
    }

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

    val openDevicePicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoctisColors.BackgroundPure)
    ) {
        AnimatedContent(
            targetState = state.isEditing,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "gallery_mode_transition"
        ) { editing ->
            if (!editing) {
                var showChrome by remember { mutableStateOf(true) }
                val pagerState = rememberPagerState(
                    initialPage = state.currentPhotoIndex.coerceIn(0, (state.galleryPhotos.size - 1).coerceAtLeast(0)),
                    pageCount = { state.galleryPhotos.size }
                )

                LaunchedEffect(state.currentPhotoIndex, state.galleryPhotos.size) {
                    if (state.galleryPhotos.isNotEmpty() &&
                        state.currentPhotoIndex in state.galleryPhotos.indices &&
                        pagerState.currentPage != state.currentPhotoIndex
                    ) {
                        pagerState.scrollToPage(state.currentPhotoIndex)
                    }
                }

                LaunchedEffect(pagerState.currentPage, state.galleryPhotos.size) {
                    if (state.galleryPhotos.isNotEmpty() && pagerState.currentPage in state.galleryPhotos.indices) {
                        viewModel.onGalleryPageSelected(pagerState.currentPage)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    GalleryPreviewCarousel(
                        photos = state.galleryPhotos,
                        pagerState = pagerState,
                        previewBitmaps = state.previewBitmaps,
                        thumbnailBitmaps = state.thumbnailBitmaps,
                        isLoadingGallery = state.isLoadingGallery,
                        onToggleChrome = { showChrome = !showChrome }
                    )

                    AnimatedVisibility(
                        visible = showChrome,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(160)),
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) {
                        GalleryPreviewTopBar(
                            activePhoto = state.galleryPhotos.getOrNull(state.currentPhotoIndex),
                            currentIndex = state.currentPhotoIndex,
                            totalCount = state.galleryPhotos.size,
                            onBack = onNavigateBack,
                            onPickOtherPhoto = openDevicePicker
                        )
                    }

                    AnimatedVisibility(
                        visible = showChrome && state.galleryPhotos.isNotEmpty(),
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(160)),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        GalleryPreviewBottomBar(
                            photos = state.galleryPhotos,
                            currentIndex = state.currentPhotoIndex,
                            thumbnailBitmaps = state.thumbnailBitmaps,
                            canEdit = state.galleryPhotos.isNotEmpty(),
                            onRequestThumbnail = viewModel::ensureThumbnailLoaded,
                            onSelectIndex = { idx ->
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            },
                            onEnterEditMode = viewModel::enterEditMode
                        )
                    }
                }
            } else {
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
                        onCancel = viewModel::exitEditMode,
                        onPickOtherPhoto = openDevicePicker,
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
            }
        }

        SimpleTweakSheet(
            visible = state.isEditing && state.isTweakSheetOpen,
            presetName = state.activePreset.name,
            tweak = state.tweak,
            onUpdateTweak = viewModel::updateTweak,
            onReset = viewModel::resetTweak,
            onSaveNewPresetClick = viewModel::openSavePresetDialog,
            onDismiss = viewModel::closeTweakSheet
        )
    }

    if (state.isEditing && state.isSavePresetDialogOpen) {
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
