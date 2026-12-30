package com.aex.gekka.ui.batch

import android.graphics.Bitmap
import com.aex.gekka.domain.model.BatchExportProgress
import com.aex.gekka.domain.model.BatchExportResult
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.model.MediaUri

enum class BatchToolTab {
    PRESET,
    EFFECTS
}

enum class BatchFeedback {
    LOW_STORAGE,
    MAX_LIMIT_REACHED,
    TRUNCATED_SHARE,
    EXPORT_FAILED
}

data class BatchEditUiState(
    val photoUris: List<MediaUri> = emptyList(),
    val selectedIndex: Int = 0,
    val thumbnails: Map<MediaUri, Bitmap> = emptyMap(),
    val activePreviewBitmap: Bitmap? = null,
    val isRenderingPreview: Boolean = false,
    val presets: List<CameraPreset> = BuiltInPresets.ALL,
    val selectedTab: PresetTab = PresetTab.DAILY_PICKS,
    val activePreset: CameraPreset = BuiltInPresets.DEFAULT,
    val intensity: Float = 1.0f,
    val opticalFx: OpticalFxState = BuiltInPresets.DEFAULT.defaultOpticalFx,
    val signatureFrame: SignatureFrameConfig = SignatureFrameConfig(),
    val presetThumbnails: Map<String, Bitmap> = emptyMap(),
    val activeToolTab: BatchToolTab = BatchToolTab.PRESET,
    val recentGalleryPhotos: List<GalleryPhotoItem> = emptyList(),
    val recentThumbnails: Map<MediaUri, Bitmap> = emptyMap(),
    val isAddPickerOpen: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgress: BatchExportProgress? = null,
    val exportResult: BatchExportResult? = null,
    val feedback: BatchFeedback? = null,
    val truncatedShareCount: Int = 0
) {
    val activeUri: MediaUri?
        get() = photoUris.getOrNull(selectedIndex)

    val canExport: Boolean
        get() = photoUris.isNotEmpty() && !isExporting

    val hasEffectsOverride: Boolean
        get() = opticalFx != activePreset.defaultOpticalFx || signatureFrame.enabled

    val availableTabs: List<PresetTab>
        get() = PresetTab.visibleTabs(presets)

    val visiblePresets: List<CameraPreset>
        get() = listOf(CameraPreset.ORIGINAL) + selectedTab.filterPresets(presets)
}
