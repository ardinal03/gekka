package com.aex.noctis.domain.model

import com.aex.noctis.domain.preset.BuiltInPresets

enum class VideoQualityOption(val labelId: String, val width: Int, val height: Int, val fps: Int) {
    UHD_4K_30("4K 30fps", 3840, 2160, 30),
    UHD_4K_60("4K 60fps", 3840, 2160, 60),
    FHD_1080_30("1080p 30fps", 1920, 1080, 30),
    FHD_1080_60("1080p 60fps", 1920, 1080, 60)
}

data class AppSettings(
    val lastSelectedPresetId: String = BuiltInPresets.LEICA_NATURAL.id,
    val proModeEnabled: Boolean = false,
    val signatureFrame: SignatureFrameConfig = SignatureFrameConfig(enabled = false),
    val videoQuality: VideoQualityOption = VideoQualityOption.UHD_4K_30,
    val standardModeBannerDismissed: Boolean = false
)

/**
 * Pure domain media URI value object (zero dependency on android.net.Uri).
 */
@JvmInline
value class MediaUri(val value: String)

data class GalleryPhotoItem(
    val id: Long,
    val uri: MediaUri,
    val displayName: String,
    val dateTakenMs: Long,
    val width: Int,
    val height: Int
)
