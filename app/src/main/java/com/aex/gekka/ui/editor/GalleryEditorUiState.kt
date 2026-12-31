package com.aex.gekka.ui.editor

import android.graphics.Bitmap
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.BuiltInPresets

sealed interface EditorFeedback {
    data object ExportSaved : EditorFeedback
    data object ExportFailed : EditorFeedback
    data object LowStorage : EditorFeedback
    data object PhotoDeleted : EditorFeedback
    data object VideoDeleted : EditorFeedback
    data object RemovedFromPreview : EditorFeedback
    data object DeleteFailed : EditorFeedback
    data object VideoDeleteFailed : EditorFeedback
    data object VideoFrameSaved : EditorFeedback
    data object VideoFrameFailed : EditorFeedback
    data object VideoTrimSaved : EditorFeedback
    data object VideoTrimFailed : EditorFeedback
    data class PresetSaved(val name: String) : EditorFeedback
    data object PresetSaveFailed : EditorFeedback
    data object ShareFailed : EditorFeedback
    data class LutImported(val name: String) : EditorFeedback
    data object LutImportFailed : EditorFeedback
}

data class GalleryEditorUiState(
    val sourceUri: MediaUri,
    val deviceIdentity: DeviceIdentity,
    val isEditing: Boolean = false,
    val galleryPhotos: List<GalleryPhotoItem> = emptyList(),
    val currentPhotoIndex: Int = 0,
    val galleryFocusEpoch: Long = 0L,
    val isLoadingGallery: Boolean = true,
    val previewBitmaps: Map<String, Bitmap> = emptyMap(),
    val failedPreviewUris: Set<String> = emptySet(),
    val thumbnailBitmaps: Map<String, Bitmap> = emptyMap(),
    val presetThumbnails: Map<String, Bitmap> = emptyMap(),
    val isInfoSheetOpen: Boolean = false,
    val activePhotoSizeBytes: Long? = null,
    val presets: List<CameraPreset> = BuiltInPresets.ALL,
    val activePreset: CameraPreset = CameraPreset.ORIGINAL,
    val activePresetTab: PresetTab = PresetTab.DAILY_PICKS,
    val tweak: SimpleTweak = SimpleTweak.DEFAULT,
    val opticalFx: OpticalFxState = OpticalFxState.OFF,
    val signatureFrame: SignatureFrameConfig = SignatureFrameConfig(enabled = false),
    val cropTransform: PhotoCropTransform = PhotoCropTransform.IDENTITY,
    val originalBitmap: Bitmap? = null,
    val gradedBitmap: Bitmap? = null,
    val isLoadingPhoto: Boolean = true,
    val loadFailed: Boolean = false,
    val hasAppliedEdit: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isComparingOriginal: Boolean = false,
    val isExporting: Boolean = false,
    val isGrabbingVideoFrame: Boolean = false,
    val isTrimmingVideo: Boolean = false,
    val isSavingTrim: Boolean = false,
    val lastExportedUri: MediaUri? = null,
    val isTweakSheetOpen: Boolean = false,
    val isSavePresetDialogOpen: Boolean = false,
    val feedback: EditorFeedback? = null,
    val feedbackId: Long = 0L
)
