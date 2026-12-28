package com.aex.noctis.domain.repository

import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.PhotoAspectRatio
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.preset.CubeLutData

/**
 * Domain-owned contract for Samsung Gallery reads and graded photo/video persistence in DCIM/Noctis.
 * Implemented by `:data` (`AndroidMediaRepository`) + `:engine` (`OffscreenBitmapProcessor`).
 */
interface MediaRepository {
    suspend fun listRecentPhotos(limit: Int = 60): List<GalleryPhotoItem>

    suspend fun deleteAppPhoto(uri: MediaUri): Boolean = false

    suspend fun saveCapturedJpeg(
        jpegBytes: ByteArray,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        aspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_3_4,
        dateStampText: String? = null
    ): MediaUri?

    suspend fun saveCapturedJpegWithAspect(
        jpegBytes: ByteArray,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        aspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_3_4,
        fullAspectOverride: Float? = null,
        dateStampText: String? = null
    ): MediaUri? = saveCapturedJpeg(
        jpegBytes = jpegBytes,
        grade = grade,
        lutData = lutData,
        presetName = presetName,
        frameConfig = frameConfig,
        deviceMarketingName = deviceMarketingName,
        aspectRatio = aspectRatio,
        dateStampText = dateStampText
    )

    fun hasEnoughStorageBytes(minBytes: Long): Boolean = true

    fun cleanupStalePendingMedia() {}

    suspend fun exportGradedPhoto(
        sourceUri: MediaUri,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        dateStampText: String? = null
    ): MediaUri?

    fun createPendingVideoUri(presetSlug: String): MediaUri?
    fun commitPendingVideo(uri: MediaUri)
    fun discardPendingVideo(uri: MediaUri)
}
