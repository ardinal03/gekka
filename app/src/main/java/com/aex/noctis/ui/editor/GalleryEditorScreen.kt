package com.aex.noctis.ui.editor

import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.aex.noctis.R
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.ui.camera.components.FeedbackBanner
import com.aex.noctis.ui.camera.components.SaveCustomPresetDialog
import com.aex.noctis.ui.camera.components.SimpleTweakSheet
import com.aex.noctis.ui.camera.components.suggestCustomPresetName
import com.aex.noctis.ui.editor.components.EditorControlDock
import com.aex.noctis.ui.editor.components.EditorPhotoCanvas
import com.aex.noctis.ui.editor.components.EditorTopBar
import com.aex.noctis.ui.editor.components.GalleryPhotoInfoSheet
import com.aex.noctis.ui.editor.components.GalleryPreviewBottomBar
import com.aex.noctis.ui.editor.components.GalleryPreviewCarousel
import com.aex.noctis.ui.editor.components.GalleryPreviewTopBar
import com.aex.noctis.ui.resources.NoctisStringMapper
import com.aex.noctis.ui.theme.NoctisColors
import com.aex.noctis.ui.theme.NoctisEditorialDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Noctis Gallery Viewer & Re-Preset Studio (Samsung One UI 7 × Leica FOTOS):
 * - Lands cleanly in full-screen Preview Carousel (`isEditing = false`) browsing all `DCIM/Noctis`
 *   captures with parted center filmstrip, pinch-to-zoom, and 4-icon `Share · Edit · Info · Delete`.
 * - Tapping `Edit` smoothly transitions into the Re-Preset Studio for the active photo.
 */
