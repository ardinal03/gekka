package com.aex.gekka.domain.repository

import com.aex.gekka.domain.model.CollageSpec
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.preset.CubeLutData

/**
 * Domain-owned contract for Samsung Gallery reads and graded photo/video persistence in DCIM/Gekka.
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
        dateStampText: String? = null,
        mirrorHorizontal: Boolean = false,
        saveOriginalCopy: Boolean = false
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
        dateStampText: String? = null,
        cropTransform: PhotoCropTransform = PhotoCropTransform.IDENTITY
    ): MediaUri?

    suspend fun exportCollage(
        spec: CollageSpec,
        grade: ResolvedShaderGrade?,
        lutData: CubeLutData?,
        footerLabel: String,
        maxLongEdgePx: Int = 2400
    ): MediaUri? = null

    fun createPendingVideoUri(presetSlug: String): MediaUri?
    fun commitPendingVideo(uri: MediaUri): Boolean
    fun discardPendingVideo(uri: MediaUri)
}
