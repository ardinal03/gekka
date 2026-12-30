package com.aex.gekka.ui.collage

import android.graphics.Bitmap
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CollageSpec
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri

enum class CollageToolTab {
    LAYOUT,
    PAPER,
    LOOK
}

enum class CollageFeedback {
    INSUFFICIENT_STORAGE,
    EXPORT_FAILED
}

data class CollageUiState(
    val spec: CollageSpec = CollageSpec(),
    val displayBitmaps: List<Bitmap?> = listOf(null, null),
    val recentPhotos: List<GalleryPhotoItem> = emptyList(),
    val recentThumbnails: Map<String, Bitmap> = emptyMap(),
    val presets: List<CameraPreset> = emptyList(),
    val selectedTab: CollageToolTab = CollageToolTab.LAYOUT,
    val activePickerSlotIndex: Int? = null,
    val isGradingPreview: Boolean = false,
    val isExporting: Boolean = false,
    val exportedUri: MediaUri? = null,
    val feedback: CollageFeedback? = null,
    val feedbackId: Long = 0L
) {
    val activePresetName: String?
        get() {
            val id = spec.unifiedPresetId ?: return null
            return presets.firstOrNull { it.id == id }?.name
        }
}