@Composable
fun GalleryEditorScreen(
    viewModel: GalleryEditorViewModel,
    onNavigateBack: () -> Unit,
    chromeRevealAlpha: Float = 1f,
    isActivityExiting: Boolean = false
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    var showDeleteConfirm by remember { mutableStateOf(false) }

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

    val activePhoto = state.galleryPhotos.getOrNull(state.currentPhotoIndex)
    val shareChooserTitle = stringResource(R.string.editor_share_chooser)
    val shareActivePhoto = {
        val uri = state.sourceUri.value.toUri()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (activePhoto?.isVideo == true) "video/*" else "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, shareChooserTitle))
        } catch (_: Exception) {
            // No share target available on device
        }
    }

    var previewDismissProgress by remember { mutableFloatStateOf(0f) }
    val chromeDismissAlpha = (1f - previewDismissProgress * 2.5f).coerceIn(0f, 1f) * chromeRevealAlpha
    val backdropAlpha = if (state.isEditing) {
        1f
    } else {
        (1f - previewDismissProgress * 1.15f).coerceIn(0f, 1f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NoctisColors.BackgroundPure.copy(alpha = backdropAlpha))
    ) {
        AnimatedContent(
            targetState = state.isEditing,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "gallery_mode_transition"
        ) { editing ->
            if (!editing) {
                var showChrome by remember { mutableStateOf(true) }
                var isPreviewZoomed by remember { mutableStateOf(false) }
                var zoomResetTrigger by remember { mutableIntStateOf(0) }
                BackHandler(enabled = !showChrome) {
                    showChrome = true
                }
                BackHandler(enabled = isPreviewZoomed) {
                    zoomResetTrigger++
                }
                val pagerState = rememberPagerState(
                    initialPage = state.currentPhotoIndex.coerceIn(0, (state.galleryPhotos.size - 1).coerceAtLeast(0)),
                    pageCount = { state.galleryPhotos.size }
                )

                LaunchedEffect(state.currentPhotoIndex, state.galleryPhotos.size) {
                    if (!pagerState.isScrollInProgress &&
                        state.galleryPhotos.isNotEmpty() &&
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
                        showChrome = showChrome && !isActivityExiting,
                        isActivityExiting = isActivityExiting,
                        zoomResetTrigger = zoomResetTrigger,
                        onZoomStateChanged = { isPreviewZoomed = it },
                        onToggleChrome = { showChrome = !showChrome },
                        onDismissProgressChange = { previewDismissProgress = it },
                        onDismissGesture = onNavigateBack
                    )

                    AnimatedVisibility(
                        visible = showChrome,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(160)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .graphicsLayer { alpha = chromeDismissAlpha }
                    ) {
                        GalleryPreviewTopBar(
                            activePhoto = activePhoto,
                            currentIndex = state.currentPhotoIndex,
                            totalCount = state.galleryPhotos.size,
                            onBack = {
                                if (isPreviewZoomed) {
                                    zoomResetTrigger++
                                } else {
                                    onNavigateBack()
                                }
                            },
                            onPickOtherPhoto = openDevicePicker
                        )
                    }

                    AnimatedVisibility(
                        visible = showChrome && state.galleryPhotos.isNotEmpty(),
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(160)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .graphicsLayer { alpha = chromeDismissAlpha }
                    ) {
                        GalleryPreviewBottomBar(
                            photos = state.galleryPhotos,
                            currentIndex = state.currentPhotoIndex,
                            thumbnailBitmaps = state.thumbnailBitmaps,
                            hasActiveItem = activePhoto != null,
                            canEdit = activePhoto != null && !activePhoto.isVideo,
                            canDelete = activePhoto != null,
                            onRequestThumbnail = viewModel::ensureThumbnailLoaded,
                            onSelectIndex = { idx ->
                                scope.launch { pagerState.scrollToPage(idx) }
                            },
                            onScrubToIndex = { idx ->
                                scope.launch { pagerState.scrollToPage(idx) }
                            },
                            onShare = shareActivePhoto,
                            onEnterEditMode = viewModel::enterEditMode,
                            onShowInfo = viewModel::openInfoSheet,
                            onRequestDelete = { showDeleteConfirm = true }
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

        GalleryPhotoInfoSheet(
            visible = !state.isEditing && state.isInfoSheetOpen,
            photo = activePhoto,
            previewBitmap = activePhoto?.let { state.previewBitmaps[it.uri.value] },
            fileSizeBytes = state.activePhotoSizeBytes,
            onDismiss = viewModel::closeInfoSheet
        )

        SimpleTweakSheet(
            visible = state.isEditing && state.isTweakSheetOpen,
            presetName = state.activePreset.name,
            tweak = state.tweak,
            onUpdateTweak = viewModel::updateTweak,
            onReset = viewModel::resetTweak,
            onSaveNewPresetClick = viewModel::openSavePresetDialog,
            onDismiss = viewModel::closeTweakSheet
        )

        AnimatedVisibility(
            visible = state.feedback != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 60.dp)
        ) {
            state.feedback?.let { fb ->
                FeedbackBanner(text = resolveEditorFeedback(fb))
            }
        }
    }

    if (showDeleteConfirm && !state.isEditing && activePhoto != null) {
        val isExternalPhoto = activePhoto.id < 0L
        val isVideo = activePhoto.isVideo
        NoctisEditorialDialog(
            title = stringResource(
                when {
                    isExternalPhoto -> R.string.editor_remove_preview_title
                    isVideo -> R.string.editor_delete_video_confirm_title
                    else -> R.string.editor_delete_confirm_title
                }
            ),
            confirmLabel = stringResource(
                if (isExternalPhoto) R.string.action_remove_preview else R.string.action_delete
            ),
            destructive = !isExternalPhoto,
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteActiveNoctisPhoto(onGalleryBecameEmpty = onNavigateBack)
            },
            onDismiss = { showDeleteConfirm = false }
        ) {
            Text(
                text = stringResource(
                    when {
                        isExternalPhoto -> R.string.editor_remove_preview_body
                        isVideo -> R.string.editor_delete_video_confirm_body
                        else -> R.string.editor_delete_confirm_body
                    }
                ),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = NoctisColors.TextSecondary
            )
        }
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
    EditorFeedback.PhotoDeleted -> stringResource(R.string.editor_photo_deleted)
    EditorFeedback.RemovedFromPreview -> stringResource(R.string.editor_photo_removed_preview)
    EditorFeedback.DeleteFailed -> stringResource(R.string.editor_photo_delete_failed)
    is EditorFeedback.PresetSaved -> stringResource(R.string.feedback_preset_saved, feedback.name)
    is EditorFeedback.LutImported -> stringResource(R.string.feedback_lut_imported, feedback.name)
    EditorFeedback.LutImportFailed -> stringResource(R.string.feedback_lut_failed)
}
