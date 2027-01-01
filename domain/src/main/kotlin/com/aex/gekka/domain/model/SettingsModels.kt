package com.aex.gekka.domain.model

import com.aex.gekka.domain.preset.BuiltInPresets

enum class VideoQualityOption(val width: Int, val height: Int, val fps: Int) {
    UHD_4K_30(3840, 2160, 30),
    UHD_4K_60(3840, 2160, 60),
    FHD_1080_30(1920, 1080, 30),
    FHD_1080_60(1920, 1080, 60)
}

enum class PhotoAspectRatio(val portraitWidthRatio: Float, val portraitHeightRatio: Float) {
    RATIO_3_4(3f, 4f),
    RATIO_2_3(2f, 3f),
    RATIO_1_1(1f, 1f),
    RATIO_9_16(9f, 16f),
    FULL(9f, 19.5f);

    val portraitAspect: Float
        get() = portraitWidthRatio / portraitHeightRatio
}

data class AppSettings(
    val lastSelectedPresetId: String = BuiltInPresets.DEFAULT.id,
    val proModeEnabled: Boolean = false,
    val gridEnabled: Boolean = false,
    val cameraSoundEnabled: Boolean = false,
    val dateStampEnabled: Boolean = false,
    val photoAspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_3_4,
    val signatureFrame: SignatureFrameConfig = SignatureFrameConfig(enabled = false),
    val videoQuality: VideoQualityOption = VideoQualityOption.UHD_4K_30,
    val videoStabilizationEnabled: Boolean = true,
    val recordVideoAudio: Boolean = true,
    val standardModeBannerDismissed: Boolean = false,
    val hasSeenSwipeHint: Boolean = false,
    val mirrorFrontCamera: Boolean = true,
    val keepOriginalPhoto: Boolean = false,
    val saveOrganicDng: Boolean = false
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
    val height: Int,
    val isVideo: Boolean = false,
    val durationMs: Long = 0L
)
