package com.aex.gekka.ui.editor

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import timber.log.Timber
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.aex.gekka.EditorActivity
import com.aex.gekka.R
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.ui.camera.components.FeedbackBanner
import com.aex.gekka.ui.editor.components.GalleryPhotoInfoSheet
import com.aex.gekka.ui.editor.components.GalleryPreviewBottomBar
import com.aex.gekka.ui.editor.components.GalleryPreviewCarousel
import com.aex.gekka.ui.editor.components.GalleryPreviewTopBar
import com.aex.gekka.ui.editor.components.VideoTrimSheet
import com.aex.gekka.ui.theme.GekkaColors
import com.aex.gekka.ui.theme.GekkaEditorialDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Gekka Gallery Preview Carousel hosted by `GalleryActivity` (Samsung One UI 7 × Leica FOTOS):
 * - Pure full-screen photo + video viewer with 120Hz parted filmstrip, pinch-to-zoom, and
 *   4-icon `Share · Edit · Info · Delete`.
 * - Tapping `Edit` launches the dedicated `EditorActivity` with a 1-shot in-RAM preview seed.
 */
@Composable
fun GalleryEditorScreen(
    viewModel: GalleryEditorViewModel,
    onOpenPhotoEditor: (uri: MediaUri, previewBitmap: Bitmap?, isFullPreview: Boolean) -> Intent,
    onNavigateBack: () -> Unit,
    chromeRevealAlpha: Float = 1f,
    isActivityExiting: Boolean = false,
    fromExternalShare: Boolean = false,
    onExternalVideoSaved: (MediaUri) -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }

    var isLaunchingEditor by remember { mutableStateOf(false) }

    val editorLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isLaunchingEditor = false
        if (result.resultCode == Activity.RESULT_OK) {
            val savedUri = result.data
                ?.getStringExtra(EditorActivity.EXTRA_EXPORTED_URI)
                ?.takeIf { it.isNotBlank() }
                ?.let(::MediaUri)
            viewModel.refreshGalleryFromDisk(focusUri = savedUri, showSavedFeedback = true)
        }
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
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        )
    }

    val activePhoto by remember(state.galleryPhotos, state.currentPhotoIndex) {
        derivedStateOf { state.galleryPhotos.getOrNull(state.currentPhotoIndex) }
    }
    val shareChooserTitle = stringResource(
        if (activePhoto?.isVideo == true) R.string.editor_share_video_chooser else R.string.editor_share_chooser
    )
    val shareActivePhoto = {
        val uri = state.sourceUri.value.toUri()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (activePhoto?.isVideo == true) "video/*" else "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, shareChooserTitle))
        } catch (e: Exception) {
            Timber.w(e, "Failed to launch share chooser from gallery")
            viewModel.emitFeedback(EditorFeedback.ShareFailed)
        }
    }

    var previewDismissProgress by remember { mutableFloatStateOf(0f) }
    val chromeDismissAlpha = (1f - previewDismissProgress * 2.5f).coerceIn(0f, 1f) * chromeRevealAlpha
    val backdropAlpha = (1f - previewDismissProgress * 1.15f).coerceIn(0f, 1f)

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

    // Guard against HorizontalPager's automatic key-shift moving currentPage by +1 when a newly
    // exported or Photo Picker photo is prepended at index 0.
    var syncedFocusEpoch by remember { mutableLongStateOf(state.galleryFocusEpoch) }
    val latestFocusEpoch by rememberUpdatedState(state.galleryFocusEpoch)

    LaunchedEffect(state.galleryFocusEpoch, state.currentPhotoIndex, state.galleryPhotos.size) {
        val targetEpoch = state.galleryFocusEpoch
        if (state.galleryPhotos.isNotEmpty() && state.currentPhotoIndex in state.galleryPhotos.indices) {
            if (pagerState.currentPage != state.currentPhotoIndex) {
                pagerState.scrollToPage(state.currentPhotoIndex)
            }
            if (syncedFocusEpoch != targetEpoch) {
                withFrameNanos {}
                if (pagerState.currentPage != state.currentPhotoIndex &&
                    state.currentPhotoIndex in state.galleryPhotos.indices
                ) {
                    pagerState.scrollToPage(state.currentPhotoIndex)
                }
            }
        }
        syncedFocusEpoch = targetEpoch
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { page ->
                if (syncedFocusEpoch != latestFocusEpoch) return@collect
                viewModel.onGalleryPageSelected(page)
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GekkaColors.BackgroundPure.copy(alpha = backdropAlpha))
    ) {
        GalleryPreviewCarousel(
            photos = state.galleryPhotos,
            pagerState = pagerState,
            previewBitmaps = state.previewBitmaps,
            failedPreviewUris = state.failedPreviewUris,
            thumbnailBitmaps = state.thumbnailBitmaps,
            isLoadingGallery = state.isLoadingGallery,
            showChrome = showChrome && !isActivityExiting,
            isActivityExiting = isActivityExiting,
            zoomResetTrigger = zoomResetTrigger,
            onZoomStateChanged = { isPreviewZoomed = it },
            onToggleChrome = { showChrome = !showChrome },
            onDismissProgressChange = { previewDismissProgress = it },
            onDismissGesture = onNavigateBack,
            activeSourceUri = state.sourceUri,
            isTrimmingVideo = state.isTrimmingVideo,
            isGrabbingVideoFrame = state.isGrabbingVideoFrame,
            onGrabVideoFrame = viewModel::grabVideoFrame,
            onPickOtherPhoto = openDevicePicker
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
                canEdit = activePhoto != null,
                canDelete = activePhoto != null,
                onRequestThumbnail = viewModel::ensureThumbnailLoaded,
                onSelectIndex = { idx ->
                    scope.launch { pagerState.scrollToPage(idx) }
                },
                onScrubToIndex = { idx ->
                    scope.launch { pagerState.scrollToPage(idx) }
                },
                onShare = shareActivePhoto,
                onEnterEditMode = {
                    val photo = activePhoto ?: return@GalleryPreviewBottomBar
                    if (photo.isVideo) {
                        viewModel.openVideoTrim()
                    } else if (!isLaunchingEditor) {
                        isLaunchingEditor = true
                        val fullBmp = state.previewBitmaps[photo.uri.value]
                        val fallbackThumb = state.thumbnailBitmaps[photo.uri.value]
                        val intent = onOpenPhotoEditor(
                            photo.uri,
                            fullBmp ?: fallbackThumb,
                            fullBmp != null
                        )
                        try {
                            editorLauncher.launch(intent)
                        } catch (e: Exception) {
                            Timber.w(e, "Failed to launch EditorActivity")
                            isLaunchingEditor = false
                        }
                    }
                },
                onShowInfo = viewModel::openInfoSheet,
                onRequestDelete = { showDeleteConfirm = true },
                isVideo = activePhoto?.isVideo == true
            )
        }

        GalleryPhotoInfoSheet(
            visible = state.isInfoSheetOpen,
            photo = activePhoto,
            previewBitmap = activePhoto?.let { state.previewBitmaps[it.uri.value] },
            fileSizeBytes = state.activePhotoSizeBytes,
            onDismiss = viewModel::closeInfoSheet
        )

        val trimTarget = activePhoto
        if (state.isTrimmingVideo && trimTarget != null && trimTarget.isVideo) {
            VideoTrimSheet(
                video = trimTarget,
                posterBitmap = state.previewBitmaps[trimTarget.uri.value]
                    ?: state.thumbnailBitmaps[trimTarget.uri.value],
                isSaving = state.isSavingTrim,
                loadTimelineStrip = viewModel::loadTrimTimelineStrip,
                onCancel = viewModel::closeVideoTrim,
                onSave = { startMs, endMs, totalDurMs, keepAudio ->
                    viewModel.trimActiveVideo(
                        startMs = startMs,
                        endMs = endMs,
                        totalDurationMs = totalDurMs,
                        keepAudio = keepAudio,
                        onSaved = { savedUri ->
                            if (fromExternalShare) {
                                onExternalVideoSaved(savedUri)
                            }
                        }
                    )
                }
            )
        }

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

    val deleteTarget = activePhoto
    if (showDeleteConfirm && deleteTarget != null) {
        val isExternalPhoto = deleteTarget.id < 0L
        val isVideo = deleteTarget.isVideo
        GekkaEditorialDialog(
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
                viewModel.deleteActiveGekkaPhoto(onGalleryBecameEmpty = onNavigateBack)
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
                color = GekkaColors.TextSecondary
            )
        }
    }
}

@Composable
private fun resolveEditorFeedback(feedback: EditorFeedback): String = when (feedback) {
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
